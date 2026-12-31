package moi3.trip;

import de.vw.mib.asl.clientapi.ASLClientAPIRegistry;
import de.vw.mib.asl.clientapi.car.boardcomputer.CarBoardComputerAPI;
import de.vw.mib.asl.clientapi.car.etrak.energymonitor.EtrakEnergyMonitorAPI;
import de.vw.mib.asl.clientapi.car.hybrid.CarHybridAPI;
import de.vw.mib.asl.clientapi.car.offroad.*;
import de.vw.mib.asl.clientapi.car.unit.CarUnitAPI.Enumerations.Unit;
import de.vw.mib.asl.clientapi.car.unit.UnitBasedDouble;
import de.vw.mib.asl.clientapi.car.unit.UnitBasedInteger;
import de.vw.mib.asl.framework.api.dsiproxy.DSIProxy;
import de.vw.mib.asl.framework.api.dsiproxy.DSIProxyFactory;
import de.vw.mib.asl.framework.api.dsiproxy.DSIProxyInterceptor;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import org.dsi.ifc.base.DSIListener;
import org.dsi.ifc.cardriverassistance.*;
import org.dsi.ifc.carhybrid.DSICarHybrid;
import org.dsi.ifc.carhybrid.DSICarHybridListener;
import org.dsi.ifc.carkombi.*;
import org.dsi.ifc.carvehiclestates.*;
import org.dsi.ifc.global.CarBCConsumption;
import org.dsi.ifc.global.CarBCDistance;
import org.dsi.ifc.global.CarBCSpeed;
import org.dsi.ifc.global.CarBCTemperature;
import org.dsi.ifc.global.CarConstants;

/**
 * Read-only values taken straight from the factory APIs, for when Data Monitor's TileFeed delivers nothing.
 * The vehicle-state callbacks report changes only; setNotification makes the car send the current value once as well.
 * Keys as in the dashboard: speed.kmh rpm accel.lateral.g accel.longitudinal.g volt.12 gear gearbox.c soc.pct oil.c coolant.c
 * range.total.km power.kw fuel.lph; raw.powermeter and raw.output are unconverted. Absent means unavailable.
 */
public final class DirectCar {
    private static final double KM_PER_MILE=1.609344,G=9.80665;
    private static final Map<String,Double> values=new ConcurrentHashMap<String,Double>();
    /** What each source last said, for the check screen. */
    private static final Map<String,String> said=new ConcurrentHashMap<String,String>();
    private static CarBoardComputerAPI board;private static CarOffroadAPI offroad;private static EtrakEnergyMonitorAPI energy;private static CarHybridAPI hybrid;private static DSICarVehicleStates states;private static DSICarKombi kombi;private static DSICarHybrid hybridState;
    private static final int[] STATES={DSICarVehicleStates.ATTR_DYNAMICVEHICLEINFOHIGHFREQUENT,DSICarVehicleStates.ATTR_DYNAMICVEHICLEINFOMIDFREQUENT};
    private DirectCar(){}

    public static Map<String,Double> snapshot(){return new HashMap<String,Double>(values);}
    /** What every source last said, as text. */
    public static Map<String,String> said(){return new TreeMap<String,String>(said);}
    private static volatile Object high,mid;
    /** Every field of the two vehicle-state messages as the car last sent them. */
    public static Map<String,String> states() {
        Map<String,String> all=new TreeMap<String,String>();
        for(Object message:new Object[]{high,mid})if(message!=null)for(java.lang.reflect.Field field:message.getClass().getFields())try {
            if(java.lang.reflect.Modifier.isStatic(field.getModifiers()))continue;
            Object value=field.get(message);
            if(value instanceof CarBCSpeed)value=((CarBCSpeed)value).speedValue+" state "+((CarBCSpeed)value).speedValueState;
            all.put(field.getName(),String.valueOf(value));
        }catch(IllegalAccessException|RuntimeException hidden){}
        return all;
    }
    static double get(String key){Double value=values.get(key);return value==null?Double.NaN:value;}
    static void put(String key,double value,String raw) {
        said.put(key,raw);
        if(Double.isNaN(value)||Double.isInfinite(value))values.remove(key);else values.put(key,value);
    }
    static boolean complete(){return board!=null&&offroad!=null&&energy!=null&&hybrid!=null&&states!=null&&kombi!=null&&hybridState!=null&&assistance!=null;}

