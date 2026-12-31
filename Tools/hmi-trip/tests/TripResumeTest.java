package moi3.trip;

import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;

/** A short stop with the car switched off: every TripLog is another start of the unit, with its own monotonic clock. */
public final class TripResumeTest {
    private static final long WALL=1700000000000L,MINUTE=60000;
    public static void main(String[] args)throws Exception {
        Path dir=Files.createTempDirectory("trip-resume");
        try {
            drive(dir,5000,WALL,"Breda");String first="trip-"+WALL;Properties p=props(dir,first);double km=number(p,"distance_km");
            yes("one trip",count(dir)==1&&km>1.6&&km<1.7);
            Files.write(dir.resolve(first+".tsv"),"99\t5".getBytes(StandardCharsets.UTF_8),StandardOpenOption.APPEND);
            drive(dir,700,WALL+2*MINUTE+9*MINUTE,"Tilburg");p=props(dir,first);
            yes("still one trip",count(dir)==1);near(2*km,number(p,"distance_km"));near(13*MINUTE,number(p,"elapsed_ms"));
            yes("towns",p.getProperty("from").equals("Breda")&&p.getProperty("to").equals("Tilburg"));near(1,number(p,"coverage_speed"));near(2*.3333,number(p,"used_kwh"));
            List<String> rows=Files.readAllLines(dir.resolve(first+".tsv"));long last=-1;int torn=0;
            for(String row:rows.subList(1,rows.size())){String[] c=row.split("\t",-1);if(c.length<5){torn++;continue;}long t=Long.parseLong(c[0]);yes("time goes on",t>last);last=t;}
            yes("only one header and the cut row",torn==1&&rows.stream().filter(r->r.startsWith("t_ms")).count()==1);near(13*MINUTE,last);
            drive(dir,1,WALL+13*MINUTE+10*MINUTE,"Tilburg");yes("ten minutes is another trip",count(dir)==2);
            drive(dir,1,WALL-5*MINUTE,"");yes("a clock that runs behind",count(dir)==3);
            // The first trip after a start can have a name that is an hour ahead; the clock is right again before it ends.
            long real=WALL+300*MINUTE;TripLog log=new TripLog(dir);
            for(long t=0;t<=2*MINUTE;t+=1000)log.sample(new TripMath.Sample(1+t,50,10,Double.NaN),String.join("\t",Collections.nCopies(10,"")),real+t+(t<MINUTE?60*MINUTE:0));
            drive(dir,1,real+7*MINUTE,"");yes("a name from a wrong clock",count(dir)==4);near(9*MINUTE,number(props(dir,"trip-"+(real+60*MINUTE)),"elapsed_ms"));
        }finally{try(java.util.stream.Stream<Path> all=Files.walk(dir)){for(Path x:(Iterable<Path>)all.sorted(Comparator.reverseOrder())::iterator)Files.delete(x);}}
        BoardMeter meter=BoardMeter.after(2,Double.NaN);near(2,meter.kwh());yes("petrol unknown",Double.isNaN(meter.litres()));
        meter.add(new BoardMeter.Reading().memory(0,10,20,5));meter.add(new BoardMeter.Reading().memory(0,20,20,5));near(4,meter.kwh());near(.5,meter.litres());
        System.out.println("TripResumeTest passed");
    }
    /** Two minutes at 50 km/h with 10 kW, and then the power is cut. */
    private static void drive(Path dir,long at,long wall,String town)throws Exception {
        TripLog log=new TripLog(dir);
        for(long t=0;t<=2*MINUTE;t+=1000){log.town(town);log.sample(new TripMath.Sample(at+t,50,10,Double.NaN),String.join("\t",Collections.nCopies(10,"")),wall+t);}
    }
    private static int count(Path dir)throws Exception {int n=0;try(DirectoryStream<Path> d=Files.newDirectoryStream(dir,"trip-*.tsv")){for(Path x:d)n++;}return n;}
    private static Properties props(Path dir,String name)throws Exception {Properties p=new Properties();try(java.io.Reader in=Files.newBufferedReader(dir.resolve(name+".properties"))){p.load(in);}return p;}
    private static double number(Properties p,String key){return Double.parseDouble(p.getProperty(key));}
    private static void near(double expected,double value){if(!(Math.abs(expected-value)<=Math.max(.002,expected*.001)))throw new AssertionError(expected+" but "+value);}
    private static void yes(String what,boolean ok){if(!ok)throw new AssertionError(what);}
}
