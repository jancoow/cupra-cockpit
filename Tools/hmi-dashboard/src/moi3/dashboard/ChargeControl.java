package moi3.dashboard;

import com.lge.mib3oi.dsi.base.ServiceManager;
import de.vw.mib.asl.clientapi.ASLClientAPIRegistry;
import de.vw.mib.asl.clientapi.car.etimer.CarNextActiveTimerAPI;
import de.vw.mib.asl.clientapi.car.etrak.charging.EtrakChargingAPI;
import de.vw.mib.asl.clientapi.car.etrak.timer.EtrakTimer;
import de.vw.mib.asl.clientapi.car.etrak.timer.EtrakTimerAPI;
import de.vw.mib.asl.clientapi.car.etrak.timer.LowTariffEtrakTime;
import de.vw.mib.asl.clientapi.car.viewoptions.FunctionState;
import de.vw.mib.asl.clientapi.car.viewoptions.hybrid.CarHybridViewOptionsAPI;
import de.vw.mib.asl.clientapi.car.viewoptions.hybrid.FunctionStateBatteryControl;
import java.util.function.LongSupplier;
import org.osgi.framework.ServiceReference;

/**
 * When the car is going to charge, and charging at once instead of waiting for the departure timer. Only a tap sends something: the
 * request of the factory's own goodbye screen (GoodbyeImmediateChargingExecutor), which offers it on the same conditions.
 */
final class ChargeControl {
    static final long PENDING_MS=5000,RETRY_MS=5000;
    static final int UNKNOWN=-1,NO=0,YES=1;

    static final class State {
        static final State EMPTY=new State(UNKNOWN,-1,-1,-1,false,UNKNOWN,null,UNKNOWN,UNKNOWN,false);
        /** Whether a departure timer is active; its time, its day (0 is Monday) and whether that is today. */
        final int timer,hour,minute,day;final boolean today;
        /** Whether that timer charges, and its low-tariff hours, null without. */
        final int charges;final String cheap;
        /** Charging at once: confirmed state, requested state or UNKNOWN, and whether the car takes the request. */
        final int now,pending;final boolean writable;
        State(int timer,int hour,int minute,int day,boolean today,int charges,String cheap,int now,int pending,boolean writable) {
            this.timer=timer;this.hour=hour;this.minute=minute;this.day=day;this.today=today;this.charges=charges;this.cheap=cheap;this.now=now;this.pending=pending;this.writable=writable;
        }
    }
    /** The only access to the car. open and close never write. */
    interface Car {
        boolean open(Logic target)throws Exception;
        void close();
        void chargeNow(boolean on)throws Exception;
    }

    /** All decisions, without car classes. Callbacks may arrive on any thread, also from within open. */
    static final class Logic {
        private final Car car;private final LongSupplier clock;
        private boolean wanted,complete,tried;private long lastTry,requested;
        private final boolean[] known=new boolean[5];private final int[] next=new int[5];
        private final int[] active=new int[3];private final boolean[] low=new boolean[3];private final String[] hours=new String[3];
        private int charges,now,pending;private boolean offered;
        Logic(Car car,LongSupplier clock){this.car=car;this.clock=clock;forget();}
        private void forget(){java.util.Arrays.fill(known,false);java.util.Arrays.fill(active,UNKNOWN);java.util.Arrays.fill(low,false);java.util.Arrays.fill(hours,null);charges=now=pending=UNKNOWN;offered=false;}

        synchronized void want(boolean visible) {
            if(!visible) {
                if(!wanted)return;
                wanted=complete=tried=false;forget();
                try{car.close();}catch(Exception|LinkageError error){report("close",error);}
                return;
            }
            wanted=true;long time=clock.getAsLong();
            if(complete||tried&&time-lastTry<RETRY_MS)return;
            tried=true;lastTry=time;
            try{complete=car.open(this);}catch(Exception|LinkageError error){report("source",error);}
        }
        /** ID, hour, minute, weekday and today of the next departure, in that order. */
        synchronized void next(int which,boolean valid,int value){if(wanted){known[which]=valid;next[which]=value;}}
        synchronized void charges(boolean valid,boolean value){if(wanted)charges=!valid?UNKNOWN:value?YES:NO;}
        synchronized void timer(int which,int on,boolean lowTariff){if(wanted){active[which]=on;low[which]=lowTariff;}}
        synchronized void hours(int which,String text){if(wanted)hours[which]=text;}
        synchronized void offered(boolean value){if(wanted)offered=value;}
        synchronized void immediate(boolean valid,boolean value){if(wanted){now=!valid?UNKNOWN:value?YES:NO;if(now==pending)pending=UNKNOWN;}}

