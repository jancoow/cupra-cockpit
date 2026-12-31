package moi3.dashboard;

import java.io.File;
import java.nio.file.*;
import java.util.Locale;

/** Renders the Trips page with synthetic trips; the coordinates are invented. Arguments: font, output directory. */
public final class TripsPreview {
    public static void main(String[] args)throws Exception {
        File font=new File(args[0]);Path out=Paths.get(args[1]),data=Files.createTempDirectory(out,"trips-");
        TripStore store=new TripStore(data);TripsPage page=new TripsPage(store);
        store.requestRefresh();while(store.trips()==null)Thread.sleep(10);
        Preview.save(page,Readings.EMPTY,font,out.resolve("trips-empty.png").toFile());
        for(int i=0;i<14;i++)trip(data,1790000000000L-i*31000000L,i);
        store.requestRefresh();while(store.trips().size()<14)Thread.sleep(10);
        Preview.save(page,Readings.EMPTY,font,out.resolve("trips-graph.png").toFile());
        page.tap(TripsPage.SWITCH_X+TripsPage.SWITCH_W+10,TripsPage.SWITCH_Y+10);
        Preview.save(page,Readings.EMPTY,font,out.resolve("trips-map.png").toFile());
        page.tap(TripsPage.X+TripsPage.CHIP_W*2+10,TripsPage.CHIP_Y+10);Preview.save(page,Readings.EMPTY,font,out.resolve("trips-heat.png").toFile());
    }
    private static void trip(Path dir,long start,int index)throws Exception {
        StringBuilder text=new StringBuilder("t_ms\tspeed_kmh\tpower_kw\tfuel_lph\tlat\tlon\tflow_ac\tused_kwh\tused_l\n");
        int seconds=2500+index*200;double lat=10.2,lon=20.4,heading=.4,km=0,electric=0,used=0,recovered=0,litres=0;
        for(int t=0;t<seconds;t++) {
            double speed=Math.max(0,55+45*Math.sin(t/190.0)+12*Math.sin(t/31.0)),power=speed*.2+22*Math.sin(t/27.0);
            boolean petrol=t>900&&t<1500,known=t<1900||t>2050;double fuel=petrol?4+speed/30:0,step=speed/3600;
            heading+=.004*Math.sin(t/140.0)+.0012;lat+=step*Math.cos(heading)/111.2;lon+=step*Math.sin(heading)/111.2/Math.cos(Math.toRadians(lat));
            km+=step;if(!petrol)electric+=step;litres+=fuel/3600;if(power>0)used+=power/3600;else recovered-=power/3600;
            text.append(String.format(Locale.ROOT,"%d\t%.1f\t%s\t%s\t%.6f\t%.6f\t%d\t%.4f\t%.4f\n",t*1000L,speed,known?String.format(Locale.ROOT,"%.2f",power):"",known?String.format(Locale.ROOT,"%.2f",fuel):"",lat,lon,t%1000<370?1:0,used-recovered,litres));
        }
        Files.write(dir.resolve("trip-"+start+".tsv"),text.toString().getBytes("UTF-8"));
        Files.write(dir.resolve("trip-"+start+".properties"),String.format(Locale.ROOT,"elapsed_ms=%d\ndistance_km=%.4f\nused_kwh=%.4f\nrecovered_kwh=%.4f\nnet_kwh=%.4f\nfuel_l=%s\nelectric_km=%.4f\npetrol_km=%.4f\ncoverage_power=%s\ncoverage_fuel=0.97\n"+(index%5==4?"":index%5==3?"from=Girona\nto=Girona\n":index%2==0?"from=Barcelona\nto=Girona\n":"from=Sitges\nto=Tarragona\n"),
            (seconds-1)*1000L,km,used,recovered,used-recovered,index==2?"":String.format(Locale.ROOT,"%.4f",litres),electric,km-electric,index==0?"0.82":"1.0").getBytes("UTF-8"));
    }
}
