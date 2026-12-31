package moi3.dashboard;

import de.vw.mib.appadapter.seat_climate.lib.rsi.services.carglobal.element.ElementWithRestrictionReason;
import de.vw.mib.appadapter.seat_climate.lib.rsi.services.carglobal.element.RestrictionReasons;
import de.vw.mib.appadapter.seat_climate.lib.rsi.services.hvac.accessor.RsiHvac;
import de.vw.mib.appadapter.seat_climate.lib.rsi.services.hvac.element.Seats;
import de.vw.mib.appadapter.seat_climate.lib.rsi.services.hvac.element.SwitchControls;
import de.vw.mib.appadapter.seat_climate.lib.rsi.services.hvac.element.SwitchIndications;
import de.vw.mib.appadapter.seat_climate.lib.rsi.services.hvac.element.ValueControls;
import de.vw.mib.appadapter.seat_climate.lib.rsi.services.hvac.element.Zones;
import de.vw.mib.asl.internal.sound.utils.ServiceHelper;
import de.vw.mib.configuration.ConfigurationManager;
import de.vw.mib.rsi.RsiSubscription;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.Executor;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.function.LongSupplier;

/**
 * Seat heating, temperature, AC, recirculation, auto mode and on/off of the front row, and nothing else. Only a tap can write, once, and only while the
 * file CLIMATE_READ_ONLY does not exist. Everything shown is the car's own readback; ids and ranges come from the car at run time.
 */
final class ClimateControl {
    static final int LEFT_TEMPERATURE=0,RIGHT_TEMPERATURE=1,LEFT_SEAT=2,RIGHT_SEAT=3,AC=4,AUTO=5,POWER=6,RECIRCULATION=7,LEFT_AIR=8,RIGHT_AIR=9,ROW_AIR=10,SLOTS=11;
    static final int SIDE_LEFT=1,SIDE_RIGHT=2,HEATING=1,COOLING=2;
    static final long PENDING_MS=3000,PERMISSION_MS=5000,DISCOVERY_MS=10000,LOG_AFTER_MS=4000,LOG_MAX_BYTES=64*1024;
    static final String BLOCK="CLIMATE_READ_ONLY",LOG="observations-climate.tsv";
    private static final int MAX_LEVELS=9;
    private static final double EPS=1e-6;
    private static final String[] NAMES={"left temperature","right temperature","left seat heating","right seat heating","ac","auto","climate on or off","recirculation","left air","right air","air of the row"};

