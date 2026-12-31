package moi3.dashboard;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;

/** Reads the trips written by hmi-trip on its own daemon thread. Callers only see immutable snapshots; a missing value is NaN. */
final class TripStore {
    static final int MAX_TRIPS=50,MAX_POINTS=400,UNKNOWN=0,ELECTRIC=1,PETROL=2;
    static final long MAX_BYTES=20L<<20,GAP_MS=5000;
    private static final int MAX_LINE=4096;

    static final class Point {
        final long at;final double speedKmh,powerKw,fuelLph,latitude,longitude;
        /** Other readings in the order of MORE; the last two are averages over half a minute, from the car's trip computer. */
        final double[] more;
        /** The recording stopped for a while somewhere between the previous point and this one. */
        final boolean gapBefore;
        private Point(long at,double[] v,double[] more,boolean gapBefore){this.at=at;speedKmh=v[0];powerKw=v[1];fuelLph=v[2];latitude=v[3];longitude=v[4];this.more=more;this.gapBefore=gapBefore;}
        boolean located(){return !Double.isNaN(latitude)&&!Double.isNaN(longitude);}
        int drive(){return driveOf(fuelLph,more[0]);}
    }
    static final class Trip {
        final long startedMs,elapsedMs;final List<Point> points;
        final double distanceKm,usedKwh,recoveredKwh,netKwh,fuelLitres,electricKm,petrolKm,coveragePower,coverageFuel;
        /** The totals were counted by the car's own trip computer. */
        final boolean counted;
        /** Share of the time with a known AC state in which it was active, and the share of the trip for which it was known. */
        final double acTimeShare,acKnownShare;
        /** Town of departure and arrival, empty when unknown. A trip from before towns were recorded may get them from another trip. */
        volatile String from,to;
        private final String stamp;
        private Trip(long startedMs,String stamp,Properties p,Rows rows) {
            this.startedMs=startedMs;this.stamp=stamp;from=p.getProperty("from","").trim();to=p.getProperty("to","").trim();
            points=Collections.unmodifiableList(rows.points());
            double elapsed=number(p.getProperty("elapsed_ms"));
            elapsedMs=elapsed>=0?(long)elapsed:rows.size<2?-1:rows.at[rows.size-1]-rows.at[0];
            counted="board_computer".equals(p.getProperty("source"));
            distanceKm=number(p.getProperty("distance_km"));usedKwh=number(p.getProperty("used_kwh"));recoveredKwh=number(p.getProperty("recovered_kwh"));
            netKwh=number(p.getProperty("net_kwh"));fuelLitres=number(p.getProperty("fuel_l"));electricKm=number(p.getProperty("electric_km"));
            petrolKm=number(p.getProperty("petrol_km"));coveragePower=number(p.getProperty("coverage_power"));coverageFuel=number(p.getProperty("coverage_fuel"));
            acTimeShare=rows.acKnown==0?Double.NaN:(double)rows.acActive/rows.acKnown;
            acKnownShare=elapsedMs<=0?Double.NaN:Math.min(1,(double)rows.acKnown/elapsedMs);
        }
        private Point end(boolean first) {
            for(int i=0;i<points.size();i++){Point p=points.get(first?i:points.size()-1-i);if(p.located())return p;}
            return null;
        }
        /** Both towns in one line, one town for a round trip or when the other is unknown, empty when neither is known. */
        String route(){return TripStore.route(from,to);}
    }

    private static final double SHORTEST_KM=1,SAME_PLACE_KM=1;
    private static final String ARROW=" \u2192 ";
    static String route(String from,String to){return from.isEmpty()&&to.isEmpty()?"":from.equals(to)?from:from.isEmpty()?T.f("To {0}",to):to.isEmpty()?T.f("From {0}",from):from+ARROW+to;}
    private final Path directory;private boolean requested,started;
    private volatile List<Trip> trips;

    TripStore(Path directory){this.directory=directory;}
    /** Newest first; null until the first load is done. */
    List<Trip> trips(){return trips;}
    /** Cheap: any number of requests during a load lead to one more load. */
    synchronized void requestRefresh() {
        requested=true;
        if(!started) {
            started=true;
            Thread thread=new Thread(this::run,"hmi-dashboard-trips");
            thread.setDaemon(true);thread.setPriority(Thread.MIN_PRIORITY);thread.start();
        }
        notifyAll();
    }
    private void run() {
        while(true) {
            synchronized(this) {
                while(!requested)try{wait();}catch(InterruptedException stop){started=false;return;}
                requested=false;
            }
            try{trips=load();}
            catch(RuntimeException error){if(trips==null)trips=Collections.emptyList();System.err.println("[DASHBOARD] trips not loaded: "+error);}
        }
    }

