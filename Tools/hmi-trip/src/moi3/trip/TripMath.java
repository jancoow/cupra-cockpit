package moi3.trip;

/**
 * Integrates live readings into measured trip totals. Pure and single-threaded, so it is tested offline.
 * A missing reading is never treated as zero: time without data is counted separately and reported as coverage.
 */
final class TripMath {
    /** Longest step that is still integrated. A longer gap (stall, sleep) counts as missing data. */
    static final long MAX_STEP_MS=5000;

    static final class Sample {
        final long at;final double speedKmh,powerKw,fuelLph,rpm,alongG;
        /** NaN marks an unavailable reading. */
        Sample(long at,double speedKmh,double powerKw,double fuelLph){this(at,speedKmh,powerKw,fuelLph,Double.NaN);}
        /** rpm of the petrol engine tells electric from petrol driving when the car sends no petrol flow. */
        Sample(long at,double speedKmh,double powerKw,double fuelLph,double rpm){this(at,speedKmh,powerKw,fuelLph,rpm,Double.NaN);}
        Sample(long at,double speedKmh,double powerKw,double fuelLph,double rpm,double alongG){this.alongG=alongG;this.at=at;this.speedKmh=speedKmh;this.powerKw=powerKw;this.fuelLph=fuelLph;this.rpm=rpm;}
    }

    double distanceKm,usedKwh,recoveredKwh,fuelLitres,electricKm,petrolKm;
    double peakKw=Double.NaN,peakRecoveryKw=Double.NaN;
    long elapsedMs,speedMs,powerMs,fuelMs,driveMs;
    private Sample last;

    void add(Sample next) {
        Sample from=last;
        if(from!=null&&next.at<=from.at)return;
        last=next;
        if(!Double.isNaN(next.powerKw)) {
            if(next.powerKw>0&&!(peakKw>=next.powerKw))peakKw=next.powerKw;
            if(next.powerKw<0&&!(peakRecoveryKw>=-next.powerKw))peakRecoveryKw=-next.powerKw;
        }
        if(from==null)return;
        long step=next.at-from.at;elapsedMs+=step;
        if(step>MAX_STEP_MS)return;
        double hours=step/3600000.0,km=mean(from.speedKmh,next.speedKmh)*hours,litres=mean(from.fuelLph,next.fuelLph)*hours;
        if(!Double.isNaN(km)){distanceKm+=km;speedMs+=step;}
        if(!Double.isNaN(litres)){fuelLitres+=litres;fuelMs+=step;}
        double engine=Double.isNaN(litres)?mean(from.rpm,next.rpm):litres;
        if(!Double.isNaN(engine)&&!Double.isNaN(km)){driveMs+=step;if(engine>0)petrolKm+=km;else electricKm+=km;}
        if(!Double.isNaN(from.powerKw)&&!Double.isNaN(next.powerKw)){energy(from.powerKw,next.powerKw,hours);powerMs+=step;}
    }
    /** Splits a step that crosses zero, so use and recovery do not cancel each other out. */
    private void energy(double a,double b,double hours) {
        if(a>=0&&b>=0)usedKwh+=(a+b)/2*hours;
        else if(a<=0&&b<=0)recoveredKwh-=(a+b)/2*hours;
        else {
            double crossing=a/(a-b),first=a/2*crossing*hours,second=b/2*(1-crossing)*hours;
            if(a>0){usedKwh+=first;recoveredKwh-=second;}else{recoveredKwh-=first;usedKwh+=second;}
        }
    }
    /** Everything counted so far, to go on after the unit was switched off for a short stop. The stop itself is no missing data. */
    double[] totals(){return new double[]{elapsedMs,speedMs,powerMs,fuelMs,driveMs,distanceKm,usedKwh,recoveredKwh,fuelLitres,electricKm,petrolKm,peakKw,peakRecoveryKw};}
    static TripMath of(double[] v) {
        TripMath m=new TripMath();m.elapsedMs=(long)v[0];m.speedMs=(long)v[1];m.powerMs=(long)v[2];m.fuelMs=(long)v[3];m.driveMs=(long)v[4];
        m.distanceKm=v[5];m.usedKwh=v[6];m.recoveredKwh=v[7];m.fuelLitres=v[8];m.electricKm=v[9];m.petrolKm=v[10];m.peakKw=v[11];m.peakRecoveryKw=v[12];return m;
    }
    double netKwh(){return usedKwh-recoveredKwh;}
    /** Share of the trip with usable data, 0..1; NaN before the first step. */
    double coverage(long measuredMs){return elapsedMs==0?Double.NaN:(double)measuredMs/elapsedMs;}
    /** Live readings count for the totals only when they cover nearly the whole trip; otherwise the board computer knows better. */
    boolean live(long measuredMs){return measuredMs>0&&coverage(measuredMs)>=.9;}
    private static double mean(double a,double b){return (a+b)/2;}

    /** Electric power in kW from the unit the car reports; NaN when that unit cannot be converted. */
    static double powerKw(double value,String unit,double speedKmh) {
        if(Double.isNaN(value)||Double.isInfinite(value)||unit==null)return Double.NaN;
        switch(unit) {
            case "kW":return value;
            case "kWh_per_100km":return value*speedKmh/100;
            // A distance-per-energy reading of 0 means unlimited use, so it has no finite power.
            case "km_per_kWh":return value==0?Double.NaN:speedKmh/value;
            default:return Double.NaN;
        }
    }
    /** Consumption per 100 km; the car may show it the other way round. 0 km per litre or kWh has no finite value. */
    static double per100(double value,String unit,boolean petrol) {
        if(Double.isNaN(value)||Double.isInfinite(value))return Double.NaN;
        if(unit.equals(petrol?"l_per_100km":"kWh_per_100km"))return value;
        return unit.equals(petrol?"km_per_l":"km_per_kWh")&&value!=0?100/value:Double.NaN;
    }
    static double fuelLph(double value,String unit,double speedKmh) {
        if(Double.isNaN(value)||Double.isInfinite(value)||value<0||unit==null)return Double.NaN;
        switch(unit) {
            case "l_per_h":return value;
            case "l_per_100km":return value*speedKmh/100;
            case "km_per_l":return value==0?Double.NaN:speedKmh/value;
            default:return Double.NaN;
        }
    }
}
