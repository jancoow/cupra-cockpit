package moi3.dashboard;

import java.util.Collections;
import java.util.HashMap;
import java.util.Map;

public final class LiveReadingsTest {
    private static int checks;
    private static final Map<String,Double> NO_TRIP=Collections.<String,Double>emptyMap();
    private static void near(String what,double expected,double actual){checks++;if(!(Math.abs(expected-actual)<1e-6))throw new AssertionError(what+": expected "+expected+", got "+actual);}
    private static void absent(String what,double actual){checks++;if(!Double.isNaN(actual))throw new AssertionError(what+": expected unavailable, got "+actual);}
    private static Map<String,String> feed(String id,String raw,String unit) {
        Map<String,String> feed=new HashMap<String,String>();
        feed.put(id+".raw",raw);feed.put(id+".unit",unit);feed.put(id+".valid","true");feed.put(id+".supported","true");feed.put(id+".state","VALID");return feed;
    }
    private static double read(Map<String,String> feed,String key){return new Readings(LiveReadings.convert(feed,NO_TRIP),"").get(key);}
    private static double read(String id,String raw,String unit,String key){return read(feed(id,raw,unit),key);}
    private static double changed(String id,String raw,String unit,String key,String field,String value){Map<String,String> feed=feed(id,raw,unit);feed.put(id+field,value);return read(feed,key);}

    public static void main(String[] args) {
        near("km/h",100,read("dsi.vehicleSpeed","100","km/h","speed.kmh"));
        near("mph",160.9344,read("dsi.vehicleSpeed","100","mph","speed.kmh"));
        absent("speed unit",read("dsi.vehicleSpeed","100","enum:9","speed.kmh"));
        near("standstill is zero",0,read("dsi.vehicleSpeed","0","km/h","speed.kmh"));
        near("C",90,read("oil","90","C","oil.c"));
        if(!Double.isNaN(read("oil","192","C","oil.c")))throw new AssertionError("192 means no reading");
        near("F",100,read("coolant","212","F","coolant.c"));
        near("factory F",0,read("oil","32","enum:1","oil.c"));
        near("zero degrees",0,read("outside.temperature","0","C","outside.c"));
        absent("gearbox without unit",read("gearbox","80","?","gearbox.c"));
        near("g",0.5,read("accel.lateral","0.5","g","accel.lateral.g"));
        near("m/s2",-1,read("accel.longitudinal","-9.80665","m/s^2","accel.longitudinal.g"));
        absent("acceleration unit",read("accel.longitudinal","1","?","accel.longitudinal.g"));
        absent("the frozen feed value is no power",read("elec","-12","kW","power.kw"));
        absent("consumption is not power",read("elec","15","kWh_per_100km","power.kw"));
        near("empty battery",0,read("soc","0","percent","soc.pct"));
        absent("soc range",read("soc","127","percent","soc.pct"));
        near("litres",31.5,read("fuel.remaining","31.5","L","fuel.l"));
        absent("gallons",read("fuel.remaining","8","gal","fuel.l"));
        near("kWh",9.4,read("battery.remainingEnergy","9.4","kWh","battery.kwh"));
        near("12 V",14.1,read("boardnet.voltage","14.1","V","volt.12"));
        near("12 V fallback",13.9,read("voltage","13.9","V","volt.12"));
        near("rpm zero",0,read("rpm","0","?","rpm"));
        near("gear",3,read("gear.current","3","-","gear"));
        absent("no gear",read("gear.current","0","-","gear"));
        Map<String,String> reverse=feed("gear.current","1","-");reverse.putAll(feed("gear.reverse","active","-"));
        absent("reverse is not first gear",read(reverse,"gear"));

        absent("invalid",changed("soc","50","percent","soc.pct",".valid","false"));
        absent("unsupported",changed("soc","50","percent","soc.pct",".supported","false"));
        absent("missing flag",changed("soc","50","percent","soc.pct",".valid",null));
        absent("stale",changed("soc","50","percent","soc.pct",".state","STALE"));
        near("slow last known",50,changed("soc","50","percent","soc.pct",".state","LAST KNOWN"));
        absent("fast last known",changed("rpm","3000","?","rpm",".state","LAST KNOWN"));
        absent("placeholder",read("soc","--","percent","soc.pct"));
        absent("null raw",read("soc",null,"percent","soc.pct"));
        absent("NaN raw",read("soc","NaN","percent","soc.pct"));
        near("empty feed",0,LiveReadings.convert(Collections.<String,String>emptyMap(),NO_TRIP).size());

        Map<String,Double> trip=new HashMap<String,Double>();
        trip.put("speed.kmh",80.0);trip.put("power.kw",0.0);trip.put("fuel.lph",0.0);trip.put("distance.km",12.5);trip.put("peak.kw",Double.NaN);
        Map<String,Double> out=LiveReadings.convert(feed("elec","5","kW"),trip);
        near("trip prefix",12.5,out.get("trip.distance.km"));near("trip speed",80,out.get("speed.kmh"));
        near("trip power zero kept",0,out.get("power.kw"));near("trip fuel zero kept",0,out.get("fuel.lph"));
        near("NaN total dropped",0,out.containsKey("trip.peak.kw")?1:0);

        near("range km",42,LiveReadings.rangeKm(42*10,0));near("range miles",16.09344,LiveReadings.rangeKm(10*10,1));near("range zero",0,LiveReadings.rangeKm(0*10,0));
        absent("range invalid",LiveReadings.rangeKm(-1,0));absent("range unit",LiveReadings.rangeKm(42*10,-1));
        near("charge kW",3.6,LiveReadings.chargeKw(3.6,22));absent("charge unit",LiveReadings.chargeKw(3.6,51));
        near("minutes",95,LiveReadings.minutes(95,52));absent("minutes unit",LiveReadings.minutes(95,22));
        near("flow off",0,LiveReadings.flowState(true,0));absent("flow unsupported",LiveReadings.flowState(true,-1));absent("flow unset",LiveReadings.flowState(false,1));
        near("rear motor",1,LiveReadings.motorState(Double.NaN,0,1));near("motor off",0,LiveReadings.motorState(Double.NaN,0,Double.NaN));
        absent("motor unknown",LiveReadings.motorState(Double.NaN,Double.NaN,Double.NaN));
        near("not wanted",1,LiveReadings.snapshot()==Readings.EMPTY?1:0);
        System.out.println("LiveReadingsTest: "+checks+" checks passed");
    }
}
