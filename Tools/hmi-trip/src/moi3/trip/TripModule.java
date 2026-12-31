package moi3.trip;

import com.lge.mib3oi.dsi.base.ServiceManager;
import de.vw.mib.asl.clientapi.ASLClientAPIRegistry;
import de.vw.mib.asl.clientapi.car.etrak.energymonitor.EnergyFlowFeatureStates;
import de.vw.mib.asl.clientapi.car.etrak.energymonitor.EtrakEnergyMonitorAPI;
import de.vw.mib.asl.clientapi.car.tripcomputer.TripComputerAPI;
import de.vw.mib.asl.clientapi.car.unit.CarUnitAPI.Enumerations.Unit;
import de.vw.mib.asl.clientapi.car.unit.UnitBasedDouble;
import de.vw.mib.asl.clientapi.navigation.baseservice.CarPosition;
import de.vw.mib.asl.clientapi.navigation.baseservice.NavigationBaseServiceAPI;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.Map;
import java.util.concurrent.*;
import moi3.datamonitor.TileFeed;
import org.osgi.framework.ServiceReference;

/** Read-only trip recorder. Samples at every tick, about once per second, on the HMI thread; all file work runs on its own thread. */
public final class TripModule {
    static final String DIRECTORY="moi3-hmi-trips",DISABLE="DISABLE";
    private static final String[] IDS={"dsi.vehicleSpeed","soc","battery.remainingEnergy","fuel.remaining","boardnet.voltage","elec","power","rsi.engine.power","rpm","drive.torque","acceleratorPosition","brakePressure"};
    private static final long SAMPLE_MS=800,RETRY_MS=5000,EXPORT_MS=15000;
    private static final Path DIR=Boolean.getBoolean("moi3.oncar")?Paths.get("/vw",DIRECTORY):Paths.get(System.getProperty("moi3.local.root",""),"tmp",DIRECTORY);
    private static final TripLog log=new TripLog(DIR);
    private static final TripExport export=new TripExport(Paths.get(System.getProperty("moi3.local.root","/")),DIR,DIR.resolveSibling("moi3-hmi-observations"));
    private static final ExecutorService writer=Executors.newSingleThreadExecutor(task->{Thread thread=new Thread(task,"HMI-trip-log");thread.setDaemon(true);thread.setPriority(Thread.MIN_PRIORITY);return thread;});
    private static final ExecutorService copier=Executors.newSingleThreadExecutor(task->{Thread thread=new Thread(task,"HMI-trip-export");thread.setDaemon(true);thread.setPriority(Thread.MIN_PRIORITY);return thread;});
    private static final java.util.concurrent.atomic.AtomicBoolean exporting=new java.util.concurrent.atomic.AtomicBoolean();
    private static final class Reading {final double value;final String unit;Reading(double value,String unit){this.value=value;this.unit=unit;}}
    private static final Reading NONE=new Reading(Double.NaN,"");
    private static volatile Reading electric=NONE,fuel=NONE;private static volatile String position="\t",town="",flow="\t\t";
    private static TripComputerAPI trip;private static NavigationBaseServiceAPI navigation;private static EtrakEnergyMonitorAPI energy;
    private static long lastSample=Long.MIN_VALUE/2,lastTry=Long.MIN_VALUE/2,lastExport=Long.MIN_VALUE/2;private static Boolean disabled;

