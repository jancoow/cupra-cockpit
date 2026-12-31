package moi3.dashboard;

import com.lge.mib3oi.dsi.base.ServiceManager;
import de.vw.mib.asl.clientapi.ASLClientAPIRegistry;
import de.vw.mib.asl.clientapi.car.chargingmanagement.core.ChargingProcessInformationAPI;
import de.vw.mib.asl.clientapi.car.chargingmanagement.core.ChargingProcessInformationContainer;
import de.vw.mib.asl.clientapi.car.etrak.energymonitor.EnergyFlowFeatureStates;
import de.vw.mib.asl.clientapi.car.etrak.energymonitor.EtrakEnergyMonitorAPI;
import de.vw.mib.asl.clientapi.car.etrak.rangemonitor.EtrakRangeMonitorAPI;
import de.vw.mib.asl.clientapi.car.unit.CarUnitAPI.Enumerations.Unit;
import de.vw.mib.asl.clientapi.car.unit.UnitBasedDouble;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import moi3.datamonitor.TileFeed;
import moi3.trip.DirectCar;
import moi3.trip.TripFeed;
import org.osgi.framework.ServiceReference;

/** Read-only live source for the dashboard. Subscribed only while a page is visible; never sends anything to the car. */
final class LiveReadings {
    private static final String CONSUMER="dashboard";
    private static final String[] IDS={"dsi.vehicleSpeed","gear.current","gear.reverse","elec","soc","battery.remainingEnergy","fuel","fuel.remaining",
        "boardnet.voltage","voltage","rpm","oil","coolant","gearbox","outside.temperature","accel.lateral","accel.longitudinal","acceleratorPosition","brakePressure"};
    private static final long RETRY_MS=5000;
    private static final double KM_PER_MILE=1.609344,G=9.80665;
    private static final DateTimeFormatter CLOCK=DateTimeFormatter.ofPattern("HH:mm");
    private static final java.util.Set<String> FAST=new java.util.HashSet<String>(java.util.Arrays.asList("speed.kmh","power.kw","rpm","accel.lateral.g","accel.longitudinal.g"));
    private static Map<String,Double> converted=none();private static long convertedAt=Long.MIN_VALUE/2;
    private static volatile boolean wanted;
    private static volatile Map<String,Double> flow=none(),charge=none();
    private static volatile int electricRange=-1,rangeUnit=-1;
    private static EtrakEnergyMonitorAPI energy;private static EtrakRangeMonitorAPI range;private static ChargingProcessInformationAPI charging;
    private static long lastTry=Long.MIN_VALUE/2;

    private static final EtrakEnergyMonitorAPI.Listener energyListener=new EtrakEnergyMonitorAPI.Listener.Adapter() {
        @Override public void updateEnergyFlowFeatureStates(boolean valid,EnergyFlowFeatureStates value){if(wanted)flow=valid&&value!=null?flow(value):none();}
    };
    private static final EtrakRangeMonitorAPI.Listener rangeListener=new EtrakRangeMonitorAPI.Listener.Adapter() {
        @Override public void updateElectricRangeValue(boolean valid,int value){if(wanted)electricRange=valid?value:-1;}
        @Override public void updateElectricRangeUnit(boolean valid,int value){if(wanted)rangeUnit=valid?value:-1;}
    };
    private static final ChargingProcessInformationAPI.Listener chargingListener=new ChargingProcessInformationAPI.Listener.Adapter() {
        @Override public void updateChargingProcessInformation(boolean valid,ChargingProcessInformationContainer value){if(wanted)charge=valid&&value!=null?charge(value):none();}
    };
    private LiveReadings(){}