    /** The only access to the car. Calls arrive on the worker; callbacks may arrive on any thread. */
    interface Car {
        /** Starts discovery. It must not write. */
        void open(Listener listener)throws Exception;
        void subscribe(int slot,String id)throws Exception;
        void close();
        void setTemperature(String id,double value)throws Exception;
        void setSeatLevel(String id,double level)throws Exception;
        void setSeatOff(String id)throws Exception;
        void setSwitch(String id,boolean on)throws Exception;
    }
    interface Listener {
        /** ConfigurationManager.DRIVERSIDE_*; anything but left or right leaves the sided controls unavailable. */
        void driverSide(int side);
        void found(int slot,String id);
        void readback(int slot,String id,Reading reading);
        void lost(int slot,String id);
    }
    /** One control as the car reports it; NaN or null when absent. Restriction is null when the car reports none. */
    static final class Reading {
        final double value,min,max,resolution;final String state,unit,restriction;
        Reading(double value,double min,double max,double resolution,String state,String unit,String restriction) {
            this.value=value;this.min=min;this.max=max;this.resolution=resolution;this.state=state;this.unit=unit;this.restriction=restriction;
        }
        boolean differs(Reading other){return other==null||Double.compare(value,other.value)!=0||(state==null?other.state!=null:!state.equals(other.state));}
    }
    /** What the page draws. Text and level are readbacks, also while a request is pending. */
    static final class Control {
        static final Control NONE=new Control("--","",Double.NaN,0,0,false,false);
        final String text,unit;final double value;final int level,levels;final boolean available,pending;
        /** level is -1 when unknown, levels is 0 when a seat cannot be heated now. value is 1 or 0 for a switch. */
        Control(String text,String unit,double value,int level,int levels,boolean available,boolean pending) {
            this.text=text;this.unit=unit;this.value=value;this.level=level;this.levels=levels;this.available=available;this.pending=pending;
        }
    }
    static final class State {
        static final State EMPTY=new State(Control.NONE,Control.NONE,Control.NONE,Control.NONE,Control.NONE,Control.NONE,Control.NONE,Control.NONE,false);
        final Control driverTemperature,passengerTemperature,driverSeat,passengerSeat,ac,auto,power,recirculation;final boolean writable;
        /** What the car does with the air of each side: HEATING, COOLING or 0 for anything else. */
        final int driverAir,passengerAir;
        State(Control driverTemperature,Control passengerTemperature,Control driverSeat,Control passengerSeat,Control ac,Control auto,Control power,Control recirculation,boolean writable) {
            this(driverTemperature,passengerTemperature,driverSeat,passengerSeat,ac,auto,power,recirculation,writable,0,0);
        }
        State(Control driverTemperature,Control passengerTemperature,Control driverSeat,Control passengerSeat,Control ac,Control auto,Control power,Control recirculation,boolean writable,int driverAir,int passengerAir) {
            this.driverAir=driverAir;this.passengerAir=passengerAir;
            this.driverTemperature=driverTemperature;this.passengerTemperature=passengerTemperature;this.driverSeat=driverSeat;
            this.passengerSeat=passengerSeat;this.ac=ac;this.auto=auto;this.power=power;this.recirculation=recirculation;this.writable=writable;
        }
    }
    private static final class Slot {
        String id;boolean ambiguous;Reading reading,before;long requested;boolean pending;
        /** The last request had no effect, for example heating for a seat in which nobody sits. */
        boolean refused;
    }
    /** One connection. Callbacks of an earlier connection find another session and do nothing. */
    private final class Session implements Listener {
        final Slot[] slots=new Slot[SLOTS];int side;final long opened=clock.getAsLong();
        Session(){for(int i=0;i<SLOTS;i++)slots[i]=new Slot();}
        public void driverSide(int value){synchronized(lock){side=value;}}
        public void found(final int slot,final String id) {
            synchronized(lock) {
                if(session!=this||id==null||id.isEmpty())return;
                Slot own=slots[slot];
                if(own.ambiguous||id.equals(own.id))return;
                boolean clash=own.id!=null;
                for(int i=0;i<SLOTS;i++)if(i!=slot&&id.equals(slots[i].id)){slots[i].ambiguous=true;clash=true;}
                if(clash){own.ambiguous=true;return;}
                own.id=id;
            }
            worker.execute(new Runnable(){public void run(){
                synchronized(lock){if(session!=Session.this)return;}
                try{car.subscribe(slot,id);}catch(Throwable error){lost(slot,id);}
            }});
        }
        public void readback(int slot,String id,Reading reading) {
            synchronized(lock) {
                Slot own=slots[slot];
                if(session!=this||!id.equals(own.id))return;
                if(reading.differs(own.reading))own.refused=false;
                own.reading=reading;
                if(own.pending&&reading.differs(own.before))own.pending=false;
            }
        }
        public void lost(int slot,String id){synchronized(lock){if(session==this&&id.equals(slots[slot].id))slots[slot].reading=null;}}
        boolean empty(){for(Slot slot:slots)if(slot.id!=null)return false;return true;}
    }
    private interface Write {void run(Car car,String id)throws Exception;}

    private final Object lock=new Object();
    private final Car car;private final Executor worker;private final LongSupplier clock;private final Path block,log;
    private Session session;private boolean wanted,writable,checked,logged;private long checkedAt;