        private int timer() {
            boolean none=true;for(int on:active){if(on==YES)return YES;if(on==UNKNOWN)none=false;}
            return none?NO:UNKNOWN;
        }
        private void expire(){if(pending!=UNKNOWN&&clock.getAsLong()-requested>=PENDING_MS)pending=UNKNOWN;}
        private boolean writable(){return wanted&&offered&&timer()==YES&&now!=UNKNOWN;}
        synchronized State snapshot() {
            expire();int timer=timer();
            boolean time=timer==YES&&known[0]&&next[0]>=0&&next[0]<3&&known[1]&&next[1]>=0&&next[1]<24&&known[2]&&next[2]>=0&&next[2]<60;
            boolean day=time&&known[3]&&next[3]>=0&&next[3]<7;int which=time?next[0]:-1;
            return new State(timer,time?next[1]:-1,time?next[2]:-1,day?next[3]:-1,time&&known[4]&&next[4]==1,charges,which>=0&&low[which]?hours[which]:null,now,pending,writable());
        }
        synchronized void tap(boolean on) {
            expire();if(!writable()||pending!=UNKNOWN||now==(on?YES:NO))return;
            pending=on?YES:NO;requested=clock.getAsLong();
            // A failed call stays pending as well: it may have reached the car, and it is never repeated.
            try{car.chargeNow(on);}catch(Exception|LinkageError error){report("request",error);}
        }
    }
    /** Null when no hours are set: the car then sends the same time twice. */
    static String hours(int fromHour,int fromMinute,int toHour,int toMinute) {
        if(fromHour<0||fromHour>24||toHour<0||toHour>24||fromMinute<0||fromMinute>59||toMinute<0||toMinute>59||fromHour%24==toHour%24&&fromMinute==toMinute)return null;
        return clock(fromHour%24,fromMinute)+" \u2013 "+clock(toHour%24,toMinute);
    }
    static String clock(int hour,int minute){return String.format(java.util.Locale.ROOT,"%d:%02d",hour,minute);}

    private static final class FactoryCar implements Car {
        private EtrakChargingAPI charging;private EtrakTimerAPI timers;private CarNextActiveTimerAPI next;private CarHybridViewOptionsAPI options;
        private EtrakChargingAPI.Listener chargingListener;private EtrakTimerAPI.Listener timerListener;private CarNextActiveTimerAPI.Listener nextListener;private CarHybridViewOptionsAPI.Listener optionsListener;
        private static final int[] TIMERS={EtrakTimerAPI.Attributes.Timer1,EtrakTimerAPI.Attributes.Timer2,EtrakTimerAPI.Attributes.Timer3,EtrakTimerAPI.Attributes.LowTariffTime1,EtrakTimerAPI.Attributes.LowTariffTime2,EtrakTimerAPI.Attributes.LowTariffTime3},
            NEXT={CarNextActiveTimerAPI.Attributes.TimerID,CarNextActiveTimerAPI.Attributes.DepartureTimeHours,CarNextActiveTimerAPI.Attributes.DepartureTimeMinutes,CarNextActiveTimerAPI.Attributes.DepartureTimeWeekDay,CarNextActiveTimerAPI.Attributes.IsDepartureTimeToday,CarNextActiveTimerAPI.Attributes.IsChargingSet};

