package moi3.trip;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/** Read-only totals of the running trip for tiles and screens. A reading the car does not supply is absent, never zero. */
public final class TripFeed {
    private static volatile Map<String,Double> current=Collections.emptyMap();
    private static volatile String can="";private static volatile long canAt=Long.MIN_VALUE/2;
    private TripFeed(){}
    /** From the dashboard: values read from the car's own CAN decoder, as id=value pairs. They end up in the trip file as they are. */
    public static void can(String pairs){can=pairs==null?"":pairs.replaceAll("[\\t\\r\\n]"," ");canAt=System.nanoTime()/1000000;}
    static String can(){return System.nanoTime()/1000000-canAt<5000?can:"";}
    private static volatile double climate=Double.NaN;private static volatile long climateAt=Long.MIN_VALUE/2;
    /** From the dashboard: power of heating, cooling and battery conditioning in watts, NaN when unknown. */
    public static void climate(double watts){climate=watts;climateAt=System.nanoTime()/1000000;}
    static double climate(){return System.nanoTime()/1000000-climateAt<5000?climate:Double.NaN;}
    private static volatile String[] towns={"",""};
    static void towns(String from,String to){towns=new String[]{from,to};}
    /** Where the running trip began and the last known town, each empty when unknown. */
    public static String[] towns(){return towns.clone();}
    /** Empty while no trip is being recorded. Units are part of each key. */
    public static Map<String,Double> snapshot(){return current;}

    static void publish(TripMath math,TripMath.Sample sample,BoardMeter board) {
        if(math==null){current=Collections.emptyMap();return;}
        Map<String,Double> out=new LinkedHashMap<String,Double>();
        put(out,"speed.kmh",sample.speedKmh);put(out,"power.kw",sample.powerKw);put(out,"electric.kw",board.averageKw());put(out,"fuel.lph",sample.fuelLph);
        out.put("elapsed.ms",(double)math.elapsedMs);
        if(math.speedMs>0)out.put("distance.km",math.distanceKm);
        if(math.live(math.powerMs)||math.powerMs>0&&Double.isNaN(board.kwh())){out.put("used.kwh",math.usedKwh);out.put("recovered.kwh",math.recoveredKwh);out.put("net.kwh",math.netKwh());}
        // The board computer counts net: use minus recovery.
        else{put(out,"used.kwh",board.kwh());put(out,"net.kwh",board.kwh());}
        if(math.live(math.fuelMs)||math.fuelMs>0&&Double.isNaN(board.litres()))out.put("fuel.l",math.fuelLitres);else put(out,"fuel.l",Math.max(0,board.litres()));
        if(math.driveMs>0){out.put("electric.km",math.electricKm);out.put("petrol.km",math.petrolKm);}
        put(out,"peak.kw",math.peakKw);put(out,"peakRecovery.kw",math.peakRecoveryKw);
        put(out,"coverage.power",math.coverage(math.powerMs));put(out,"coverage.fuel",math.coverage(math.fuelMs));
        current=Collections.unmodifiableMap(out);
    }
    private static void put(Map<String,Double> out,String key,double value){if(!Double.isNaN(value)&&!Double.isInfinite(value))out.put(key,value);}
}