    ClimateControl(Car car,Executor worker,LongSupplier clock,Path trips,Path observations) {
        this.car=car;this.worker=worker;this.clock=clock;block=trips.resolve(BLOCK);log=observations.resolve(LOG);
    }

    // Connection, all on the worker.

    void wanted(boolean value) {
        synchronized(lock){if(wanted==value)return;wanted=value;if(!value){session=null;writable=false;checked=false;}}
        worker.execute(new Runnable(){public void run(){
            boolean open;synchronized(lock){open=wanted;}
            if(open)tick();else car.close();
        }});
    }
    /** About once a second on the worker while the page is wanted. */
    void tick() {
        long now=clock.getAsLong();boolean check;Session current;
        synchronized(lock) {
            if(!wanted)return;
            check=!checked||now-checkedAt>=PERMISSION_MS;current=session;
        }
        if(check) {
            boolean allowed=allowed();
            synchronized(lock){writable=wanted&&allowed;checked=wanted;checkedAt=now;}
        }
        if(current!=null)record(current,now);
        if(current==null||current.empty()&&now-current.opened>=DISCOVERY_MS)connect();
    }
    private boolean allowed(){return !Files.exists(block,LinkOption.NOFOLLOW_LINKS);}
    private void connect() {
        car.close();
        Session next;synchronized(lock){if(!wanted)return;next=session=new Session();}
        try{car.open(next);}catch(Throwable error){System.err.println("[CLIMATE] Unavailable: "+error);}
    }

    // Taps, called on the HMI thread. The write itself runs on the worker.

    void temperature(boolean driver,final boolean up) {
        tap(slot(driver,LEFT_TEMPERATURE,RIGHT_TEMPERATURE),reading->{
            final double target;
            if("low".equals(reading.state)){if(!up)return null;target=reading.min;}
            else if("high".equals(reading.state)){if(up)return null;target=reading.max;}
            else target=reading.value+(up?reading.resolution:-reading.resolution);
            if(target<reading.min-EPS||target>reading.max+EPS)return null;
            return (car,id)->car.setTemperature(id,target);
        });
    }
    /** Same order as the factory button: off, highest, ... lowest, off. */
    void seat(boolean driver) {
        tap(slot(driver,LEFT_SEAT,RIGHT_SEAT),reading->{
            int level=level(reading),next=level==0?levels(reading):level-1;
            if(next==0)return (car,id)->car.setSeatOff(id);
            final double target=lowest(reading)+(next-1)*reading.resolution;
            return (car,id)->car.setSeatLevel(id,target);
        });
    }
    void ac(){toggle(AC);}
    void auto(){toggle(AUTO);}
    void power(){toggle(POWER);}
    void recirculation(){toggle(RECIRCULATION);}
    private void toggle(int slot) {
        tap(slot,reading->{final boolean on=!"on".equals(reading.state);return (car,id)->car.setSwitch(id,on);});
    }
    private int slot(boolean driver,int left,int right) {
        synchronized(lock){int side=session==null?0:session.side;return side==SIDE_LEFT?driver?left:right:side==SIDE_RIGHT?driver?right:left:-1;}
    }
    private void tap(int slot,java.util.function.Function<Reading,Write> choose) {
        final Session current;final Slot own;final Write write;final String id;
        synchronized(lock) {
            if(slot<0||!wanted||!writable||session==null)return;
            current=session;own=session.slots[slot];
            if(!available(slot,own)||pending(own))return;
            write=choose.apply(own.reading);if(write==null)return;
            id=own.id;own.before=own.reading;own.pending=true;own.refused=false;own.requested=clock.getAsLong();
        }
        worker.execute(new Runnable(){public void run(){
            boolean allowed=allowed();
            synchronized(lock) {
                if(session!=current||!wanted)return;
                if(!allowed){writable=false;own.pending=false;return;}
                // A tap that waited behind other work is dropped, never written late.
                if(!pending(own)||own.ambiguous||own.reading==null||own.reading.restriction!=null){own.pending=false;return;}
            }
            try{write.run(car,id);}catch(Throwable error){System.err.println("[CLIMATE] Request failed: "+error);}
        }});
    }
    private boolean pending(Slot slot) {
        if(slot.pending&&clock.getAsLong()-slot.requested>=PENDING_MS){slot.pending=false;slot.refused=true;}
        return slot.pending;
    }

