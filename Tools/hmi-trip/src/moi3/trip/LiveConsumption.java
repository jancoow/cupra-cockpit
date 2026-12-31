package moi3.trip;

import com.lge.mib3oi.dsi.base.ServiceManager;
import de.vw.mib.rsi.RsiSubscription;
import de.vw.mib.rsi.framework.lowlevel.*;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import org.osgi.framework.ServiceReference;

/**
 * Read-only: the momentary consumption, the engine temperatures and the outside temperature from the services of the unit. In HMI+ the consumption stood
 * still after its first value: it subscribes once and never reads again. The values that did keep coming there have either an interval
 * (acceleration) or a repeated read (oil and coolant). Here both are used: a subscription with an interval, and a read when it is silent.
 * Every request has its own call number, because the factory client drops a read whose number is still in its queue.
 */
public final class LiveConsumption {
    /** The car cuts off at this consumption per 100 km, which happens at every start from standstill. */
    static final double LIMIT=99.8;
    static final long FRESH_MS=2500,FROZEN_MS=4000,SILENT_MS=15000,READ_MS=800;

    /** One value as the car sends it. A value that stands still is not trusted: that is how a dead source looks. */
    static final class Value {
        private double value=Double.NaN;private String unit="";private long at=Long.MIN_VALUE/2,changed=Long.MIN_VALUE/2;private boolean first=true;
        synchronized void observe(double next,String nextUnit,long now) {
            if(next!=value||!nextUnit.equals(unit)){if(!first)changed=now;first=Double.isNaN(next);}
            value=next;unit=nextUnit;at=now;
        }
        synchronized double raw(long now){return now-at<=FRESH_MS?value:Double.NaN;}
        synchronized String unit(){return unit;}
        synchronized long at(){return at;}
        /** Electric power in kW, negative while recovering; NaN when unknown or not to be trusted. */
        synchronized double kw(double speedKmh,long now) {
            if(now-at>FRESH_MS||now-changed>FROZEN_MS||!"kW".equals(unit)&&Math.abs(value)>=LIMIT)return Double.NaN;
            return TripMath.powerKw(value,unit,speedKmh);
        }
    }
    static final Value electric=new Value(),petrol=new Value();
    private static final Value oil=new Value(),coolant=new Value(),outside=new Value();
    private static final AtomicInteger calls=new AtomicInteger(910000000);
    private static final Request[] requests={
        new Request("drivingstatistic","currentAverageSecondaryEngineConsumptionIndication",250,electric,null),
        new Request("drivingstatistic","currentAveragePrimaryEngineConsumptionIndication",500,petrol,null),
        new Request("propulsion","primaryEngineOilTemperatureIndication",2000,oil,"oil.c"),
        new Request("propulsion","primaryEngineCoolantTemperatureIndication",2000,coolant,"coolant.c"),
        // Where the status bar of the car gets it: the value in the unit of the driver, or else the one in Celsius. The board computer of the cluster never sent it in the tested car.
        new Request("Temperature","temperatures","outsideTemperatureFilteredUserUnit",10000,outside,"outside.c")};
    private LiveConsumption(){}
    private static long now(){return System.nanoTime()/1000000;}

    /** Electric power as the car itself reports it, or NaN. Any thread. */
    public static double kw(double speedKmh){return electric.kw(speedKmh,now());}
    /** Cells for the trip file: value and unit of both, exactly as received. */
    static String cells(){long now=now();return cell(electric,now)+"\t"+cell(petrol,now);}
    private static String cell(Value v,long now){double raw=v.raw(now);return Double.isNaN(raw)?"\t":TripLog.number(raw)+"\t"+v.unit().replaceAll("[\\t\\r\\n]"," ");}

    /** HMI thread, at every tick. Asks again when a source stays silent. */
    static void tick() {
        long now=now();
        for(Request request:requests){if(request.due(now))request.open(now);request.read(now);}
    }
    /** The value of one answer, NaN when it is no reading. */
    static double number(Map<String,Object> row,Object undefined) {
        // The temperature service spells it with one r.
        Object raw=row.get("currentValue"),state=row.get("specialState");if(raw==null)raw=row.get("curentValue");
        Object reason=row.get("restrictionReason");if("init".equals(reason)||"error".equals(reason)||Boolean.TRUE.equals(row.get("isValueInvalid")))return Double.NaN;
        if(!(raw instanceof Number)||state!=null&&state!=undefined&&!state.toString().isEmpty()&&!"normal".equals(state.toString()))return Double.NaN;
        double value=((Number)raw).doubleValue();return Double.isInfinite(value)?Double.NaN:value;
    }
    /** An outside temperature that can be shown. */
    static boolean outside(Map<String,Object> row) {
        Object type=row.get("type");
        return ("outsideTemperatureFilteredUserUnit".equals(type)||"outsideTemperatureFilteredCelsius".equals(type))&&!Double.isNaN(celsius(number(row,RsiHelper.UNDEFINED),unit(row)));
    }
    static String unit(Map<String,Object> row){for(Map.Entry<String,Object> e:row.entrySet())if(e.getKey().startsWith("unit")&&e.getValue() instanceof String)return (String)e.getValue();return "";}
    /** 192 is what this car sends while it has no reading. */
    static double celsius(double value,String unit){double c="C".equals(unit)?value:"F".equals(unit)?(value-32)/1.8:Double.NaN;return c>-60&&c<180?c:Double.NaN;}

