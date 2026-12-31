package moi3.dashboard;

import java.nio.file.*;
import java.util.*;

public final class TripStoreTest {
    static final String HEADER="t_ms\tspeed_kmh\tpower_kw\tfuel_lph\tsoc_pct\tbattery_kwh\tfuel_l\tvolt_12\tlat\tlon\telec_raw\telec_unit\tfuel_raw\tfuel_unit\tflow_engine\tflow_motor\tflow_ac\n";
    static int checks;
    static void check(boolean ok,String what){checks++;if(!ok)throw new AssertionError(what);}
    static String row(long t,String speed,String power,String fuel,String lat,String lon,String ac){return t+"\t"+speed+"\t"+power+"\t"+fuel+"\t\t\t\t\t"+lat+"\t"+lon+"\t\t\t\t\t\t\t"+ac+"\n";}
    static void write(Path file,String text)throws Exception{Files.write(file,text.getBytes("UTF-8"));}

    public static void main(String[] args)throws Exception {
        Path dir=Files.createTempDirectory("trip-store");
        check(new TripStore(dir.resolve("absent")).load().isEmpty(),"missing directory");
        TripStore store=new TripStore(dir);
        write(dir.resolve("trip-1000.tsv"),HEADER+row(0,"10","","0","52","5","1")+"garbage\n"+row(1000,"","-3","1.5","95","5","0")+row(500,"1","1","1","1","1","1")+row(2000,"x","2","","0","0","")+"3000\t12\t4");
        write(dir.resolve("trip-1000.properties"),"elapsed_ms=2000\ndistance_km=1.5\nused_kwh=\ncoverage_power=0.82\n");
        write(dir.resolve("trip-900.tsv"),"");write(dir.resolve("trip-x.tsv"),HEADER);write(dir.resolve("trip-800.tsv"),"no header\n1\t2\n");
        List<TripStore.Trip> trips=store.load();
        check(trips.size()==1,"empty and foreign files skipped");
        TripStore.Trip trip=trips.get(0);
        check(trip.points.size()==3,"malformed, backward and half rows skipped");
        check(Double.isNaN(trip.points.get(0).powerKw)&&Double.isNaN(trip.points.get(2).speedKmh),"blank is unavailable");
        check(trip.points.get(0).located()&&!trip.points.get(1).located()&&!trip.points.get(2).located(),"invalid positions");
        check(trip.points.get(0).drive()==TripStore.ELECTRIC&&trip.points.get(1).drive()==TripStore.PETROL&&trip.points.get(2).drive()==TripStore.UNKNOWN,"drive");
        check(trip.distanceKm==1.5&&Double.isNaN(trip.usedKwh)&&Double.isNaN(trip.fuelLitres)&&trip.coveragePower==.82,"totals");
        check(trip.acTimeShare==.5,"AC time share");
        check(trip.from.isEmpty()&&trip.route().isEmpty(),"no towns");
        Path places=Files.createTempDirectory("trip-places");TripStore towns=new TripStore(places);
        write(places.resolve("trip-1.tsv"),HEADER+row(0,"10","","","52","5","")+row(1000,"10","","","52.2","5",""));write(places.resolve("trip-1.properties"),"distance_km=22\n");
        write(places.resolve("trip-2.tsv"),HEADER+row(0,"10","","","52.2","5.001","")+row(1000,"10","","","51","4",""));write(places.resolve("trip-2.properties"),"distance_km=99\nfrom=Hilversum\nto=Breda\n");
        write(places.resolve("trip-3.tsv"),HEADER+row(0,"10","","","52","5",""));write(places.resolve("trip-3.properties"),"distance_km=0.99\nfrom=Utrecht\nto=Utrecht\n");
        List<TripStore.Trip> two=towns.load();check(two.size()==2&&two.get(0).startedMs==2,"under a kilometre is hidden");
        check(two.get(0).route().equals("Hilversum \u2192 Breda"),"both towns");check(two.get(1).from.isEmpty()&&two.get(1).to.equals("Hilversum")&&two.get(1).route().equals("? \u2192 Hilversum"),"town from a nearby trip "+two.get(1).route());
        check(TripStore.route("Breda","Breda").equals("Breda")&&TripStore.route("Breda","").equals("Breda \u2192 ?"),"one town");
        try{trip.points.clear();check(false,"immutable");}catch(UnsupportedOperationException expected){}

        StringBuilder text=new StringBuilder(HEADER);
        for(int i=0;i<20000;i++)text.append(row(i*1000L+(i>=9000?60000:0),"50","5",i>=5003&&i<5005?"2":"0","52","5",""));
        write(dir.resolve("trip-2000.tsv"),text.toString());
        TripStore.Trip large=store.load().get(0);
        check(large.points.size()<=400&&large.points.size()>350,"downsampled: "+large.points.size());
        check(large.points.get(0).at==0&&large.points.get(large.points.size()-1).at==20059000,"ends kept");
        int petrol=0,gaps=0;for(TripStore.Point p:large.points){if(p.drive()==TripStore.PETROL)petrol++;if(p.gapBefore)gaps++;}
        check(petrol==2,"short petrol part kept");check(gaps==1,"gap kept");
        check(Double.isNaN(large.distanceKm)&&Double.isNaN(large.acTimeShare),"no totals, no AC");
        text=new StringBuilder(HEADER);for(int i=0;i<5000;i++)text.append(row(i*1000L,"50","5",i%2==0?"2":"0","52","5",""));
        write(dir.resolve("trip-3000.tsv"),text.toString());
        int count=store.load().get(0).points.size();check(count<=400&&count>250,"many changes: "+count);

        store.requestRefresh();for(int i=0;i<500&&store.trips()==null;i++)Thread.sleep(10);
        check(store.trips()!=null&&store.trips().size()==3,"loaded in background");
        List<TripStore.Trip> before=store.trips();
        Files.write(dir.resolve("trip-1000.tsv"),("\t0\t\t\t\t\t52\t5\t\t\t\t\t\t\t1\n"+row(4000,"1","1","0","52","5","1")).getBytes("UTF-8"),StandardOpenOption.APPEND);
        for(int i=0;i<1000;i++)store.requestRefresh();
        for(int i=0;i<500&&store.trips().get(2).points.size()==3;i++)Thread.sleep(10);
        check(store.trips().get(2).points.size()==5,"growing file");
        check(before.get(2).points.size()==3&&store.trips().get(0)==before.get(0),"old snapshot intact, unchanged trip reused");

        for(int i=0;i<60;i++)write(dir.resolve("trip-"+(10000+i)+".tsv"),HEADER+row(0,"1","1","0","52","5","1"));
        trips=store.load();check(trips.size()==50&&trips.get(0).startedMs==10059,"50 newest");

        store.requestRefresh();for(int i=0;i<500&&store.trips().size()!=50;i++)Thread.sleep(10);
        TripsPage page=new TripsPage(store);
        check(page.tap(40,560)==false&&page.tap(470,560)&&page.tap(40,560),"paging");
        check(page.tap(100,100)&&page.tap(1500,40)&&page.tap(1300,40),"list and view switch");
        check(!page.tap(100,650)&&!page.tap(900,400),"navigation bar and empty area");
        try(java.util.stream.Stream<Path> files=Files.list(dir)){for(Path f:(Iterable<Path>)files::iterator)Files.delete(f);}Files.delete(dir);
        System.out.println("TripStoreTest: "+checks+" checks passed");
    }
}