    // Interpretation of a readback.

    private static boolean range(Reading r){return r.min<r.max&&r.resolution>0&&!Double.isInfinite(r.min)&&!Double.isInfinite(r.max)&&!Double.isInfinite(r.resolution);}
    private static boolean available(int slot,Slot own) {
        Reading r=own.reading;
        if(own.id==null||own.ambiguous||r==null||r.restriction!=null)return false;
        if(slot>=AC)return "on".equals(r.state)||"off".equals(r.state);
        if(!range(r))return false;
        if(slot==LEFT_SEAT||slot==RIGHT_SEAT)return level(r)>=0;
        return "low".equals(r.state)||"high".equals(r.state)||r.value>=r.min-EPS&&r.value<=r.max+EPS;
    }
    private static double lowest(Reading r){return r.min>0?r.min:r.min+r.resolution;}
    /** Number of heating levels, or 0 when the range is not a small whole number of steps from zero upwards. */
    private static int levels(Reading r) {
        if(!range(r)||r.min<0)return 0;
        double count=(r.max-lowest(r))/r.resolution+1;long whole=Math.round(count);
        return Math.abs(count-whole)>EPS||whole<1||whole>MAX_LEVELS?0:(int)whole;
    }
    /** 0 is off, -1 is unknown. The car reports on or off separately from the level. */
    private static int level(Reading r) {
        int levels=levels(r);if(levels==0)return -1;
        if("off".equals(r.state))return 0;
        if(!"on".equals(r.state)||Double.isNaN(r.value))return -1;
        double step=(r.value-lowest(r))/r.resolution+1;long whole=Math.round(step);
        return Math.abs(step-whole)>EPS||whole<0||whole>levels?-1:(int)whole;
    }
    private static String unit(String unit) {
        String text=unit==null?"":unit.trim().toLowerCase(Locale.ROOT);
        return text.contains("fahrenheit")||text.endsWith("f")?"°F":text.contains("celsius")||text.endsWith("c")?"°C":"";
    }
    private Control view(int slot) {
        if(slot<0||session==null)return Control.NONE;
        Slot own=session.slots[slot];Reading r=own.reading;
        if(own.ambiguous||r==null)return Control.NONE;
        boolean available=available(slot,own),pending=pending(own);
        if(slot>=AC) {
            boolean on="on".equals(r.state),known=on||"off".equals(r.state);
            return new Control(known?on?"On":"Off":"--","",known?on?1:0:Double.NaN,0,0,available,pending);
        }
        if(slot==LEFT_SEAT||slot==RIGHT_SEAT) {
            int level=level(r);
            return new Control(level<0?"--":level==0?"Off":"Level "+level,"",level<0?Double.NaN:level,level,own.refused?0:levels(r),available,pending);
        }
        if("low".equals(r.state)||"high".equals(r.state))return new Control("low".equals(r.state)?"LO":"HI","",Double.NaN,0,0,available,pending);
        return Double.isNaN(r.value)||Double.isInfinite(r.value)?new Control("--","",Double.NaN,0,0,available,pending)
            :new Control(String.format(Locale.ROOT,"%.1f",r.value),unit(r.unit),r.value,0,0,available,pending);
    }
    /** Heating or cooling as the car reports it for this side, or else for the whole row; 0 when it does neither or does not say. */
    private int air(int slot) {
        for(int i:new int[]{slot,ROW_AIR}) {
            Slot own=i<0?null:session.slots[i];if(own==null||own.ambiguous||own.reading==null||own.reading.restriction!=null)continue;
            if("heating".equals(own.reading.state))return HEATING;if("cooling".equals(own.reading.state))return COOLING;
            if(!"unknown".equals(own.reading.state))return 0;
        }
        return 0;
    }
    State state() {
        synchronized(lock) {
            if(session==null)return new State(Control.NONE,Control.NONE,Control.NONE,Control.NONE,Control.NONE,Control.NONE,Control.NONE,Control.NONE,writable);
            return new State(view(slot(true,LEFT_TEMPERATURE,RIGHT_TEMPERATURE)),view(slot(false,LEFT_TEMPERATURE,RIGHT_TEMPERATURE)),
                view(slot(true,LEFT_SEAT,RIGHT_SEAT)),view(slot(false,LEFT_SEAT,RIGHT_SEAT)),view(AC),view(AUTO),view(POWER),view(RECIRCULATION),writable,air(slot(true,LEFT_AIR,RIGHT_AIR)),air(slot(false,LEFT_AIR,RIGHT_AIR)));
        }
    }