    private static final TripComputerAPI.Listener consumption=new TripComputerAPI.Listener.Adapter() {
        @Override public void updateCurrentConsumptionElectricalDouble(boolean valid,UnitBasedDouble value){electric=reading(valid,value);}
        @Override public void updateCurrentConsumptionCombustionDouble(boolean valid,UnitBasedDouble value){fuel=reading(valid,value);}
    };
    private static final NavigationBaseServiceAPI.Listener place=new NavigationBaseServiceAPI.Listener.Adapter() {
        @Override public void updateCarPosition(boolean valid,CarPosition value) {
            boolean usable=valid&&value!=null&&value.isValiditySet()&&value.getValidity()==NavigationBaseServiceAPI.Enumerations.LocationValidation.VALID
                &&value.isLatitudeSet()&&value.isLongitudeSet();
            position=usable?clean(value.getLatitude())+"\t"+clean(value.getLongitude()):"\t";
            town=usable&&value.isCitySet()?clean(value.getCity()):"";
        }
    };
    /** 1 active, 0 inactive; blank when the car does not support or report it. */
    private static final EtrakEnergyMonitorAPI.Listener energyFlow=new EtrakEnergyMonitorAPI.Listener.Adapter() {
        @Override public void updateEnergyFlowFeatureStates(boolean valid,EnergyFlowFeatureStates value) {
            flow=!valid||value==null?"\t\t":state(value.isCombustionEngineSet(),value.getCombustionEngine())+"\t"
                +motor(value)+"\t"+state(value.isAirConditionSet(),value.getAirCondition());
        }
    };
    /** The factory updater fills the front and rear motor; the combined field may stay unset. */
    private static String motor(EnergyFlowFeatureStates value) {
        String all=state(value.isElectricMotorSet(),value.getElectricMotor());if(!all.isEmpty())return all;
        String front=state(value.isElectricMotorFrontSet(),value.getElectricMotorFront()),rear=state(value.isElectricMotorRearSet(),value.getElectricMotorRear());
        return "1".equals(front)||"1".equals(rear)?"1":front.isEmpty()?rear:front;
    }
    private static String state(boolean set,int value){return set&&(value==0||value==1)?Integer.toString(value):"";}
    private TripModule(){}

