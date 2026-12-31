package moi3.trip;

/**
 * Energy and petrol of a trip from the car's own board computer. The cluster keeps three trip memories, each with a distance and an
 * average electric and petrol consumption; distance x average is what the car itself has counted, also while standing still.
 * The averages are rounded to 0.1, so the memory with the shortest distance is the most exact one. Pure and single-threaded.
 */
final class BoardMeter {
    static final int MEMORIES=3;
    /** Below this distance a memory without averages has only just been reset: what it counted so far is close to nothing. */
    private static final double FRESH_KM=.3;

    /** One look at the memories; NaN marks an unavailable value. */
    static final class Reading {
        final double[] km=nan(),kwh=nan(),litres=nan(),kwh100=nan(),litres100=nan();
        /** Averages per 100 km. */
        Reading memory(int i,double distanceKm,double kwhPer100,double litresPer100) {
            km[i]=distanceKm;kwh100[i]=kwhPer100;litres100[i]=litresPer100;kwh[i]=total(distanceKm,kwhPer100);litres[i]=total(distanceKm,litresPer100);return this;
        }
        private static double total(double km,double per100){return km>=0&&!Double.isNaN(per100)&&!Double.isInfinite(per100)?km*per100/100:Double.NaN;}
        private static double[] nan(){return new double[]{Double.NaN,Double.NaN,Double.NaN};}
    }
    private final Counter energy=new Counter(),petrol=new Counter();

    /** The car counts distance in steps of 0.1 km; between two steps the measured distance of the trip fills in. */
    private static final double STEP_KM=.1;
    private final double[] shown={Double.NaN,Double.NaN,Double.NaN},since=new double[MEMORIES];
    private final java.util.ArrayDeque<double[]> recent=new java.util.ArrayDeque<double[]>();private int resets;

    /** Counted before the unit was switched off for a short stop; NaN when unknown. */
    private double earlierKwh=Double.NaN,earlierLitres=Double.NaN;
    static BoardMeter after(double kwh,double litres){BoardMeter m=new BoardMeter();m.earlierKwh=kwh;m.earlierLitres=litres;return m;}
    private static double sum(double earlier,double now){return Double.isNaN(earlier)?now:Double.isNaN(now)?earlier:earlier+now;}

    void add(Reading r){energy.add(r.km,r.kwh);petrol.add(r.km,r.litres);}
    /** drivenKm: distance of this trip by the speed, NaN when unknown. at in milliseconds. */
    void add(Reading r,double drivenKm,long at) {
        for(int i=0;i<MEMORIES;i++) {
            if(Double.isNaN(r.km[i])||Double.isNaN(drivenKm))continue;
            if(r.km[i]!=shown[i]){shown[i]=r.km[i];since[i]=drivenKm;}
            double exact=r.km[i]+Math.min(STEP_KM,Math.max(0,drivenKm-since[i]));
            r.kwh[i]=Reading.total(exact,r.kwh100[i]);r.litres[i]=Reading.total(exact,r.litres100[i]);
        }
        add(r);
        if(energy.resets!=resets){resets=energy.resets;recent.clear();}
        double kwh=kwh();if(Double.isNaN(kwh))return;
        recent.add(new double[]{at,kwh});while(recent.size()>2&&at-recent.peek()[0]>window())recent.poll();
    }
    /** The rounding of the average weighs more as the memory gets longer, so the average time grows with it. */
    private double window(){return Math.max(20000,Math.min(90000,energy.lastKm*1000));}
    /** Average electric power over the last 20 seconds or more; negative while more flows back than is used. NaN until known. */
    double averageKw() {
        if(recent.size()<2)return Double.NaN;
        double[] a=recent.peekFirst(),b=recent.peekLast();double ms=b[0]-a[0];
        return ms<10000?Double.NaN:(b[1]-a[1])*3600000/ms;
    }
    /** Start of the time that averageKw covers. */
    long averageFrom(){return recent.isEmpty()?0:(long)recent.peekFirst()[0];}
    /** NaN until the car has supplied a memory. */
    double kwh(){return sum(earlierKwh,energy.total());}
    double litres(){return sum(earlierLitres,petrol.total());}

    /** Follows one memory at a time. A change to a much shorter memory, or a reset by the car or the driver, keeps what was counted. */
    private static final class Counter {
        private int memory=-1;private boolean started;private double base,carried,now,lastKm;private int doubts;int resets;
        void add(double[] km,double[] amount) {
            if(memory>=0&&km[memory]<lastKm-.05) {
                // Reset: the memory counts from zero again.
                resets++;carried+=now-base;base=now=0;lastKm=km[memory];doubts=0;
            }
            // The averages of a shorter memory are finer, and at start-up the shortest one may answer last.
            if(started&&!Double.isNaN(km[memory]))for(int i=0;i<MEMORIES;i++)if(i!=memory&&km[i]<km[memory]/2&&!Double.isNaN(amount[i])) {
                if(!Double.isNaN(amount[memory])&&!sudden(amount[memory]))now=amount[memory];
                carried+=now-base;memory=i;base=now=amount[i];lastKm=km[i];doubts=0;
            }
            if(memory<0)for(int i=0;i<MEMORIES;i++) {
                boolean fresh=km[i]<FRESH_KM;
                if(Double.isNaN(amount[i])&&!fresh)continue;
                if(memory<0||km[i]<km[memory])memory=i;
            }
            if(memory<0)return;
            if(!started){started=true;base=now=Double.isNaN(amount[memory])?0:amount[memory];}
            if(!Double.isNaN(km[memory]))lastKm=km[memory];
            if(Double.isNaN(amount[memory]))return;
            // During a reset the average can reach zero before the distance does; what was counted must not disappear with it.
            if(sudden(amount[memory])&&++doubts<30)return;
            now=amount[memory];doubts=0;
        }
        private boolean sudden(double amount){return now>.2&&amount<now/2;}
        /** Regenerated energy can exceed the use for a while, so the total may be negative; petrol only wavers by rounding. */
        double total(){return memory<0?Double.NaN:carried+now-base;}
    }
}