    /** Once per start: what the car offered, in the directory the trip export copies to USB. */
    private void record(Session current,long now) {
        StringBuilder text=new StringBuilder();
        synchronized(lock) {
            long age=now-current.opened;
            if(logged||session!=current||age<LOG_AFTER_MS||current.empty()&&age<DISCOVERY_MS)return;
            logged=true;
            String time=String.valueOf(System.currentTimeMillis());
            for(int i=0;i<SLOTS;i++) {
                Slot own=current.slots[i];Reading r=own.reading;
                text.append(time).append('\t').append(current.side).append('\t').append(NAMES[i]).append('\t').append(clean(own.id)).append('\t').append(own.ambiguous);
                if(r==null)text.append("\t\t\t\t\t\t\t");
                else text.append('\t').append(number(r.min)).append('\t').append(number(r.max)).append('\t').append(number(r.resolution)).append('\t').append(clean(r.unit))
                    .append('\t').append(number(r.value)).append('\t').append(clean(r.state)).append('\t').append(clean(r.restriction));
                text.append('\n');
            }
        }
        try {
            Files.createDirectories(log.getParent());
            if(Files.exists(log,LinkOption.NOFOLLOW_LINKS)&&!Files.isRegularFile(log,LinkOption.NOFOLLOW_LINKS))return;
            boolean append=Files.exists(log)&&Files.size(log)+text.length()*2L<=LOG_MAX_BYTES;
            if(!append)text.insert(0,"time_ms\tdriver_side\tcontrol\tid\tambiguous\tmin\tmax\tresolution\tunit\tvalue\tstate\trestriction\n");
            Files.write(log,text.toString().getBytes(StandardCharsets.UTF_8),StandardOpenOption.CREATE,StandardOpenOption.WRITE,append?StandardOpenOption.APPEND:StandardOpenOption.TRUNCATE_EXISTING);
        }catch(Exception error){System.err.println("[CLIMATE] Log unavailable: "+error);}
    }
    private static String number(double value){return Double.isNaN(value)?"":String.valueOf(value);}
    private static String clean(String text){if(text==null)return "";text=text.replaceAll("[\\p{Cntrl}]"," ");return text.length()>120?text.substring(0,120):text;}

    // The one instance used in the car.