    private static final CarBoardComputerAPI.Listener boardListener=new CarBoardComputerAPI.Listener.Adapter() {
        @Override public void updateCurrentSpeedInteger(boolean valid,UnitBasedInteger value){if(!said.containsKey("fast"))put("speed.kmh",distance(valid,value,Unit.KILOMETERS_PER_HOUR,Unit.MILES_PER_HOUR),raw(valid,value));}
        @Override public void updateShortTermDrivenDistance(boolean valid,UnitBasedDouble value){memory("trip.short.asl.km",valid,value);}
        @Override public void updateShortTermAverageConsumptionPrimaryEngine(boolean valid,UnitBasedDouble value){memory("trip.short.asl.l100",valid,value);}
        @Override public void updateShortTermAverageConsumptionSecondaryEngine(boolean valid,UnitBasedDouble value){memory("trip.short.asl.kwh100",valid,value);}
        @Override public void updateLongTermDrivenDistance(boolean valid,UnitBasedDouble value){memory("trip.long.asl.km",valid,value);}
        @Override public void updateLongTermAverageConsumptionPrimaryEngine(boolean valid,UnitBasedDouble value){memory("trip.long.asl.l100",valid,value);}
        @Override public void updateLongTermAverageConsumptionSecondaryEngine(boolean valid,UnitBasedDouble value){memory("trip.long.asl.kwh100",valid,value);}
        @Override public void updateCycleDrivenDistance(boolean valid,UnitBasedDouble value){memory("trip.cycle.asl.km",valid,value);}
        @Override public void updateCycleAverageConsumptionPrimaryEngine(boolean valid,UnitBasedDouble value){memory("trip.cycle.asl.l100",valid,value);}
        @Override public void updateCycleAverageConsumptionSecondaryEngine(boolean valid,UnitBasedDouble value){memory("trip.cycle.asl.kwh100",valid,value);}
        @Override public void updateRangeTotal(boolean valid,UnitBasedInteger value){put("range.total.km",distance(valid,value,Unit.KILOMETERS,Unit.MILES),raw(valid,value));}
    };
    private static final CarOffroadAPI.Listener offroadListener=new CarOffroadAPI.Listener.Adapter() {
        @Override public void updateOilTemperature(boolean valid,OilTemperature v){put("oil.c",v==null?Double.NaN:celsius(valid&&v.isValueSet()&&v.isValidSet()&&v.getValid(),v.getValue(),v.getUnit()),v==null?"null":valid+"/"+v.getValid()+" "+v.getValue()+" unit "+v.getUnit());}
        @Override public void updateCoolantTemperature(boolean valid,CoolantTemperature v){put("coolant.c",v==null?Double.NaN:celsius(valid&&v.isValueSet()&&v.isValidSet()&&v.getValid(),v.getValue(),v.getUnit()),v==null?"null":valid+"/"+v.getValid()+" "+v.getValue()+" unit "+v.getUnit());}
    };
    private static final EtrakEnergyMonitorAPI.Listener energyListener=new EtrakEnergyMonitorAPI.Listener.Adapter() {
        @Override public void updateCurrentBatteryChargePercentage(boolean valid,int value){put("soc.pct",percent(valid,value),valid+" "+value);}
    };
    /** Second source of the charge level; shown on the check screen and used only while the first one is absent. */
    private static final CarHybridAPI.Listener hybridListener=new CarHybridAPI.Listener.Adapter() {
        @Override public void updateHybridCharge(boolean valid,int value){put("soc2.pct",percent(valid,value),valid+" "+value);}
    };
    private static final DSICarVehicleStatesListener statesListener=new DSICarVehicleStatesListener() {
        @Override public void updateDynamicVehicleInfoHighFrequent(DynamicVehicleInfoHighFrequent v,int flag) {
            boolean ok=flag==DSIListener.ATTRVALIDFLAG_VALID&&v!=null;said.put("fast","flag "+flag);if(v==null)return;
            put("speed.kmh",ok?speed(v.realVehicleSpeed):Double.NaN,v.realVehicleSpeed==null?"null":v.realVehicleSpeed.speedValue+" state "+v.realVehicleSpeed.speedValueState+" unit "+v.realVehicleSpeed.speedUnit);
            put("rpm",ok?range(v.engineSpeed,0,9000):Double.NaN,String.valueOf(v.engineSpeed));
            // Lateral in g, longitudinal in m/s^2, as assumed by Data Monitor.
            put("accel.lateral.g",ok?range(v.lateralAcceleration,-2,2):Double.NaN,String.valueOf(v.lateralAcceleration));
            put("accel.longitudinal.g",ok?range(v.longitudinalAcceleration/G,-2,2):Double.NaN,String.valueOf(v.longitudinalAcceleration));
            high=v;
            put("throttle.pct",ok?range(v.acceleratorPosition&255,0,100):Double.NaN,String.valueOf(v.acceleratorPosition));put("brake.bar",ok?range(v.brakePressure,-5,300):Double.NaN,String.valueOf(v.brakePressure));
            put("torque.nm",ok?v.currentTorque:Double.NaN,String.valueOf(v.currentTorque));put("raw.powermeter",ok?v.powermeter:Double.NaN,String.valueOf(v.powermeter));put("raw.output",ok?v.currentOutputPower:Double.NaN,String.valueOf(v.currentOutputPower));
        }
        @Override public void updateDynamicVehicleInfoMidFrequent(DynamicVehicleInfoMidFrequent v,int flag) {
            boolean ok=flag==DSIListener.ATTRVALIDFLAG_VALID&&v!=null;said.put("slow","flag "+flag);if(v==null)return;
            mid=v;put("braking",ok?v.driverIsBraking?1:0:Double.NaN,String.valueOf(v.driverIsBraking));
            put("volt.12",ok?range(v.batteryVoltage,1,20):Double.NaN,String.valueOf(v.batteryVoltage));
            put("gearbox.c",ok?range(v.gearboxOilTemperature,-50,179):Double.NaN,String.valueOf(v.gearboxOilTemperature));
            put("belt.passenger",!ok?Double.NaN:v.beltBuckleFrontCoDriver==DSICarVehicleStates.BELTBUCKLESTATE_CLOSED?1:v.beltBuckleFrontCoDriver==DSICarVehicleStates.BELTBUCKLESTATE_NOT_CLOSED?0:Double.NaN,String.valueOf(v.beltBuckleFrontCoDriver));
            put("gear",ok?range(v.currentGear,1,10):Double.NaN,String.valueOf(v.currentGear));
        }
    };
    /** Petrol is channel 1 and electricity channel 2 of the cluster's board computer; the units come from the car. */
    private static final DSICarKombiListener kombiListener=new DSICarKombiListener() {
        @Override public void updateBCOutsideTemperature(CarBCTemperature v,int flag) {
            boolean ok=flag==DSIListener.ATTRVALIDFLAG_VALID&&v!=null&&v.state==CarConstants.BCVALUESTATE_VALID;
            if(ok)put("outside.c",range(v.temperatureUnit==CarConstants.TEMPERATUREUNIT_C?v.temperatureValue:v.temperatureUnit==CarConstants.TEMPERATUREUNIT_F?(v.temperatureValue-32)/1.8:Double.NaN,-50,76),
                v.temperatureValue+" state "+v.state+" unit "+v.temperatureUnit);
        }
        @Override public void updateBCCurrentConsumption1(CarBCConsumption v,int flag){consumption("petrol",v,flag);}
        @Override public void updateBCCurrentConsumption2(CarBCConsumption v,int flag){consumption("electric",v,flag);}
        @Override public void updateBCShortTermAverageConsumption1(CarBCConsumption v,int flag){consumption("average.petrol",v,flag);}
        @Override public void updateBCShortTermAverageConsumption2(CarBCConsumption v,int flag){consumption("average.electric",v,flag);}
        @Override public void updateBCComfortPowerConsumption(BCComfortPowerConsumption v,int flag){consumption("comfort",v==null?null:v.comfortConsumptionST,flag);}
    };
    private static final DSICarHybridListener hybridStateListener=new DSICarHybridListener() {
        @Override public void updateHybridRecoveredEnergy(int value,int flag){put("raw.recovered",flag==DSIListener.ATTRVALIDFLAG_VALID?value:Double.NaN,value+" flag "+flag);}
        @Override public void updateHybridEnergyFlow(int value,int flag){put("raw.energyflow",flag==DSIListener.ATTRVALIDFLAG_VALID?value:Double.NaN,value+" flag "+flag);}
    };
    /** Recognised traffic signs, up to five places; the first one is the most important. */
    private static final DSICarDriverAssistanceListener signListener=new DSICarDriverAssistanceListener() {
        @Override public void updateTSDSign1(TSDSignFct v,int flag){sign(0,v,flag);}
        @Override public void updateTSDSign2(TSDSignFct v,int flag){sign(1,v,flag);}
        @Override public void updateTSDSign3(TSDSignFct v,int flag){sign(2,v,flag);}
        @Override public void updateTSDSign4(TSDSignFct v,int flag){sign(3,v,flag);}
        @Override public void updateTSDSign5(TSDSignFct v,int flag){sign(4,v,flag);}
    };
    private static final TSDSignFct[] signs=new TSDSignFct[5];private static DSICarDriverAssistance assistance;
    static synchronized void sign(int place,TSDSignFct v,int flag) {
        signs[place]=flag==DSIListener.ATTRVALIDFLAG_VALID?v:null;
        said.put("sign."+(place+1),v==null?"null flag "+flag:v.sign+" value "+v.signDynamicValue+" extra "+v.addSign+"/"+v.addSignDynamicValue+" flag "+flag+" "+source(v));
        put("limit.kmh",limit(signs),"see sign.1 to 5");
    }
    private static String source(TSDSignFct v){TSDSignInfo i=v.signInfo;return i==null?"":(i.sourceIsCamera?"camera ":"")+(i.sourceIsDatabase?"map ":"")+(i.sourceIsFusion?"both ":"")+(i.signEffective?"effective ":"")+(i.mph?"mph ":"")+(i.roadWorkSign?"roadworks":"");}
    /** The first speed limit without an extra sign, such as "when wet" or a time. NaN when there is none. */
    static double limit(TSDSignFct[] all) {
        for(TSDSignFct v:all)if(v!=null&&(v.sign==DSICarDriverAssistance.TSDSIGN_SPEEDLIMITEU||v.sign==DSICarDriverAssistance.TSDSIGN_SPEEDLIMITVAREU)&&v.addSign==0&&v.signDynamicValue>=5&&v.signDynamicValue<=150)
            return v.signInfo!=null&&v.signInfo.mph?v.signDynamicValue*KM_PER_MILE:v.signDynamicValue;
        return Double.NaN;
    }
    /** For the trip file: "sign:value:extra" for every place in use, separated by spaces. */
    static synchronized String signs() {
        StringBuilder text=new StringBuilder();
        for(TSDSignFct v:signs)if(v!=null&&v.sign!=0)text.append(text.length()==0?"":" ").append(v.sign).append(':').append(v.signDynamicValue).append(':').append(v.addSign);
        return text.toString();
    }
    static final class Consumption {final double value;final String unit;Consumption(double value,String unit){this.value=value;this.unit=unit;}}
    private static final Consumption NONE=new Consumption(Double.NaN,"");
    private static final Map<String,Consumption> consumptions=new ConcurrentHashMap<String,Consumption>();
    static Consumption consumption(String name){Consumption value=consumptions.get(name);return value==null?NONE:value;}
    private static void consumption(String name,CarBCConsumption v,int flag) {
        said.put("bc."+name,v==null?"null flag "+flag:v.consumptionValue+" unit "+v.consumptionUnit+" "+unit(v.consumptionUnit)+" state "+v.state+" flag "+flag);
        boolean ok=v!=null&&flag==DSIListener.ATTRVALIDFLAG_VALID&&v.state==CarConstants.BCVALUESTATE_VALID&&!Float.isNaN(v.consumptionValue)&&!Float.isInfinite(v.consumptionValue);
        consumptions.put(name,ok?new Consumption(v.consumptionValue,unit(v.consumptionUnit)):NONE);
    }
    private static String unit(int unit) {
        if(unit==CarConstants.CONSUMPTIONUNIT_LP100KM)return "l_per_100km";
        if(unit==CarConstants.CONSUMPTIONUNIT_LPH)return "l_per_h";
        if(unit==CarConstants.CONSUMPTIONUNIT_KMPL)return "km_per_l";
        if(unit==CarConstants.CONSUMPTIONUNIT_KWHP100KM)return "kWh_per_100km";
        if(unit==CarConstants.CONSUMPTIONUNIT_KMPKWH)return "km_per_kWh";
        if(unit==CarConstants.CONSUMPTIONUNIT_KWHPH)return "kW";
        return "dsi:"+unit;
    }
    /** Sees what the factory software itself receives. Data Monitor uses this route and it works on the car. */
    private static final DSIProxyInterceptor observer=new DSIProxyInterceptor() {
        public boolean before(String name,int instance,int method,Object[] arguments){return true;}
        public void after(String name,int instance,int method,Object[] arguments) {
            if(arguments==null||arguments.length==0||instance!=0)return;
            Object last=arguments[arguments.length-1],first=arguments[0];int flag=last instanceof Integer?(Integer)last:0;
            try {
                if(first instanceof DynamicVehicleInfoHighFrequent)statesListener.updateDynamicVehicleInfoHighFrequent((DynamicVehicleInfoHighFrequent)first,flag);
                else if(first instanceof DynamicVehicleInfoMidFrequent)statesListener.updateDynamicVehicleInfoMidFrequent((DynamicVehicleInfoMidFrequent)first,flag);
                else if(first instanceof BCComfortPowerConsumption)kombiListener.updateBCComfortPowerConsumption((BCComfortPowerConsumption)first,flag);
                else if(first instanceof BCShortTermGeneralData)general(0,((BCShortTermGeneralData)first).distance,flag);
                else if(first instanceof BCLongTermGeneralData)general(1,((BCLongTermGeneralData)first).distance,flag);
                else if(first instanceof BCCycleGeneralData)general(2,((BCCycleGeneralData)first).distance,flag);
                else if(first instanceof CarBCConsumption){CarBCConsumption v=(CarBCConsumption)first;average(method,v,flag);said.put("seen.bc#"+method,v.consumptionValue+" "+unit(v.consumptionUnit)+" state "+v.state+" flag "+flag);}
            }catch(RuntimeException error){said.put("observer",error.toString());}
        }
    };
    private static boolean observing;
    // Trip memories of the board computer: short term, long term and cycle, as the factory names them. Two routes, the first that answers wins.
    private static final String[] MEMORY={"short","long","cycle"};
    static BoardMeter.Reading memories() {
        BoardMeter.Reading r=new BoardMeter.Reading();
        for(int i=0;i<MEMORY.length;i++)r.memory(i,either(MEMORY[i],"km"),either(MEMORY[i],"kwh100"),either(MEMORY[i],"l100"));
        return r;
    }
    private static double either(String memory,String what){double direct=get("trip."+memory+"."+what);return Double.isNaN(direct)?get("trip."+memory+".asl."+what):direct;}
    /** Numbers of the callbacks in the factory's listener proxy (LR54d9fe9ed): averages of petrol and electricity for each memory. */
    private static void average(int method,CarBCConsumption v,int flag) {
        int i=method==26||method==27?0:method==28||method==29?1:method==31||method==32?2:-1;if(i<0)return;
        boolean ok=flag==DSIListener.ATTRVALIDFLAG_VALID&&v.state==CarConstants.BCVALUESTATE_VALID,petrol=method==26||method==28||method==31;
        put("trip."+MEMORY[i]+(petrol?".l100":".kwh100"),ok?TripMath.per100(v.consumptionValue,unit(v.consumptionUnit),petrol):Double.NaN,v.consumptionValue+" "+unit(v.consumptionUnit)+" state "+v.state);
    }
    private static void general(int i,CarBCDistance d,int flag) {
        boolean ok=d!=null&&flag==DSIListener.ATTRVALIDFLAG_VALID&&d.distanceValueState==CarConstants.BCVALUESTATE_VALID&&d.distanceValue>=0;
        put("trip."+MEMORY[i]+".km",!ok?Double.NaN:d.distanceUnit==CarConstants.DISTANCEUNIT_KM?d.distanceValue:d.distanceUnit==CarConstants.DISTANCEUNIT_MI?d.distanceValue*KM_PER_MILE:Double.NaN,
            d==null?"null":d.distanceValue+" unit "+d.distanceUnit+" state "+d.distanceValueState);
    }
    private static void memory(String key,boolean valid,UnitBasedDouble v) {
        String limit=v!=null&&v.isRestrictionSet()?v.getRestriction():null;
        boolean ok=valid&&v!=null&&v.isValueSet()&&v.isUnitSet()&&!"init".equalsIgnoreCase(limit)&&!"error".equalsIgnoreCase(limit);double value=Double.NaN;
        if(ok) {
            if(key.endsWith(".km"))value=v.getUnit()==Unit.KILOMETERS?v.getValue():v.getUnit()==Unit.MILES?v.getValue()*KM_PER_MILE:Double.NaN;
            else value=TripMath.per100(v.getValue(),TripModule.unit(v.getUnit()),key.endsWith("l100"));
        }
        put(key,value,v==null?valid+" null":valid+" "+v.getValue()+" unit "+v.getUnit()+(limit==null?"":" "+limit));
    }
    static double range(double value,double low,double high){return value>=low&&value<=high?value:Double.NaN;}
    private static double speed(CarBCSpeed v) {
        if(v==null||v.speedValueState!=CarConstants.BCVALUESTATE_VALID||!(v.speedValue>=0))return Double.NaN;
        return v.speedUnit==CarConstants.SPEEDUNIT_KMPH?v.speedValue:v.speedUnit==CarConstants.SPEEDUNIT_MPH?v.speedValue*KM_PER_MILE:Double.NaN;
    }
    static void connect(ASLClientAPIRegistry registry) {
        if(!observing)try {
            DSIProxy proxy=DSIProxyFactory.getDSIProxyAPI().getDSIProxy();
            proxy.addListenerInterceptor(DSICarVehicleStatesListener.class,observer);proxy.addListenerInterceptor(DSICarKombiListener.class,observer);observing=true;
        }catch(Exception|LinkageError error){said.put("observer",error.toString());}
        if(kombi==null)try {
            DSIProxy proxy=DSIProxyFactory.getDSIProxyAPI().getDSIProxy();DSICarKombi service=(DSICarKombi)proxy.getService(null,DSICarKombi.class,0);
            if(service!=null) {
                proxy.addResponseListener(null,DSICarKombiListener.class,0,kombiListener);kombi=service;
                service.setNotification(new int[]{DSICarKombi.ATTR_BCCURRENTCONSUMPTION1,DSICarKombi.ATTR_BCCURRENTCONSUMPTION2,DSICarKombi.ATTR_BCSHORTTERMAVERAGECONSUMPTION1,
                    DSICarKombi.ATTR_BCSHORTTERMAVERAGECONSUMPTION2,DSICarKombi.ATTR_BCSHORTTERMGENERAL,DSICarKombi.ATTR_BCLONGTERMAVERAGECONSUMPTION1,
                    DSICarKombi.ATTR_BCLONGTERMAVERAGECONSUMPTION2,DSICarKombi.ATTR_BCLONGTERMGENERAL,DSICarKombi.ATTR_BCCYCLEAVERAGECONSUMPTION1,DSICarKombi.ATTR_BCCYCLEAVERAGECONSUMPTION2,
                    DSICarKombi.ATTR_BCCYCLEGENERAL,DSICarKombi.ATTR_BCCOMFORTPOWERCONSUMPTION,DSICarKombi.ATTR_BCOUTSIDETEMPERATURE},kombiListener);
            }else said.put("kombi","service absent");
        }catch(Exception|LinkageError error){said.put("kombi",error.toString());}
        if(hybridState==null)try {
            DSIProxy proxy=DSIProxyFactory.getDSIProxyAPI().getDSIProxy();DSICarHybrid service=(DSICarHybrid)proxy.getService(null,DSICarHybrid.class,0);
            if(service!=null) {
                proxy.addResponseListener(null,DSICarHybridListener.class,0,hybridStateListener);hybridState=service;
                service.setNotification(new int[]{DSICarHybrid.ATTR_HYBRIDRECOVEREDENERGY,DSICarHybrid.ATTR_HYBRIDENERGYFLOW},hybridStateListener);
            }else said.put("hybridState","service absent");
        }catch(Exception|LinkageError error){said.put("hybridState",error.toString());}
        if(assistance==null)try {
            DSIProxy proxy=DSIProxyFactory.getDSIProxyAPI().getDSIProxy();DSICarDriverAssistance service=(DSICarDriverAssistance)proxy.getService(null,DSICarDriverAssistance.class,0);
            if(service!=null) {
                proxy.addResponseListener(null,DSICarDriverAssistanceListener.class,0,signListener);assistance=service;
                service.setNotification(new int[]{DSICarDriverAssistance.ATTR_TSDSIGN1,DSICarDriverAssistance.ATTR_TSDSIGN2,DSICarDriverAssistance.ATTR_TSDSIGN3,DSICarDriverAssistance.ATTR_TSDSIGN4,DSICarDriverAssistance.ATTR_TSDSIGN5},signListener);
            }else said.put("signs","service absent");
        }catch(Exception|LinkageError error){said.put("signs",error.toString());}
        if(states==null)try {
            DSIProxy proxy=DSIProxyFactory.getDSIProxyAPI().getDSIProxy();
            DSICarVehicleStates service=(DSICarVehicleStates)proxy.getService(null,DSICarVehicleStates.class,0);
            if(service!=null) {
                proxy.addResponseListener(null,DSICarVehicleStatesListener.class,0,statesListener);
                states=service;service.setNotification(STATES,statesListener);
            }else said.put("states","service absent");
        }catch(Exception|LinkageError error){said.put("states",error.toString());}
        if(board==null)try {
            CarBoardComputerAPI api=(CarBoardComputerAPI)registry.getAPI(CarBoardComputerAPI.class,0);
            if(api!=null){api.attributes().subscribe(boardListener,CarBoardComputerAPI.Attributes.CurrentSpeedInteger);api.attributes().subscribe(boardListener,CarBoardComputerAPI.Attributes.RangeTotal);board=api;
                for(int attribute:new int[]{CarBoardComputerAPI.Attributes.ShortTermDrivenDistance,CarBoardComputerAPI.Attributes.ShortTermAverageConsumptionPrimaryEngine,CarBoardComputerAPI.Attributes.ShortTermAverageConsumptionSecondaryEngine,CarBoardComputerAPI.Attributes.LongTermDrivenDistance,CarBoardComputerAPI.Attributes.LongTermAverageConsumptionPrimaryEngine,CarBoardComputerAPI.Attributes.LongTermAverageConsumptionSecondaryEngine,CarBoardComputerAPI.Attributes.CycleDrivenDistance,CarBoardComputerAPI.Attributes.CycleAverageConsumptionPrimaryEngine,CarBoardComputerAPI.Attributes.CycleAverageConsumptionSecondaryEngine})
                    api.attributes().subscribe(boardListener,attribute);}
        }catch(Exception|LinkageError error){said.put("board",error.toString());}
        if(offroad==null)try {
            CarOffroadAPI api=(CarOffroadAPI)registry.getAPI(CarOffroadAPI.class,0);
            if(api!=null){api.attributes().subscribe(offroadListener,CarOffroadAPI.Attributes.OilTemperature);api.attributes().subscribe(offroadListener,CarOffroadAPI.Attributes.CoolantTemperature);offroad=api;}
        }catch(Exception|LinkageError error){said.put("offroad",error.toString());}
        if(energy==null)try {
            EtrakEnergyMonitorAPI api=(EtrakEnergyMonitorAPI)registry.getAPI(EtrakEnergyMonitorAPI.class,0);
            if(api!=null){api.attributes().subscribe(energyListener,EtrakEnergyMonitorAPI.Attributes.CurrentBatteryChargePercentage);energy=api;}
        }catch(Exception|LinkageError error){said.put("energy",error.toString());}
        if(hybrid==null)try {
            CarHybridAPI api=(CarHybridAPI)registry.getAPI(CarHybridAPI.class,0);
            if(api!=null){api.attributes().subscribe(hybridListener,CarHybridAPI.Attributes.HybridCharge);hybrid=api;}
        }catch(Exception|LinkageError error){said.put("hybrid",error.toString());}
    }
    static double percent(boolean valid,int value){return valid&&value>=0&&value<=100?value:Double.NaN;}
    /** Units 0 and 1 are the factory temperature enumeration, as in Data Monitor. */
    static double celsius(boolean valid,int value,int unit){return !valid?Double.NaN:range(unit==0?value:unit==1?(value-32)/1.8:Double.NaN,-60,179);}
    private static double distance(boolean valid,UnitBasedInteger v,int metric,int imperial) {
        if(!valid||v==null||!v.isValueSet()||!v.isUnitSet()||v.getValue()<0)return Double.NaN;
        String limit=v.isRestrictionSet()?v.getRestriction():null;if("init".equalsIgnoreCase(limit)||"error".equalsIgnoreCase(limit))return Double.NaN;
        return v.getUnit()==metric?v.getValue():v.getUnit()==imperial?v.getValue()*KM_PER_MILE:Double.NaN;
    }
    private static String raw(boolean valid,UnitBasedInteger v){return v==null?valid+" null":valid+" "+v.getValue()+" unit "+v.getUnit()+(v.isRestrictionSet()?" "+v.getRestriction():"");}
}