        @Override public boolean open(final Logic to) {
            ServiceReference reference=ServiceManager.bundleContext==null?null:ServiceManager.bundleContext.getServiceReference(ASLClientAPIRegistry.class.getName());
            ASLClientAPIRegistry registry=reference==null?null:(ASLClientAPIRegistry)ServiceManager.bundleContext.getService(reference);
            if(registry==null)return false;
            if(charging==null) {
                EtrakChargingAPI api=(EtrakChargingAPI)registry.getAPI(EtrakChargingAPI.class,0);
                if(api!=null) {
                    charging=api;chargingListener=new EtrakChargingAPI.Listener.Adapter(){@Override public void updateImmidiateChargingState(boolean valid,boolean value){to.immediate(valid,value);}};
                    api.attributes().subscribe(chargingListener,EtrakChargingAPI.Attributes.ImmidiateChargingState);
                }
            }
            if(timers==null) {
                EtrakTimerAPI api=(EtrakTimerAPI)registry.getAPI(EtrakTimerAPI.class,0);
                if(api!=null) {
                    timers=api;timerListener=new EtrakTimerAPI.Listener.Adapter() {
                        @Override public void updateTimer1(boolean valid,EtrakTimer value){timer(to,0,valid,value);}
                        @Override public void updateTimer2(boolean valid,EtrakTimer value){timer(to,1,valid,value);}
                        @Override public void updateTimer3(boolean valid,EtrakTimer value){timer(to,2,valid,value);}
                        @Override public void updateLowTariffTime1(boolean valid,LowTariffEtrakTime value){cheap(to,0,valid,value);}
                        @Override public void updateLowTariffTime2(boolean valid,LowTariffEtrakTime value){cheap(to,1,valid,value);}
                        @Override public void updateLowTariffTime3(boolean valid,LowTariffEtrakTime value){cheap(to,2,valid,value);}
                    };
                    for(int attribute:TIMERS)api.attributes().subscribe(timerListener,attribute);
                }
            }
            if(next==null) {
                CarNextActiveTimerAPI api=(CarNextActiveTimerAPI)registry.getAPI(CarNextActiveTimerAPI.class,0);
                if(api!=null) {
                    next=api;nextListener=new CarNextActiveTimerAPI.Listener.Adapter() {
                        @Override public void updateTimerID(boolean valid,int value){to.next(0,valid,value);}
                        @Override public void updateDepartureTimeHours(boolean valid,int value){to.next(1,valid,value);}
                        @Override public void updateDepartureTimeMinutes(boolean valid,int value){to.next(2,valid,value);}
                        @Override public void updateDepartureTimeWeekDay(boolean valid,int value){to.next(3,valid,value);}
                        @Override public void updateIsDepartureTimeToday(boolean valid,boolean value){to.next(4,valid,value?1:0);}
                        @Override public void updateIsChargingSet(boolean valid,boolean value){to.charges(valid,value);}
                    };
                    for(int attribute:NEXT)api.attributes().subscribe(nextListener,attribute);
                }
            }
            if(options==null) {
                CarHybridViewOptionsAPI api=(CarHybridViewOptionsAPI)registry.getAPI(CarHybridViewOptionsAPI.class,0);
                if(api!=null) {
                    options=api;optionsListener=new CarHybridViewOptionsAPI.Listener.Adapter() {
                        @Override public void updateBatteryControl(boolean valid,FunctionStateBatteryControl value) {
                            FunctionState mode=valid&&value!=null?value.getChargeModeSelection():null;
                            to.offered(mode!=null&&mode.isIsExistentSet()&&mode.getIsExistent()&&mode.isIsAvailableSet()&&mode.getIsAvailable());
                        }
                    };
                    api.attributes().subscribe(optionsListener,CarHybridViewOptionsAPI.Attributes.BatteryControl);
                }
            }
            return charging!=null&&timers!=null&&next!=null&&options!=null;
        }
        private static void timer(Logic to,int which,boolean valid,EtrakTimer value) {
            boolean known=valid&&value!=null&&value.isIsTimerActivatedSet();
            to.timer(which,!known?UNKNOWN:value.getIsTimerActivated()?YES:NO,known&&value.isIsLowTariffActivatedSet()&&value.getIsLowTariffActivated());
        }
        private static void cheap(Logic to,int which,boolean valid,LowTariffEtrakTime v) {
            boolean known=valid&&v!=null&&v.isStartTimerHoursSet()&&v.isStartTimerMinutesSet()&&v.isEndTimerHoursSet()&&v.isEndTimerMinutesSet();
            to.hours(which,known?ChargeControl.hours(v.getStartTimerHours(),v.getStartTimerMinutes(),v.getEndTimerHours(),v.getEndTimerMinutes()):null);
        }
        @Override public void close() {
            if(charging!=null)try{charging.attributes().unsubscribe(chargingListener,EtrakChargingAPI.Attributes.ImmidiateChargingState);}catch(Exception|LinkageError error){report("release",error);}
            if(timers!=null)for(int attribute:TIMERS)try{timers.attributes().unsubscribe(timerListener,attribute);}catch(Exception|LinkageError error){report("release",error);}
            if(next!=null)for(int attribute:NEXT)try{next.attributes().unsubscribe(nextListener,attribute);}catch(Exception|LinkageError error){report("release",error);}
            if(options!=null)try{options.attributes().unsubscribe(optionsListener,CarHybridViewOptionsAPI.Attributes.BatteryControl);}catch(Exception|LinkageError error){report("release",error);}
            charging=null;timers=null;next=null;options=null;
        }
        @Override public void chargeNow(boolean on){charging.requests().setImmidiateChargingState(new EtrakChargingAPI.Response.Adapter(),on);}
    }

    private static final Logic logic=new Logic(new FactoryCar(),()->System.nanoTime()/1000000);
    private ChargeControl(){}
    private static void report(String what,Throwable error){System.err.println("[CHARGE CONTROL] "+what+" failed: "+error);}
    /** HMI thread, repeated calls are free. */
    static void want(boolean visible){logic.want(visible);}
    static State snapshot(){return logic.snapshot();}
    static void tap(boolean now){logic.tap(now);}
}
