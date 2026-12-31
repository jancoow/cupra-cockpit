package moi3.dashboard;

import java.util.Collections;
import java.util.HashMap;
import java.util.Map;

/**
 * Immutable readings for one frame. An unavailable reading is NaN or empty and is drawn as "--", never as zero.
 * Keys: speed.kmh gear power.kw (positive use, negative recovery) soc.pct battery.kwh fuel.pct fuel.l fuel.lph volt.12 rpm
 * oil.c coolant.c gearbox.c outside.c accel.lateral.g accel.longitudinal.g flow.engine flow.motor flow.ac (1 or 0)
 * charge.kw charge.minutes charge.state range.electric.km range.total.km, and every moi3.trip.TripFeed key with the prefix "trip.".
 */
final class Readings {
    static final Readings EMPTY=new Readings(Collections.<String,Double>emptyMap(),"");
    private final Map<String,Double> values;final String clock;
    Readings(Map<String,Double> values,String clock){this.values=new HashMap<String,Double>(values);this.clock=clock;}
    double get(String key){Double value=values.get(key);return value==null||value.isInfinite()?Double.NaN:value;}
    Map<String,Double> all(){return new HashMap<String,Double>(values);}
    boolean has(String key){return !Double.isNaN(get(key));}
    String text(String key,int decimals){double value=get(key);return Double.isNaN(value)?"--":String.format(java.util.Locale.ROOT,"%."+decimals+"f",value);}
}
