package moi3.trip;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;

/**
 * One TSV per trip, at most one row per second, written in batches to limit flash wear. A trip starts when the car
 * moves and ends after a long stop. A shorter stop belongs to the trip, also when the car was switched off meanwhile. The summary is rewritten with every batch, so a sudden power-off loses at most one batch.
 */
final class TripLog {
    static final long STOP_MS=10L*60000,FLUSH_MS=30000,MIN_FREE=200L<<20,TOTAL_CAP=100L<<20;
    static final double MOVING_KMH=1,START_KM=2;
    static final String HEADER="t_ms\tspeed_kmh\tpower_kw\tfuel_lph\tsoc_pct\tbattery_kwh\tfuel_l\tvolt_12\tlat\tlon\telec_raw\telec_unit\tfuel_raw\tfuel_unit\tflow_engine\tflow_motor\tflow_ac\talt_elec\talt_elec_unit\talt_power\talt_power_unit\talt_engine_kw\talt_sport_kw\trpm\ttorque\tcomfort\tcomfort_unit\tavg_elec\tavg_elec_unit\tavg_fuel\tavg_fuel_unit\trecovered_raw\tthrottle_pct\tbrake_bar\ttorque_nm\tbraking\tcan\tlimit_kmh\tsigns\tgear\taccel_side_g\taccel_along_g\toil_c\tcoolant_c\tgearbox_c\tclimate_w\tlive_elec\tlive_elec_unit\tlive_fuel\tlive_fuel_unit\tused_kwh\tused_l\n";
    private final Path dir;private final StringBuilder pending=new StringBuilder();
    private TripMath math;private BoardMeter board;private String from="",to="",town="";private volatile String name;private long started,lastMoving,lastMovingWall,lastFlush;private boolean failed;

    TripLog(Path dir){this.dir=dir;}
    boolean recording(){return math!=null;}
    TripMath totals(){return math;}
    /** Name of the trip that is being recorded, or null. Any thread. */
    String current(){return name;}

    /** The town the car is in, empty when unknown. On the thread that calls sample. */
    void town(String name){town=name==null?"":name.replaceAll("[\\p{Cntrl}\\\\]"," ").trim();if(town.length()>60)town=town.substring(0,60).trim();}

    /** extra: the columns after fuel_lph, already formatted. wallMs names the file; at is monotonic. */
    void sample(TripMath.Sample sample,String extra,long wallMs){sample(sample,extra,wallMs,new BoardMeter.Reading());}
    void sample(TripMath.Sample sample,String extra,long wallMs,BoardMeter.Reading memories) {
        boolean moving=sample.speedKmh>=MOVING_KMH;
        if(math==null) {
            if(!moving||failed)return;
            if(!resume(sample.at,wallMs)){math=new TripMath();board=new BoardMeter();from=to="";started=sample.at;name="trip-"+wallMs;pending.append(HEADER);}
            lastFlush=sample.at;
        }
        if(moving){lastMoving=sample.at;lastMovingWall=wallMs;}
        math.add(sample);board.add(memories,math.speedMs>0?math.distanceKm:Double.NaN,sample.at);
        // A first position that comes late does not say where the trip began.
        if(!town.isEmpty()){if(from.isEmpty()&&!(math.distanceKm>START_KM))from=town;to=town;}
        pending.append(sample.at-started).append('\t').append(number(sample.speedKmh)).append('\t').append(number(sample.powerKw))
            .append('\t').append(number(sample.fuelLph)).append('\t').append(extra).append('\t').append(number(board.kwh())).append('\t').append(number(board.litres())).append('\n');
        TripFeed.publish(math,sample,board);TripFeed.towns(from,to);
        if(sample.at-lastMoving>=STOP_MS)finish();
        else if(sample.at-lastFlush>=FLUSH_MS){flush(false);lastFlush=sample.at;}
    }
    /** Goes on with the last trip when that ended less than STOP_MS ago by the clock and was cut off, not completed. */
    private boolean resume(long at,long wallMs) {
        try {
            // The clock can be wrong just after a start, so the name of a trip says little: the stop is counted from the end that was noted last.
            long stopped=STOP_MS;String last=null;Properties p=null;
            try(DirectoryStream<Path> files=Files.newDirectoryStream(dir,"trip-*.properties")) {
                for(Path file:files)try(java.io.Reader in=Files.newBufferedReader(file,StandardCharsets.UTF_8)) {
                    Properties one=new Properties();one.load(in);long ago=wallMs-Long.parseLong(one.getProperty("ended_ms","0"));
                    if(ago>=0&&ago<stopped){stopped=ago;p=one;last=file.getFileName().toString().replace(".properties","");}
                }catch(IOException|IllegalArgumentException other){}
            }
            if(last==null||!"false".equals(p.getProperty("complete")))return false;
            Path rows=dir.resolve(last+".tsv");String[] saved=p.getProperty("resume","").split(",");
            if(saved.length!=15)return false;
            try(java.io.BufferedReader in=Files.newBufferedReader(rows,StandardCharsets.UTF_8)){if(!HEADER.trim().equals(String.valueOf(in.readLine()).trim()))return false;}
            double[] v=new double[saved.length];for(int i=0;i<v.length;i++)v[i]=Double.parseDouble(saved[i]);
            // The power can go in the middle of a row.
            try(java.nio.channels.SeekableByteChannel end=Files.newByteChannel(rows)){java.nio.ByteBuffer one=java.nio.ByteBuffer.allocate(1);end.position(end.size()-1);end.read(one);if(one.get(0)!='\n')pending.append('\n');}
            math=TripMath.of(v);board=BoardMeter.after(v[13],v[14]);from=p.getProperty("from","").trim();to=p.getProperty("to","").trim();
            started=at-Long.parseLong(p.getProperty("elapsed_ms"))-stopped;lastMovingWall=wallMs;name=last;return true;
        }catch(IOException|RuntimeException none){pending.setLength(0);return false;}
    }
    void finish(){if(math==null)return;flush(true);math=null;TripFeed.publish(null,null,null);TripFeed.towns("","");name=null;pending.setLength(0);}