    private static final class Request {
        final String service,resource,name,key;final boolean typed;final int interval;final Value target;
        private RsiAccess api;private long lastRead=Long.MIN_VALUE/2;private RsiSubscription<RsiResource> subscription;private long asked=Long.MIN_VALUE/2;private int tries;private volatile int generation;
        Request(String service,String name,int interval,Value target,String key){this(service,"valueIndications",name,false,interval,target,key);}
        /** For a service whose rows are told apart by their type instead of their name. */
        Request(String service,String resource,String type,int interval,Value target,String key){this(service,resource,type,true,interval,target,key);}
        private Request(String service,String resource,String name,boolean typed,int interval,Value target,String key){this.service=service;this.resource=resource;this.name=name;this.typed=typed;this.interval=interval;this.target=target;this.key=key;}
        private RsiParamsCreator params(){RsiParamsCreator p=new RsiParamsCreator().setCallId(calls.incrementAndGet());return typed?p:p.setPropertySearch("name="+name).setLimit(1);}
        /** Every 15 seconds at first; later once per minute, for a car that does not have this value. */
        boolean due(long now){return now-Math.max(asked,target.at())>=(tries<8?SILENT_MS:60000);}
        void open(long now) {
            asked=now;tries++;final int mine=++generation;
            if(subscription!=null)try{subscription.unsubscribe();}catch(RuntimeException ignored){}
            subscription=null;
            try {
                if(ServiceManager.bundleContext==null)return;
                ServiceReference reference=ServiceManager.bundleContext.getServiceReference(RsiAccess.class.getName());
                api=reference==null?null:(RsiAccess)ServiceManager.bundleContext.getService(reference);if(api==null)return;
                subscription=api.subscribeToResource(service,resource,(typed?params():params().setInterval(interval)).create());
                subscription.thenAccept(rows->{if(mine==generation)accept(rows);});
                subscription.onError(error->DirectCar.put("live."+name,Double.NaN,"error "+error.getClass().getSimpleName()));
            }catch(Exception|LinkageError error){if(tries<=2)System.err.println("[TRIP LOG] "+name+": "+error);}
        }
        /** About once per second for the consumption, while the subscription delivers nothing. */
        void read(long now) {
            RsiAccess from=api;long pause=Math.max(READ_MS,interval);
            if(from==null||now-target.at()<pause||now-lastRead<(tries<8?pause:60000))return;
            lastRead=now;final int mine=generation;
            try{from.readResource(service,resource,params().create()).thenAccept(rows->{if(mine==generation)accept(rows);});}
            catch(Exception|LinkageError error){if(tries<=2)System.err.println("[TRIP LOG] read "+name+": "+error);}
        }
        private void accept(RsiResource rows) {
            if(rows==null)return;
            if(typed){for(Map<String,Object> row:rows)element(row,true);return;}
            for(Map<String,Object> row:rows)if(name.equals(row.get("name")))take(row);
        }
        /** A list may hold only the ids; then every value is read on its own, as the status bar does. */
        private void element(Map<String,Object> row,boolean follow) {
            Object id=row.get("id");said(row);
            if(outside(row)){take(row);return;}
            if(!follow||row.get("type") instanceof String||!(id instanceof String)||api==null)return;
            final int mine=generation;
            try{api.readElement(service,resource,(String)id,params().create()).thenAccept(one->{if(mine==generation&&one!=null)element(one,false);})
                .onError(error->DirectCar.put("live."+name,Double.NaN,"element error "+error));}
            catch(Exception|LinkageError error){DirectCar.put("live."+name,Double.NaN,"element error "+error);}
        }
        /** For the check file: what the service really sends. */
        private void said(Map<String,Object> row){String text=String.valueOf(new java.util.TreeMap<String,Object>(row));DirectCar.put("live."+service+"."+row.get("type"),Double.NaN,text.length()>300?text.substring(0,300):text);}
        private void take(Map<String,Object> row) {
            double value=number(row,RsiHelper.UNDEFINED);String unit=unit(row);
            target.observe(value,unit,now());tries=0;
            if(key!=null)DirectCar.put(key,celsius(value,unit),value+" "+unit);
        }
    }
}
