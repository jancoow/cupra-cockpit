package moi3.trip;

import java.util.*;

public final class LiveConsumptionTest {
    public static void main(String[] args) {
        LiveConsumption.Value v=new LiveConsumption.Value();yes("nothing",none(v.kw(50,0)));
        v.observe(5.9,"kW",1000);yes("a single value may be old",none(v.kw(10,1100)));
        v.observe(6.4,"kW",1250);near(6.4,v.kw(10,1300));v.observe(-20,"kWh_per_100km",1500);near(-16,v.kw(80,1600));
        for(int t=1750;t<=9000;t+=250)v.observe(-20,"kWh_per_100km",t);yes("stands still",none(v.kw(80,9000)));near(-20,v.raw(9000));
        v.observe(65.6,"kWh_per_100km",9250);near(24.4,v.kw(37.22,9300));yes("silent",none(v.kw(37,12000))&&none(v.raw(12000)));
        v.observe(99.9,"kWh_per_100km",13000);yes("cut off by the car",none(v.kw(10,13000)));near(99.9,v.raw(13000));
        v.observe(Double.NaN,"",13250);yes("no reading",none(v.kw(10,13250)));
        Map<String,Object> row=new HashMap<String,Object>();Object undefined=new Object();row.put("currentValue",12.5f);row.put("unitConsumption","kW");row.put("specialState",undefined);
        near(12.5,LiveConsumption.number(row,undefined));yes("unit",LiveConsumption.unit(row).equals("kW"));
        row.put("specialState","init");yes("special state",none(LiveConsumption.number(row,undefined)));
        near(90,LiveConsumption.celsius(90,"C"));near(100,LiveConsumption.celsius(212,"F"));yes("no reading of this car",none(LiveConsumption.celsius(192,"C"))&&none(LiveConsumption.celsius(5,"?")));
        Map<String,Object> air=new HashMap<String,Object>();air.put("type","outsideTemperatureFilteredCelsius");air.put("curentValue",-3.5);air.put("unit","C");
        near(-3.5,LiveConsumption.celsius(LiveConsumption.number(air,undefined),LiveConsumption.unit(air)));air.put("restrictionReason","init");yes("outside not known yet",none(LiveConsumption.number(air,undefined)));
        air.remove("restrictionReason");air.put("isValueInvalid",true);yes("outside invalid",none(LiveConsumption.number(air,undefined)));
        Map<String,Object> user=new HashMap<String,Object>();user.put("type","outsideTemperatureFilteredUserUnit");user.put("unit","F");user.put("curentValue",50);
        yes("in the unit of the driver",LiveConsumption.outside(user));near(10,LiveConsumption.celsius(LiveConsumption.number(user,undefined),LiveConsumption.unit(user)));
        user.put("type","insideTemperature");yes("another temperature",!LiveConsumption.outside(user));yes("only an id",!LiveConsumption.outside(Collections.<String,Object>singletonMap("id","x")));
        System.out.println("LiveConsumptionTest passed");
    }
    private static boolean none(double value){return Double.isNaN(value);}
    private static void near(double expected,double value){if(!(Math.abs(expected-value)<.05))throw new AssertionError(expected+" but "+value);}
    private static void yes(String what,boolean ok){if(!ok)throw new AssertionError(what);}
}