    /** HMI thread, about once per second. */
    static void want(boolean visible) {
        if(!visible){if(wanted)release();return;}
        wanted=true;
        TileFeed.request(CONSUMER,IDS);
        long now=System.nanoTime()/1000000;
        if((energy==null||range==null||charging==null)&&now-lastTry>=RETRY_MS){lastTry=now;connect();}
    }
    /** The feed can hold on to an old value of these for hours. */
    private static final java.util.Set<String> LIVE=new java.util.HashSet<String>(java.util.Arrays.asList("soc.pct","volt.12","oil.c","coolant.c"));
    private static final java.util.Set<String> moved=new java.util.HashSet<String>();
    private static double or(Double value){return value==null||value.isNaN()?-1:value;}
    static Readings snapshot() {
        if(!wanted)return Readings.EMPTY;
        // The feed snapshot is large; once per second is enough, and the fast values below come from DirectCar.
        long now=System.nanoTime()/1000000;
        if(now-convertedAt>=1000){converted=convert(TileFeed.snapshot(),TripFeed.snapshot());convertedAt=now;}
        Map<String,Double> values=new HashMap<String,Double>(converted);
        // Data Monitor first; a value it does not deliver comes straight from the factory API.
        Map<String,Double> direct=DirectCar.snapshot();if(!direct.containsKey("soc.pct")&&direct.containsKey("soc2.pct"))direct.put("soc.pct",direct.get("soc2.pct"));direct.remove("soc2.pct");
        for(Map.Entry<String,Double> entry:direct.entrySet())if(FAST.contains(entry.getKey())||LIVE.contains(entry.getKey())||!values.containsKey(entry.getKey()))values.put(entry.getKey(),entry.getValue());
        // A pedal is shown only after it has moved: some cars keep sending zero.
        for(String pedal:new String[]{"throttle.pct","brake.bar"}){
            double value=Math.max(or(converted.get(pedal)),or(direct.get(pedal)));if(value>1)moved.add(pedal);
            if(moved.contains(pedal))values.put(pedal,Math.max(0,value));else values.remove(pedal);
        }
        values.putAll(flow);values.putAll(charge);
        Double speed=values.get("speed.kmh");
        double live=speed==null?Double.NaN:moi3.trip.LiveConsumption.kw(speed);
        if(!values.containsKey("power.kw")&&!Double.isNaN(live))put(values,"power.kw",smooth(live,now));
        else power=Double.NaN;
        Double watts=CanReader.climateWatts();if(watts!=null)put(values,"climate.kw",watts/1000);
        put(values,"range.electric.km",rangeKm(electricRange,rangeUnit));
        Double all=values.get("range.total.km"),electric=values.get("range.electric.km");
        if(all!=null&&electric!=null)put(values,"range.petrol.km",atLeastZero(all-electric));
        return new Readings(values,LocalTime.now().format(CLOCK));
    }

    private static double power=Double.NaN;private static long powerAt;
    /** Calms the shaking of the sensor; a real change is through in about a second. */
    private static double smooth(double kw,long now) {
        kw=Math.max(-60,Math.min(130,kw));
        power=Double.isNaN(power)||now-powerAt>3000?kw:power+(kw-power)*(1-Math.exp((powerAt-now)/500.0));powerAt=now;return power;
    }

    private static void connect() {
        ASLClientAPIRegistry registry;
        try {
            if(ServiceManager.bundleContext==null)return;
            ServiceReference reference=ServiceManager.bundleContext.getServiceReference(ASLClientAPIRegistry.class.getName());
            registry=reference==null?null:(ASLClientAPIRegistry)ServiceManager.bundleContext.getService(reference);
        }catch(Exception|LinkageError error){failure("registry",error);return;}
        if(registry==null)return;
        if(energy==null)try {
            EtrakEnergyMonitorAPI api=(EtrakEnergyMonitorAPI)registry.getAPI(EtrakEnergyMonitorAPI.class,0);
            if(api!=null){api.attributes().subscribe(energyListener,EtrakEnergyMonitorAPI.Attributes.EnergyFlowFeatureStates);energy=api;}
        }catch(Exception|LinkageError error){failure("energy flow",error);}
        if(range==null)try {
            EtrakRangeMonitorAPI api=(EtrakRangeMonitorAPI)registry.getAPI(EtrakRangeMonitorAPI.class,0);
            if(api!=null) {
                api.attributes().subscribe(rangeListener,EtrakRangeMonitorAPI.Attributes.ElectricRangeUnit);
                api.attributes().subscribe(rangeListener,EtrakRangeMonitorAPI.Attributes.ElectricRangeValue);
                range=api;
            }
        }catch(Exception|LinkageError error){failure("range",error);}
        if(charging==null)try {
            ChargingProcessInformationAPI api=(ChargingProcessInformationAPI)registry.getAPI(ChargingProcessInformationAPI.class,0);
            if(api!=null){api.attributes().subscribe(chargingListener,ChargingProcessInformationAPI.Attributes.ChargingProcessInformation);charging=api;}
        }catch(Exception|LinkageError error){failure("charging",error);}
    }
    private static void release() {
        wanted=false;
        TileFeed.request(CONSUMER,new String[0]);
        if(energy!=null)try{energy.attributes().unsubscribe(energyListener,EtrakEnergyMonitorAPI.Attributes.EnergyFlowFeatureStates);}
            catch(Exception|LinkageError error){failure("energy flow release",error);}
        if(range!=null)for(int attribute:new int[]{EtrakRangeMonitorAPI.Attributes.ElectricRangeUnit,EtrakRangeMonitorAPI.Attributes.ElectricRangeValue})
            try{range.attributes().unsubscribe(rangeListener,attribute);}catch(Exception|LinkageError error){failure("range release",error);}
        if(charging!=null)try{charging.attributes().unsubscribe(chargingListener,ChargingProcessInformationAPI.Attributes.ChargingProcessInformation);}
            catch(Exception|LinkageError error){failure("charging release",error);}
        energy=null;range=null;charging=null;lastTry=Long.MIN_VALUE/2;
        flow=none();charge=none();electricRange=rangeUnit=-1;converted=none();convertedAt=Long.MIN_VALUE/2;
    }
    private static void failure(String source,Throwable error){System.err.println("[DASHBOARD] "+source+" unavailable: "+error);}