    public static void tick() {
        if(disabled==null)disabled=Files.exists(DIR.resolve(DISABLE));
        if(disabled)return;
        long now=System.nanoTime()/1000000;
        if(now-lastSample<SAMPLE_MS)return;
        lastSample=now;
        TileFeed.request("trip-log",IDS);
        LiveConsumption.tick();
        if((trip==null||navigation==null||energy==null||!DirectCar.complete())&&now-lastTry>=RETRY_MS){lastTry=now;connect();}
        Map<String,String> feed=TileFeed.snapshot();
        double speed=DirectCar.get("speed.kmh");if(Double.isNaN(speed))speed=speedKmh(feed);
        Reading power=electric,petrol=fuel;
        if(Double.isNaN(power.value)){DirectCar.Consumption c=DirectCar.consumption("electric");power=new Reading(c.value,c.unit);}
        if(Double.isNaN(petrol.value)){DirectCar.Consumption c=DirectCar.consumption("petrol");petrol=new Reading(c.value,c.unit);}
        TripMath.Sample sample=new TripMath.Sample(now,speed,TripMath.powerKw(power.value,power.unit,speed),TripMath.fuelLph(petrol.value,petrol.unit,speed),rpm(feed),DirectCar.get("accel.longitudinal.g"));
        DirectCar.put("power.kw",sample.powerKw,power.value+" "+power.unit);DirectCar.put("fuel.lph",sample.fuelLph,petrol.value+" "+petrol.unit);
        // The feed can hold on to an old value for hours, so the direct source comes first.
        String charge=TripLog.number(DirectCar.get("soc.pct"));if(charge.isEmpty())charge=TripLog.number(DirectCar.get("soc2.pct"));if(charge.isEmpty())charge=raw(feed,"soc");
        String volt=TripLog.number(DirectCar.get("volt.12"));if(volt.isEmpty())volt=raw(feed,"boardnet.voltage");
        String extra=charge+"\t"+raw(feed,"battery.remainingEnergy")+"\t"+raw(feed,"fuel.remaining")+"\t"+volt+"\t"+position
            +"\t"+TripLog.number(power.value)+"\t"+power.unit+"\t"+TripLog.number(petrol.value)+"\t"+petrol.unit+"\t"+flow+alternatives(feed);
        long wall=System.currentTimeMillis();
        BoardMeter.Reading memories=DirectCar.memories();
        final String in=town;
        writer.execute(()->{log.town(in);log.sample(sample,extra,wall,memories);});
        if(now-lastExport<EXPORT_MS||!exporting.compareAndSet(false,true))return;
        // On its own thread: a slow stick must not hold up the recording. While driving, the growing file of this trip waits.
        lastExport=now;final String skip=speed>=TripLog.MOVING_KMH?log.current():null;
        copier.execute(()->{
            try {
                check(now);
                export.run(skip);
            }finally{exporting.set(false);}
        });
    }
    private static final long CHECK_MS=120000,CHECK_BYTES=65536;private static long firstCheck=-1;private static Boolean noted;
    /** What the sources of the outside temperature and the belt really send: two minutes after the start, and when the temperature comes or goes. */
    private static void check(long now) {
        if(firstCheck<0)firstCheck=now;
        boolean known=!Double.isNaN(DirectCar.get("outside.c"));
        if(now-firstCheck<CHECK_MS||noted!=null&&noted==known)return;
        noted=known;StringBuilder text=new StringBuilder();
        for(Map.Entry<String,String> one:DirectCar.said().entrySet())if(one.getKey().matches("live\\..*|outside\\..*|belt\\..*|soc\\.pct"))text.append(System.currentTimeMillis()).append('\t').append(one.getKey()).append('\t').append(clean(one.getValue())).append('\n');
        try {
            Path folder=DIR.resolveSibling("moi3-hmi-observations"),file=folder.resolve("observations-check.tsv");Files.createDirectories(folder);
            boolean append=Files.exists(file)&&Files.size(file)<CHECK_BYTES;
            Files.write(file,text.toString().getBytes(StandardCharsets.UTF_8),StandardOpenOption.CREATE,StandardOpenOption.WRITE,append?StandardOpenOption.APPEND:StandardOpenOption.TRUNCATE_EXISTING);
        }catch(IOException|RuntimeException error){System.err.println("[TRIP LOG] check file: "+error);}
    }
    private static double rpm(Map<String,String> feed){try{return Double.parseDouble(either(feed,"rpm","rpm"));}catch(NumberFormatException absent){return Double.NaN;}}
    private static void connect() {
        try {
            ServiceReference reference=ServiceManager.bundleContext.getServiceReference(ASLClientAPIRegistry.class.getName());
            if(reference==null)return;
            ASLClientAPIRegistry registry=(ASLClientAPIRegistry)ServiceManager.bundleContext.getService(reference);
            if(registry==null)return;
            DirectCar.connect(registry);
            if(trip==null) {
                TripComputerAPI api=(TripComputerAPI)registry.getAPI(TripComputerAPI.class,0);
                if(api!=null) {
                    api.attributes().subscribe(consumption,TripComputerAPI.Attributes.CurrentConsumptionElectricalDouble);
                    api.attributes().subscribe(consumption,TripComputerAPI.Attributes.CurrentConsumptionCombustionDouble);
                    trip=api;
                }
            }
            if(navigation==null) {
                NavigationBaseServiceAPI api=(NavigationBaseServiceAPI)registry.getAPI(NavigationBaseServiceAPI.class,0);
                if(api!=null){api.attributes().subscribe(place,NavigationBaseServiceAPI.Attributes.CarPosition);navigation=api;}
            }
            if(energy==null) {
                EtrakEnergyMonitorAPI api=(EtrakEnergyMonitorAPI)registry.getAPI(EtrakEnergyMonitorAPI.class,0);
                if(api!=null){api.attributes().subscribe(energyFlow,EtrakEnergyMonitorAPI.Attributes.EnergyFlowFeatureStates);energy=api;}
            }
        }catch(Exception|LinkageError error){System.err.println("[TRIP LOG] source unavailable: "+error);}
    }
    private static Reading reading(boolean valid,UnitBasedDouble value) {
        if(!valid||value==null||!value.isValueSet()||!value.isUnitSet())return NONE;
        String restriction=value.isRestrictionSet()?value.getRestriction():null;
        if("init".equalsIgnoreCase(restriction)||"error".equalsIgnoreCase(restriction))return NONE;
        return new Reading(value.getValue(),unit(value.getUnit()));
    }
    static String unit(int unit) {
        switch(unit) {
            case Unit.KILOWATTS:return "kW";
            case Unit.KILOWATTHOURS_PER_100KM:return "kWh_per_100km";
            case Unit.KILOMETERS_PER_KILOWATTHOUR:return "km_per_kWh";
            case Unit.LITERS_PER_HOUR:return "l_per_h";
            case Unit.LITERS_PER_100KM:return "l_per_100km";
            case Unit.KILOMETERS_PER_LITER:return "km_per_l";
            default:return "enum:"+unit;
        }
    }
    private static double speedKmh(Map<String,String> feed) {
        String raw=raw(feed,"dsi.vehicleSpeed"),unit=feed.get("dsi.vehicleSpeed.unit");
        if(raw.isEmpty()||unit==null)return Double.NaN;
        try {
            double value=Double.parseDouble(raw);
            return unit.startsWith("km")?value:unit.startsWith("m")?value*1.609344:Double.NaN;
        }catch(NumberFormatException error){return Double.NaN;}
    }
    /** Other power readings the car offers, unconverted, to find out which one matches the measured battery use. */
    private static String alternatives(Map<String,String> feed) {
        return "\t"+raw(feed,"elec")+"\t"+unit(feed,"elec")+"\t"+either(feed,"power","raw.powermeter")+"\traw"
            +"\t"+raw(feed,"rsi.engine.power")+"\t"+TripLog.number(DirectCar.get("raw.output"))+"\t"+either(feed,"rpm","rpm")+"\t"+raw(feed,"drive.torque")
            +"\t"+reading("comfort")+"\t"+reading("average.electric")+"\t"+reading("average.petrol")+"\t"+TripLog.number(DirectCar.get("raw.recovered"))
            +"\t"+either(feed,"acceleratorPosition","throttle.pct")+"\t"+either(feed,"brakePressure","brake.bar")+"\t"+TripLog.number(DirectCar.get("torque.nm"))+"\t"+TripLog.number(DirectCar.get("braking"))+"\t"+TripFeed.can()+"\t"+TripLog.number(DirectCar.get("limit.kmh"))+"\t"+DirectCar.signs()+direct("gear","accel.lateral.g","accel.longitudinal.g","oil.c","coolant.c","gearbox.c")+"\t"+TripLog.number(TripFeed.climate())+"\t"+LiveConsumption.cells();
    }
    private static String either(Map<String,String> feed,String id,String direct){String value=TripLog.number(DirectCar.get(direct));return value.isEmpty()?raw(feed,id):value;}
    private static String direct(String... keys){StringBuilder text=new StringBuilder();for(String key:keys)text.append('\t').append(TripLog.number(DirectCar.get(key)));return text.toString();}
    private static String reading(String name){DirectCar.Consumption c=DirectCar.consumption(name);return TripLog.number(c.value)+"\t"+c.unit;}
    private static String unit(Map<String,String> feed,String id){return raw(feed,id).isEmpty()?"":clean(feed.get(id+".unit"));}
    /** Empty unless the feed marks the reading valid. */
    private static String raw(Map<String,String> feed,String id) {
        String value=feed.get(id+".raw");
        return value!=null&&"true".equals(feed.get(id+".valid"))&&"true".equals(feed.get(id+".supported"))?clean(value):"";
    }
    private static String clean(String text){return text==null?"":text.replaceAll("[\\t\\r\\n]"," ");}
}