    /** Runs on the loader thread; package-visible for the tests. */
    List<Trip> load() {
        TreeMap<Long,Path> files=new TreeMap<Long,Path>(Collections.reverseOrder());
        try(DirectoryStream<Path> found=Files.newDirectoryStream(directory,"trip-*.tsv")) {
            for(Path file:found) {
                String name=file.getFileName().toString();
                try{files.put(Long.parseLong(name.substring(5,name.length()-4)),file);}catch(NumberFormatException notATrip){}
            }
        }catch(IOException|DirectoryIteratorException missing){}
        Map<Long,Trip> known=new HashMap<Long,Trip>();
        if(trips!=null)for(Trip trip:trips)known.put(trip.startedMs,trip);
        List<Trip> result=new ArrayList<Trip>();
        for(Map.Entry<Long,Path> entry:files.entrySet()) {
            if(result.size()==MAX_TRIPS)break;
            try {
                Path file=entry.getValue(),totals=directory.resolve("trip-"+entry.getKey()+".properties");
                String stamp=stamp(file)+"/"+stamp(totals);
                Trip trip=known.get(entry.getKey());
                if(trip==null||!trip.stamp.equals(stamp)) {
                    Properties properties=properties(totals);Rows rows=read(file);
                    if(rows.size==0&&properties.isEmpty())continue;
                    trip=new Trip(entry.getKey(),stamp,properties,rows);
                }
                if(trip.distanceKm<SHORTEST_KM)continue; // Too short to look back at; the file stays.
                result.add(trip);
            }catch(IOException|RuntimeException unreadable){}
        }
        for(Trip trip:result){if(trip.from.isEmpty())trip.from=town(result,trip.end(true));if(trip.to.isEmpty())trip.to=town(result,trip.end(false));}
        return Collections.unmodifiableList(result);
    }
    /** The town that a trip recorded within a kilometre of this point. */
    private static String town(List<Trip> trips,Point at) {
        String best="";double near=SAME_PLACE_KM;if(at==null)return best;
        for(Trip trip:trips)for(int i=0;i<2;i++) {
            String name=i==0?trip.from:trip.to;Point p=name.isEmpty()?null:trip.end(i==0);if(p==null)continue;
            double north=(p.latitude-at.latitude)*111.2,east=(p.longitude-at.longitude)*111.2*Math.cos(Math.toRadians(at.latitude)),km=Math.sqrt(north*north+east*east);
            if(km<near){near=km;best=name;}
        }
        return best;
    }
    private static String stamp(Path file) {
        try{return Files.size(file)+":"+Files.getLastModifiedTime(file).toMillis();}catch(IOException missing){return "-";}
    }
    private static Properties properties(Path file) {
        Properties result=new Properties();
        try{if(Files.size(file)<65536)result.load(new StringReader(new String(Files.readAllBytes(file),StandardCharsets.UTF_8)));}
        catch(IOException|IllegalArgumentException missing){result.clear();}
        return result;
    }

    /** Only lines ending in a newline count, so the half-written last line of a growing file is left out. */
    private static Rows read(Path file)throws IOException {
        Rows rows=new Rows();byte[] line=new byte[MAX_LINE],buffer=new byte[65536];int length=0;long total=0;
        try(InputStream in=Files.newInputStream(file)) {
            int count;
            while(total<MAX_BYTES&&(count=in.read(buffer,0,(int)Math.min(buffer.length,MAX_BYTES-total)))>0) {
                total+=count;
                for(int i=0;i<count;i++) {
                    if(buffer[i]!='\n'){if(length<MAX_LINE)line[length]=buffer[i];length++;continue;}
                    if(length<=MAX_LINE)rows.line(new String(line,0,length,StandardCharsets.UTF_8));
                    length=0;
                }
            }
        }
        return rows;
    }

    private static final class Rows {
        private static final String[] NAMES={"speed_kmh","power_kw","fuel_lph","lat","lon","flow_ac","rpm","soc_pct","volt_12","alt_power","alt_sport_kw","throttle_pct","brake_bar","torque_nm","used_kwh","used_l"};
        private int[] columns;private int width,time;
        long[] at=new long[1024];double[][] values=new double[15][1024];int size;long acKnown,acActive;private double lastAc=Double.NaN;