    private void flush(boolean complete) {
        if(failed){pending.setLength(0);return;}
        try {
            Files.createDirectories(dir);
            if(dir.toFile().getUsableSpace()<MIN_FREE)throw new IOException("free space below "+(MIN_FREE>>20)+" MB");
            Files.write(dir.resolve(name+".tsv"),pending.toString().getBytes(StandardCharsets.UTF_8),StandardOpenOption.CREATE,StandardOpenOption.APPEND);
            Path temporary=dir.resolve(name+".tmp");
            Files.write(temporary,summary(complete).getBytes(StandardCharsets.UTF_8));
            Files.move(temporary,dir.resolve(name+".properties"),StandardCopyOption.REPLACE_EXISTING);
            prune();
        }catch(IOException|RuntimeException error){failed=true;System.err.println("[TRIP LOG] stopped until restart: "+error);}
        pending.setLength(0);
    }
    /** The duration ends with the last movement: the long stop that ends a trip is not part of it. */
    private String summary(boolean complete) {
        TripMath m=math;boolean counted=!m.live(m.powerMs)&&!Double.isNaN(board.kwh());double petrol=board.litres();
        return "format=1\ncomplete="+complete+"\nelapsed_ms="+Math.max(0,lastMoving-started)+"\ndistance_km="+number(m.distanceKm)
            +"\nused_kwh="+(counted?number(board.kwh()):measured(m.usedKwh,m.powerMs))+"\nrecovered_kwh="+measured(m.recoveredKwh,m.powerMs)+"\nnet_kwh="+(counted?number(board.kwh()):measured(m.netKwh(),m.powerMs))
            +"\nfuel_l="+(!m.live(m.fuelMs)&&!Double.isNaN(petrol)?number(Math.max(0,petrol)):measured(m.fuelLitres,m.fuelMs))+"\nelectric_km="+measured(m.electricKm,m.driveMs)+"\npetrol_km="+measured(m.petrolKm,m.driveMs)
            +"\nsource="+(counted?"board_computer":"live")
            +"\npeak_kw="+number(m.peakKw)+"\npeak_recovery_kw="+number(m.peakRecoveryKw)
            +"\ncoverage_speed="+number(m.coverage(m.speedMs))+"\ncoverage_power="+number(m.coverage(m.powerMs))+"\ncoverage_fuel="+number(m.coverage(m.fuelMs))+"\nfrom="+from+"\nto="+to+"\nended_ms="+lastMovingWall+"\nresume="+saved()+"\n";
    }
    /** Unrounded, for resume. */
    private String saved(){StringBuilder text=new StringBuilder();for(double v:math.totals())text.append(v).append(',');return text.append(board.kwh()).append(',').append(board.litres()).toString();}
    private static String measured(double value,long ms){return ms==0?"":number(value);}
    static String number(double value){return Double.isNaN(value)||Double.isInfinite(value)?"":String.format(Locale.ROOT,"%.4f",value);}

    /** Oldest trips go first once the size cap is reached; the current trip is always kept. */
    private void prune()throws IOException {
        List<Path> trips=new ArrayList<Path>();long total=0;
        try(DirectoryStream<Path> files=Files.newDirectoryStream(dir,"trip-*.tsv")){for(Path file:files){trips.add(file);total+=Files.size(file);}}
        Collections.sort(trips);
        for(Path file:trips) {
            if(total<=TOTAL_CAP)return;
            String id=file.getFileName().toString().replace(".tsv","");if(id.equals(name))continue;
            total-=Files.size(file);Files.delete(file);Files.deleteIfExists(dir.resolve(id+".properties"));
        }
    }
}
