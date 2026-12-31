package moi3.trip;

import java.nio.file.*;
import java.util.*;

/** Run with -ea-independent checks: java -cp classes moi3.trip.TripTest */
public final class TripTest {
    private static int checks;
    private static void near(String what,double expected,double actual){checks++;if(!(Math.abs(expected-actual)<1e-6))throw new AssertionError(what+": expected "+expected+" got "+actual);}
    private static void yes(String what,boolean ok){checks++;if(!ok)throw new AssertionError(what);}
    private static final double NA=Double.NaN;
    private static TripMath run(int seconds,double speed,double kw,double lph){TripMath m=new TripMath();for(int i=0;i<=seconds;i++)m.add(new TripMath.Sample(i*1000L,speed,kw,lph));return m;}

    public static void main(String[] args)throws Exception {
        org.dsi.ifc.cardriverassistance.TSDSignFct fifty=new org.dsi.ifc.cardriverassistance.TSDSignFct(),wet=new org.dsi.ifc.cardriverassistance.TSDSignFct(),pass=new org.dsi.ifc.cardriverassistance.TSDSignFct();
        fifty.sign=1;fifty.signDynamicValue=50;wet.sign=1;wet.signDynamicValue=30;wet.addSign=7;pass.sign=5;
        if(!Double.isNaN(DirectCar.limit(new org.dsi.ifc.cardriverassistance.TSDSignFct[5]))||DirectCar.limit(new org.dsi.ifc.cardriverassistance.TSDSignFct[]{pass,wet,fifty,null,null})!=50)throw new AssertionError("speed limit");
        DirectCar.sign(0,fifty,1);DirectCar.sign(1,pass,1);if(DirectCar.get("limit.kmh")!=50||!DirectCar.signs().equals("1:50:0 5:0:0"))throw new AssertionError("signs "+DirectCar.signs()+" "+DirectCar.said());
        DirectCar.sign(0,fifty,0);DirectCar.sign(1,null,1);if(!Double.isNaN(DirectCar.get("limit.kmh"))||!DirectCar.signs().isEmpty())throw new AssertionError("no signs");
        TripMath m=run(3600,100,20,0);
        near("distance",100,m.distanceKm);near("used",20,m.usedKwh);near("recovered",0,m.recoveredKwh);near("electric km",100,m.electricKm);near("petrol km",0,m.petrolKm);
        m=run(3600,50,-10,6);
        near("recovery only",10,m.recoveredKwh);near("no use",0,m.usedKwh);near("litres",6,m.fuelLitres);near("petrol km",50,m.petrolKm);near("peak recovery",10,m.peakRecoveryKw);yes("no peak use",Double.isNaN(m.peakKw));

        m=new TripMath();m.add(new TripMath.Sample(0,NA,30,NA));m.add(new TripMath.Sample(4000,NA,-10,NA));
        near("zero crossing used",30/2.0*3/3600,m.usedKwh);near("zero crossing recovered",10/2.0*1/3600,m.recoveredKwh);

        m=new TripMath();m.add(new TripMath.Sample(0,100,20,0));m.add(new TripMath.Sample(60000,100,20,0));
        near("gap is not invented",0,m.distanceKm);near("gap energy",0,m.usedKwh);near("gap lowers coverage",0,m.coverage(m.powerMs));
        m.add(new TripMath.Sample(59000,100,20,0));near("time cannot go back",60000,m.elapsedMs);

        m=run(10,80,NA,NA);near("missing power",0,m.powerMs);yes("distance still counts",m.distanceKm>0);near("unknown fuel is not electric",0,m.electricKm);

        near("kW",-12,TripMath.powerKw(-12,"kW",0));near("kWh/100km",18,TripMath.powerKw(20,"kWh_per_100km",90));near("km/kWh",20,TripMath.powerKw(5,"km_per_kWh",100));
        yes("unknown unit",Double.isNaN(TripMath.powerKw(1,"enum:9",50)));yes("0 km/kWh",Double.isNaN(TripMath.powerKw(0,"km_per_kWh",50)));yes("unknown speed",Double.isNaN(TripMath.powerKw(20,"kWh_per_100km",NA)));
        near("l/h",2,TripMath.fuelLph(2,"l_per_h",NA));near("l/100km",6,TripMath.fuelLph(6,"l_per_100km",100));yes("negative fuel",Double.isNaN(TripMath.fuelLph(-1,"l_per_h",0)));

        Path dir=Files.createTempDirectory("trip-test");
        TripLog log=new TripLog(dir);StringBuilder cells=new StringBuilder("80");for(int i=TripLog.HEADER.split("\t",-1).length-7;i>0;i--)cells.append("\t");String extra=cells.toString();
        for(int i=0;i<60;i++)log.sample(new TripMath.Sample(i*1000L,0,1,0),extra,1000);
        yes("parked is not a trip",!log.recording()&&dir.toFile().list().length==0);
        for(int i=60;i<=360;i++){log.town(i<63?"":i<300?"'s-Hertogenbosch":i<350?" Ti\\l\nburg":"");log.sample(new TripMath.Sample(i*1000L,60,12,0),extra,2000);}
        yes("towns "+Arrays.toString(TripFeed.towns()),TripFeed.towns()[0].equals("'s-Hertogenbosch")&&TripFeed.towns()[1].equals("Ti l burg"));
        yes("live totals",TripFeed.snapshot().get("distance.km")>4.9&&TripFeed.snapshot().get("power.kw")==12);
        yes("saved while driving",Files.exists(dir.resolve("trip-2000.tsv"))&&props(dir,"trip-2000").getProperty("complete").equals("false"));
        for(int i=361;i<=361+600;i++)log.sample(new TripMath.Sample(i*1000L,0,0,0),extra,2000);
        yes("ends after a long stop",!log.recording()&&TripFeed.snapshot().isEmpty());
        Properties p=props(dir,"trip-2000");
        yes("towns saved",p.getProperty("from").equals("'s-Hertogenbosch")&&p.getProperty("to").equals("Ti l burg")&&TripFeed.towns()[0].isEmpty());
        yes("complete",p.getProperty("complete").equals("true"));yes("km "+p,Math.abs(Double.parseDouble(p.getProperty("distance_km"))-5.0083)<1e-3);
        yes("kwh",Math.abs(Double.parseDouble(p.getProperty("used_kwh"))-1.0017)<1e-3);
        List<String> rows=Files.readAllLines(dir.resolve("trip-2000.tsv"));int columns=rows.get(0).split("\t",-1).length;
        for(String row:rows)yes("columns "+row,row.split("\t",-1).length==columns);
        log.sample(new TripMath.Sample(2000000,50,NA,NA),extra,3000);log.sample(new TripMath.Sample(2001000,50,NA,NA),extra,3000);
        yes("live unknown is absent",!TripFeed.snapshot().containsKey("used.kwh")&&!TripFeed.snapshot().containsKey("power.kw")&&TripFeed.snapshot().containsKey("distance.km"));log.finish();
        yes("unknown is blank, not 0",props(dir,"trip-3000").getProperty("used_kwh").isEmpty());
        export(dir);
        for(String file:dir.toFile().list()){yes("no leftovers "+file,!file.endsWith(".tmp"));Files.delete(dir.resolve(file));}Files.delete(dir);
        meter(Files.createTempDirectory("trip-meter"));
        System.out.println("TripTest: "+checks+" checks passed");
    }
    private static void export(Path trips)throws Exception {
        Path root=Files.createTempDirectory("trip-usb"),a=root.resolve("tmp/USB/PORT1/PART1"),b=root.resolve("tmp/USB/PORT2/PART1"),seen=Files.createDirectory(root.resolve("obs"));
        Files.createDirectories(a);Files.createDirectories(b.resolve(TripExport.FOLDER));Files.createDirectories(root.resolve("proc"));
        Files.write(seen.resolve("observations-ab12-90.tsv"),new byte[]{1});Files.write(seen.resolve("state.tsv"),new byte[]{1});
        TripExport export=new TripExport(root,trips,seen);
        yes("no mount table",export.run()==0);
        Files.write(root.resolve("proc/mounts"),"/dev/sda1 /tmp/USB/PORT1/PART1 vfat rw 0 0\n/dev/sdb1 /tmp/USB/PORT2/PART1 vfat ro 0 0\n".getBytes());
        yes("no folder and read-only are skipped",export.run()==0&&a.toFile().list().length==0);
        Files.write(root.resolve("proc/mounts"),"/dev/sda1 /tmp/USB/PORT1/PART1 vfat rw 0 0\n/dev/sdb1 /tmp/USB/PORT2/PART1 vfat rw,noatime 0 0\n".getBytes());
        yes("copies trips and observations",export.run()==5&&a.toFile().list().length==0);
        yes("nothing new",export.run()==0);
        Path out=b.resolve(TripExport.FOLDER);
        yes("identical",Arrays.equals(Files.readAllBytes(trips.resolve("trip-2000.tsv")),Files.readAllBytes(out.resolve("trip-2000.tsv")))&&!Files.exists(out.resolve("observations/state.tsv")));
        Files.write(trips.resolve("trip-3000.tsv"),"more\n".getBytes(),StandardOpenOption.APPEND);
        yes("a trip in progress waits",export.run("trip-3000")==0);yes("only the grown file",export.run()==1);
        try(java.util.stream.Stream<Path> all=Files.walk(root)){for(Path file:all.sorted(Comparator.reverseOrder()).toArray(Path[]::new)){yes("no temporary file",!file.toString().endsWith(".tmp"));Files.delete(file);}}
    }
    private static BoardMeter.Reading board(double km,double kwh,double l){return new BoardMeter.Reading().memory(1,km,kwh,l);}
    private static void meter(Path dir)throws Exception {
        BoardMeter b=new BoardMeter();b.add(new BoardMeter.Reading());yes("no memory",Double.isNaN(b.kwh())&&Double.isNaN(b.litres()));
        b.add(board(10,20,5));near("starts at zero",0,b.kwh());b.add(board(20,18,6));near("kWh",1.6,b.kwh());near("litres",.7,b.litres());
        b.add(board(20,19,6));near("standing still counts",1.8,b.kwh());
        b.add(board(Double.NaN,Double.NaN,Double.NaN));near("a gap changes nothing",1.8,b.kwh());
        b.add(board(.1,Double.NaN,Double.NaN));near("reset keeps the total",1.8,b.kwh());b.add(board(5,20,4));near("after a reset",2.8,b.kwh());near("petrol after a reset",.9,b.litres());
        b=new BoardMeter();b.add(new BoardMeter.Reading().memory(0,900,15,3).memory(1,2,30,13).memory(2,5000,16,4));
        b.add(new BoardMeter.Reading().memory(0,910,99,3).memory(1,12,20,10).memory(2,5010,99,4));near("shortest memory is used",1.8,b.kwh());
        b=new BoardMeter();b.add(board(0,Double.NaN,Double.NaN));b.add(board(4,25,0));near("from a reset memory",1,b.kwh());near("no petrol",0,b.litres());
        near("km per litre",100/7.7,TripMath.per100(7.7,"km_per_l",true));near("same unit",31,TripMath.per100(31,"kWh_per_100km",false));yes("wrong unit",Double.isNaN(TripMath.per100(5,"kWh_per_100km",true)));
        b=new BoardMeter();b.add(new BoardMeter.Reading().memory(1,5000,16,4));b.add(new BoardMeter.Reading().memory(1,5000,16,4).memory(0,1,20,5));
        b.add(new BoardMeter.Reading().memory(1,5005,16.1,4).memory(0,6,18,5));near("the shorter memory takes over",.88,b.kwh());near("petrol too",.25,b.litres());
        b=new BoardMeter();b.add(board(10,20,5));b.add(board(20,18,6));b.add(board(20,0,0));near("average reset before the distance",1.6,b.kwh());b.add(board(0,Double.NaN,Double.NaN));b.add(board(5,20,4));near("nothing lost",2.6,b.kwh());near("nor petrol",.9,b.litres());
        TripLog log=new TripLog(dir);StringBuilder cells=new StringBuilder("80");for(int i=TripLog.HEADER.split("\t",-1).length-7;i>0;i--)cells.append("\t");
        for(int i=0;i<=600;i++)log.sample(new TripMath.Sample(i*1000L,60,i==5||i==6?9:Double.NaN,i==5||i==6?3:Double.NaN,0),cells.toString(),8000,board(Math.floor((1+i/60d)*10+1e-9)/10,20,6));
        yes("two live seconds do not replace the board computer",TripFeed.snapshot().get("used.kwh")>1.9&&TripFeed.snapshot().get("fuel.l")>.5);
        for(int i=601;i<=1201&&log.recording();i++)log.sample(new TripMath.Sample(i*1000L,0,Double.NaN,Double.NaN,0),cells.toString(),8000,board(11,20,6));
        Properties short_=props(dir,"trip-8000");yes("source "+short_,short_.getProperty("source").equals("board_computer")&&Double.parseDouble(short_.getProperty("used_kwh"))>1.9);
        yes("the long stop is not driving time",short_.getProperty("elapsed_ms").equals("600000")&&log.current()==null);
        for(int i=0;i<=360;i++)log.sample(new TripMath.Sample(i*1000L,60,Double.NaN,Double.NaN,i<180?0:1500),cells.toString(),9000,board(Math.floor((1+i/60d)*10+1e-9)/10,20,6));
        yes("live kWh",Math.abs(TripFeed.snapshot().get("used.kwh")-1.2)<.02);yes("live litres",Math.abs(TripFeed.snapshot().get("fuel.l")-.36)<.01);yes("average power from the trip computer: "+TripFeed.snapshot().get("electric.kw"),Math.abs(TripFeed.snapshot().get("electric.kw")-12)<.7);
        log.finish();Properties p=props(dir,"trip-9000");
        yes("saved kWh",Math.abs(Double.parseDouble(p.getProperty("used_kwh"))-1.2)<.02);yes("saved litres",Math.abs(Double.parseDouble(p.getProperty("fuel_l"))-.36)<.01);yes("source",p.getProperty("source").equals("board_computer")&&p.getProperty("recovered_kwh").isEmpty());
        yes("engine speed splits the distance",Math.abs(Double.parseDouble(p.getProperty("electric_km"))-3)<.05&&Math.abs(Double.parseDouble(p.getProperty("petrol_km"))-3)<.05);
    }
    private static Properties props(Path dir,String name)throws Exception{Properties p=new Properties();try(java.io.InputStream in=Files.newInputStream(dir.resolve(name+".properties"))){p.load(in);}return p;}
}