        void line(String text) {
            String[] cells=text.split("\t",-1);
            if(columns==null) {
                List<String> header=Arrays.asList(text.trim().split("\t"));
                if(!header.contains("t_ms"))return;
                time=header.indexOf("t_ms");width=header.size();columns=new int[NAMES.length];
                for(int i=0;i<NAMES.length;i++)columns[i]=header.indexOf(NAMES[i]);
                return;
            }
            double t=cells.length==width?number(cells[time]):Double.NaN;
            if(!(t>=0)||size>0&&t<=at[size-1])return;
            if(size==at.length){at=Arrays.copyOf(at,size*2);for(int i=0;i<15;i++)values[i]=Arrays.copyOf(values[i],size*2);}
            at[size]=(long)t;
            for(int i=0;i<5;i++)values[i][size]=cell(cells,i);
            for(int i=5;i<15;i++)values[i][size]=cell(cells,i+1);
            double latitude=values[3][size],longitude=values[4][size];
            if(!(Math.abs(latitude)<=90&&Math.abs(longitude)<=180)||latitude==0&&longitude==0)values[3][size]=values[4][size]=Double.NaN;
            if(size>0&&!Double.isNaN(lastAc)){long step=at[size]-at[size-1];if(step<=GAP_MS){acKnown+=step;if(lastAc>0)acActive+=step;}}
            lastAc=cell(cells,5);size++;
        }
        private double cell(String[] cells,int i){return columns[i]<0?Double.NaN:number(cells[columns[i]]);}

        /** Turns a running total into use per hour around each row, so its rounding does not show as spikes. */
        private void rate(int column) {
            double[] total=values[column],result=new double[total.length];int from=0,to=0;
            for(int i=0;i<size;i++) {
                while(at[i]-at[from]>15000)from++;
                while(to+1<size&&at[to+1]-at[i]<=15000)to++;
                double hours=(at[to]-at[from])/3600000.0;result[i]=hours<10/3600.0?Double.NaN:(total[to]-total[from])/hours;
            }
            values[column]=result;
        }
        private double[] more(int row){double[] m=new double[10];for(int i=0;i<10;i++)m[i]=values[5+i][row];return m;}
        /** Both rows around every petrol/electric change are kept first; the rest is spread evenly over the trip. */
        List<Point> points() {
            rate(13);rate(14);BitSet keep=new BitSet(size);
            if(size<=MAX_POINTS)keep.set(0,size);
            else {
                BitSet changes=new BitSet(size);
                for(int i=1;i<size;i++)if(driveOf(values[2][i],values[5][i])!=driveOf(values[2][i-1],values[5][i-1])){changes.set(i-1);changes.set(i);}
                int count=changes.cardinality(),limit=MAX_POINTS*3/4,seen=0;
                for(int i=changes.nextSetBit(0);i>=0;i=changes.nextSetBit(i+1),seen++)
                    if(count<=limit||(long)seen*limit/count!=(long)(seen-1)*limit/count||seen==0)keep.set(i);
                int free=MAX_POINTS-keep.cardinality()-2;keep.set(0);keep.set(size-1);
                for(int i=1;i<=free;i++)keep.set((int)((long)i*(size-1)/(free+1)));
            }
            List<Point> result=new ArrayList<Point>(keep.cardinality());boolean gap=false;
            for(int i=0;i<size;i++) {
                if(i>0&&at[i]-at[i-1]>GAP_MS)gap=true;
                if(!keep.get(i))continue;
                result.add(new Point(at[i],new double[]{values[0][i],values[1][i],values[2][i],values[3][i],values[4][i]},more(i),gap));gap=false;
            }
            return result;
        }
    }
    /** The petrol flow decides; without it the engine speed does. */
    private static int driveOf(double fuelLph,double rpm){double engine=Double.isNaN(fuelLph)?rpm:fuelLph;return Double.isNaN(engine)?UNKNOWN:engine>0?PETROL:ELECTRIC;}
    private static double number(String text) {
        if(text==null||text.trim().isEmpty())return Double.NaN;
        try{double value=Double.parseDouble(text.trim());return Double.isInfinite(value)?Double.NaN:value;}catch(NumberFormatException malformed){return Double.NaN;}
    }
}