    private static ClimateControl shared;private static ScheduledExecutorService thread;private static ScheduledFuture<?> ticking;private static boolean on;
    /** Safe to call on every frame. */
    static synchronized void want(boolean value) {
        if(on==value)return;
        if(shared==null) {
            thread=Executors.newSingleThreadScheduledExecutor(task->{Thread t=new Thread(task,"HMI-climate");t.setDaemon(true);return t;});
            shared=new ClimateControl(new Rsi(),thread,()->System.nanoTime()/1000000,Storage.TRIPS,Storage.OBSERVATIONS);
        }
        on=value;shared.wanted(value);
        if(value){final ClimateControl target=shared;ticking=thread.scheduleWithFixedDelay(()->{try{target.tick();}catch(Throwable error){System.err.println("[CLIMATE] "+error);}},1,1,TimeUnit.SECONDS);}
        else if(ticking!=null){ticking.cancel(false);ticking=null;}
    }
    private static synchronized ClimateControl shared(){return shared;}
    static State snapshot(){ClimateControl c=shared();return c==null?State.EMPTY:c.state();}
    static void tapTemperature(boolean driver,boolean up){ClimateControl c=shared();if(c!=null)c.temperature(driver,up);}
    static void tapSeat(boolean driver){ClimateControl c=shared();if(c!=null)c.seat(driver);}
    static void tapAc(){ClimateControl c=shared();if(c!=null)c.ac();}
    static void tapAuto(){ClimateControl c=shared();if(c!=null)c.auto();}
    static void tapPower(){ClimateControl c=shared();if(c!=null)c.power();}
    static void tapRecirculation(){ClimateControl c=shared();if(c!=null)c.recirculation();}

    /** The unit's own climate service. Methods run on the worker. */
    private static final class Rsi implements Car {
        private RsiHvac hvac;private Listener listener;
        private final List<RsiSubscription<?>> subscriptions=new ArrayList<RsiSubscription<?>>();
        private final Set<String> parents=new HashSet<String>();