    // ---- conversion: pure functions, NaN means unavailable -----------------------------------------------------------
    static Map<String,Double> convert(Map<String,String> feed,Map<String,Double> trip) {
        Map<String,Double> out=new HashMap<String,Double>();
        for(Map.Entry<String,Double> entry:trip.entrySet())if(entry.getValue()!=null)put(out,"trip."+entry.getKey(),entry.getValue());
        put(out,"speed.kmh",first(speedKmh(number(feed,"dsi.vehicleSpeed",true),unit(feed,"dsi.vehicleSpeed")),trip.get("speed.kmh")));
        // "elec" of the feed is left out: in the car it stood still at 0.4 kW for hours, also while driving.
        put(out,"throttle.pct",within(withUnit(feed,"acceleratorPosition",true,"percent"),0,100));put(out,"brake.bar",withUnit(feed,"brakePressure",true,"bar"));
        put(out,"power.kw",first(trip.get("power.kw")));
        put(out,"fuel.lph",first(trip.get("fuel.lph")));
        double gear=number(feed,"gear.current",false);
        boolean reverse=usable(feed,"gear.reverse",false)&&"active".equals(feed.get("gear.reverse.raw"));
        if(!reverse&&gear>=1&&gear<=10&&gear==Math.rint(gear))put(out,"gear",gear);
        put(out,"soc.pct",within(withUnit(feed,"soc",false,"percent"),0,100));
        put(out,"fuel.pct",within(withUnit(feed,"fuel",false,"percent"),0,100));
        put(out,"battery.kwh",atLeastZero(withUnit(feed,"battery.remainingEnergy",true,"kWh")));
        put(out,"fuel.l",atLeastZero(withUnit(feed,"fuel.remaining",true,"L")));
        put(out,"volt.12",first(withUnit(feed,"boardnet.voltage",true,"V"),withUnit(feed,"voltage",false,"V")));
        // The factory rpm field carries no unit; the existing rpm tile reads it as 1/min as well.
        String rpm=unit(feed,"rpm");
        if("?".equals(rpm)||"rpm".equals(rpm)||"1/min".equals(rpm))put(out,"rpm",atLeastZero(number(feed,"rpm",true)));
        put(out,"oil.c",real(celsius(number(feed,"oil",false),unit(feed,"oil"))));
        put(out,"coolant.c",real(celsius(number(feed,"coolant",false),unit(feed,"coolant"))));
        put(out,"gearbox.c",real(celsius(number(feed,"gearbox",false),unit(feed,"gearbox"))));
        put(out,"outside.c",within(celsius(number(feed,"outside.temperature",false),unit(feed,"outside.temperature")),-50,76));
        put(out,"accel.lateral.g",gForce(number(feed,"accel.lateral",true),unit(feed,"accel.lateral")));
        put(out,"accel.longitudinal.g",gForce(number(feed,"accel.longitudinal",true),unit(feed,"accel.longitudinal")));
        return out;
    }
    /** 192 is what this car sends while it has no reading; nothing in it runs that hot. */
    private static double real(double celsius){return celsius>-60&&celsius<180?celsius:Double.NaN;}
    /** fresh: live samples only. Otherwise TileFeed's "LAST KNOWN" value of a slow signal is accepted too. */
    static boolean usable(Map<String,String> feed,String id,boolean fresh) {
        String state=feed.get(id+".state");
        return "true".equals(feed.get(id+".valid"))&&"true".equals(feed.get(id+".supported"))&&("VALID".equals(state)||!fresh&&"LAST KNOWN".equals(state));
    }
    static double number(Map<String,String> feed,String id,boolean fresh) {
        String raw=feed.get(id+".raw");
        if(raw==null||!usable(feed,id,fresh))return Double.NaN;
        try{double value=Double.parseDouble(raw);return Double.isInfinite(value)?Double.NaN:value;}catch(NumberFormatException error){return Double.NaN;}
    }
    private static String unit(Map<String,String> feed,String id){String unit=feed.get(id+".unit");return unit==null?"":unit;}
    static double withUnit(Map<String,String> feed,String id,boolean fresh,String unit){return unit.equals(unit(feed,id))?number(feed,id,fresh):Double.NaN;}
    static double speedKmh(double value,String unit){return "km/h".equals(unit)?value:"mph".equals(unit)?value*KM_PER_MILE:Double.NaN;}
    /** enum:0 and enum:1 are the factory temperature enumeration, as in the existing temperature tiles. */
    static double celsius(double value,String unit) {
        if("C".equals(unit)||"enum:0".equals(unit))return value;
        return "F".equals(unit)||"enum:1".equals(unit)?(value-32)/1.8:Double.NaN;
    }
    static double gForce(double value,String unit){return "g".equals(unit)?value:"m/s^2".equals(unit)?value/G:Double.NaN;}
    /** The factory value is in tenths, see its ElectricRangeValueHelper. */
    static double rangeKm(int value,int unit) {
        if(value<0)return Double.NaN;
        return unit==EtrakRangeMonitorAPI.Enumerations.DistanceUnit.KM?value/10d:unit==EtrakRangeMonitorAPI.Enumerations.DistanceUnit.MILES?value/10d*KM_PER_MILE:Double.NaN;
    }
    static double chargeKw(double value,int unit){return value>=0&&(unit==Unit.KILOWATTS||unit==Unit.KILOWATTHOURS_PER_HOUR)?value:Double.NaN;}
    static double minutes(double value,int unit){return value>=0&&unit==Unit.MINUTES?value:Double.NaN;}
    static double flowState(boolean set,int state){return set&&(state==0||state==1)?state:Double.NaN;}
    /** The factory service fills front and rear; the combined field is used first when it is set. */
    static double motorState(double combined,double front,double rear) {
        if(!Double.isNaN(combined))return combined;
        return front==1||rear==1?1:Double.isNaN(front)?rear:front;
    }
    private static Map<String,Double> flow(EnergyFlowFeatureStates value) {
        Map<String,Double> out=new HashMap<String,Double>();
        put(out,"flow.engine",flowState(value.isCombustionEngineSet(),value.getCombustionEngine()));
        put(out,"flow.motor",motorState(flowState(value.isElectricMotorSet(),value.getElectricMotor()),
            flowState(value.isElectricMotorFrontSet(),value.getElectricMotorFront()),flowState(value.isElectricMotorRearSet(),value.getElectricMotorRear())));
        put(out,"flow.ac",flowState(value.isAirConditionSet(),value.getAirCondition()));
        return out;
    }
    private static Map<String,Double> charge(ChargingProcessInformationContainer value) {
        Map<String,Double> out=new HashMap<String,Double>();
        UnitBasedDouble power=value.isChargePowerSet()?value.getChargePower():null,time=value.isRemainingChargeTimeCompleteSet()?value.getRemainingChargeTimeComplete():null;
        if(readable(power))put(out,"charge.kw",chargeKw(power.getValue(),power.getUnit()));
        if(readable(time))put(out,"charge.minutes",minutes(time.getValue(),time.getUnit()));
        if(value.isCurrentChargeStateSet()&&value.getCurrentChargeState()>=0&&value.getCurrentChargeState()<=7)put(out,"charge.state",value.getCurrentChargeState());
        return out;
    }
    private static boolean readable(UnitBasedDouble value) {
        if(value==null||!value.isValueSet()||!value.isUnitSet())return false;
        String restriction=value.isRestrictionSet()?value.getRestriction():null;
        return !"init".equalsIgnoreCase(restriction)&&!"error".equalsIgnoreCase(restriction);
    }
    private static double first(Double... values){for(Double value:values)if(value!=null&&!Double.isNaN(value))return value;return Double.NaN;}
    private static double within(double value,double low,double high){return value>=low&&value<=high?value:Double.NaN;}
    private static double atLeastZero(double value){return value>=0?value:Double.NaN;}
    private static void put(Map<String,Double> out,String key,double value){if(!Double.isNaN(value)&&!Double.isInfinite(value))out.put(key,value);}
    private static Map<String,Double> none(){return Collections.<String,Double>emptyMap();}
}