        public void open(final Listener next)throws Exception {
            if(hvac==null)hvac=ServiceHelper.getServices().getRsiProxyFactory().createRsiAccessProxy(RsiHvac.class);
            synchronized(subscriptions){listener=next;}
            // Not ServiceHelper.getConfigManagerDiag(): that substitutes built-in defaults, which could name the wrong side.
            ConfigurationManager configuration=ServiceHelper.getServices().getConfigurationManagerDiag();
            next.driverSide(configuration==null?0:configuration.getDriverSide());
            hvac.searchFrontRow().thenAccept(row->{
                if(row==null)return;
                row.getSystemActivation().ifPresent(power->next.found(POWER,power.getId()));
                if(!row.getZones().isPresent())return;
                for(Zones zone:row.getZones().get())zone(next,zone.getId());
            }).onError(error->warn("front row",error));
            hvac.searchGeneralSettings().thenAccept(settings->{
                if(settings==null)return;
                settings.getAC().ifPresent(ac->next.found(AC,ac.getId()));
                settings.getAirCirculationManual().ifPresent(air->next.found(RECIRCULATION,air.getId()));
            }).onError(error->warn("general settings",error));
        }
        private void zone(final Listener next,String id) {
            if(!first(next,"zone "+id))return;
            keep(next,hvac.subscribeToZone(id).thenAccept(zone->{
                if(zone==null)return;
                String location=zone.getLocation();
                if("fullRow".equals(location))zone.getAutoMode().ifPresent(auto->next.found(AUTO,auto.getId()));
                boolean left="leftSide".equals(location);
                if("fullRow".equals(location)||left||"rightSide".equals(location))zone.getClimatisationState().ifPresent(air->next.found(left?LEFT_AIR:"fullRow".equals(location)?ROW_AIR:RIGHT_AIR,air.getId()));
                if(!left&&!"rightSide".equals(location))return;
                zone.getTemperature().ifPresent(value->next.found(left?LEFT_TEMPERATURE:RIGHT_TEMPERATURE,value.getId()));
                zone.getSeatClimatisationSetup().ifPresent(seat->seat(next,seat.getId(),left?LEFT_SEAT:RIGHT_SEAT));
            }).onError(error->warn("zone",error)));
        }
        private void seat(final Listener next,String id,final int slot) {
            if(!first(next,"seat "+slot+" "+id))return;
            keep(next,hvac.subscribeToSeat(id).thenAccept((Seats seat)->{
                if(seat!=null)seat.getSeatHeatingLevel().ifPresent(level->next.found(slot,level.getId()));
            }).onError(error->warn("seat",error)));
        }
        public void subscribe(final int slot,final String id) {
            final Listener next;synchronized(subscriptions){next=listener;}
            if(next==null)return;
            if(slot>=LEFT_AIR)keep(next,hvac.subscribeToSwitchIndications(id).thenAccept((SwitchIndications c)->{
                if(c==null)next.lost(slot,id);
                else next.readback(slot,id,new Reading(Double.NaN,Double.NaN,Double.NaN,Double.NaN,c.getSwitchValue(),null,restriction(c)));
            }).onError(error->next.lost(slot,id)));
            else if(slot>=AC)keep(next,hvac.subscribeToSwitchControls(id).thenAccept((SwitchControls c)->{
                if(c==null)next.lost(slot,id);
                else next.readback(slot,id,new Reading(Double.NaN,Double.NaN,Double.NaN,Double.NaN,c.getSwitchValue().orElse(null),null,restriction(c)));
            }).onError(error->next.lost(slot,id)));
            else keep(next,hvac.subscribeToValueControls(id).thenAccept((ValueControls c)->{
                if(c==null)next.lost(slot,id);
                else next.readback(slot,id,new Reading(number(c.getCurrentValue()),number(c.getMinValue()),number(c.getMaxValue()),number(c.getResolution()),
                    c.getSpecialState().orElse(null),slot==LEFT_TEMPERATURE||slot==RIGHT_TEMPERATURE?c.getUnitTemperature():null,restriction(c)));
            }).onError(error->next.lost(slot,id)));
        }
        public void close() {
            List<RsiSubscription<?>> old;
            synchronized(subscriptions){listener=null;old=new ArrayList<RsiSubscription<?>>(subscriptions);subscriptions.clear();parents.clear();}
            for(RsiSubscription<?> subscription:old)end(subscription);
        }
        private boolean first(Listener next,String key){synchronized(subscriptions){return listener==next&&parents.add(key);}}
        /** A subscription that arrives after close is ended at once. */
        private void keep(Listener next,RsiSubscription<?> subscription) {
            synchronized(subscriptions){if(listener==next){subscriptions.add(subscription);return;}}
            end(subscription);
        }
        private static void end(RsiSubscription<?> subscription){try{subscription.unsubscribe();}catch(Throwable ignored){}}
        private static void warn(String what,Exception error){System.err.println("[CLIMATE] No "+what+": "+error);}
        private static double number(Optional<Double> value){return value.isPresent()?value.get():Double.NaN;}
        /** The factory code treats every reported reason as a restriction, so this does too. */
        private static String restriction(ElementWithRestrictionReason control) {
            Optional<RestrictionReasons> reason=control.getRestrictionReason();
            if(!reason.isPresent())return null;
            String name=null;try{name=reason.get().getName();if(name==null)name=reason.get().getId();}catch(RuntimeException unresolved){}
            return name==null?"unnamed":name;
        }

        public void setTemperature(String id,double value){hvac.updateValueControlValue(id,value).onError(Rsi::rejected);}
        /** The factory seat button sends the level together with "on". */
        public void setSeatLevel(String id,double level){hvac.updateValueControlValueAndSpecialState(id,level,"on").onError(Rsi::rejected);}
        public void setSeatOff(String id){hvac.updateValueControlSpecialState(id,"off").onError(Rsi::rejected);}
        public void setSwitch(String id,boolean on){hvac.updateSwitchControlValue(id,on?"on":"off").onError(Rsi::rejected);}
        private static void rejected(Exception error){System.err.println("[CLIMATE] Request rejected: "+error);}
    }
}
