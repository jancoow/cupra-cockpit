package moi3.dashboard;

import java.text.SimpleDateFormat;
import java.util.*;

/** Recorded trips: a list on the left, the selected trip as a graph or a route line on the right. */
final class TripsPage implements Page {
    static final int ROWS=6;
    static final float LIST_X=30,LIST_W=450,LIST_Y=88,ROW_H=76,PAGER_Y=552,PAGER_H=68,BUTTON_W=150,
        X=530,RIGHT_X=1520,SWITCH_X=1240,SWITCH_Y=20,SWITCH_H=64,SWITCH_W=140,VIEW_Y=274,VIEW_BOTTOM=614;
    private static final long REFRESH_NS=15000000000L;
    private final TripStore store;private final SimpleDateFormat date=new SimpleDateFormat("EEE d MMM, HH:mm",Locale.forLanguageTag(T.t("language.tag","en")));
    private long selected=-1,refreshed;private int first;private boolean map,requested,byDrive=true;private int metric;private Metric[] offered={};
    private static final class Metric {
        final String name,unit;final int column,decimals;
        Metric(String name,String unit,int column,int decimals){this.name=name;this.unit=unit;this.column=column;this.decimals=decimals;}
        double of(TripStore.Point p){return column==-1?p.speedKmh:column==-2?p.powerKw:p.more[column];}
        /** Electric and petrol keep their own colour. */
        int color(){return column==8||column==-2?Theme.now.electricGraph:column==9?Theme.now.petrol:Theme.now.gauge;}
    }
    private static final Metric[] METRICS={new Metric("Speed","km/h",-1,0),new Metric("Electric","kW",8,1),new Metric("Petrol","l/h",9,1),new Metric("Power","kW",-2,0),new Metric("Engine","rpm",0,0),new Metric("Throttle","%",5,0),
        new Metric("Brake","bar",6,0),new Metric("Battery","%",1,0),new Metric("Meter","",3,0),new Metric("Output","kW",4,0),new Metric("Torque","Nm",7,0),new Metric("12 V","V",2,1)};
    /** Only what this trip has: a reading that never left zero tells nothing, except for speed. */
    private static Metric[] offered(List<TripStore.Point> points) {
        List<Metric> result=new ArrayList<Metric>();
        for(Metric m:METRICS){boolean any=false;for(TripStore.Point p:points){double v=m.of(p);if(!Double.isNaN(v)&&(v!=0||m.column==-1)){any=true;break;}}if(any&&result.size()<8)result.add(m);}
        return result.toArray(new Metric[0]);
    }
    static final float CHIP_Y=218,CHIP_H=44,CHIP_W=110;
    private void chips(Painter p) {
        int extra=map?1:0;
        for(int i=0;i<offered.length+extra;i++) {
            boolean active=map&&byDrive?i==0:i-extra==metric;float x=X+i*CHIP_W;
            if(Look.now.round)Style.round(p,x,CHIP_Y,CHIP_W-6,CHIP_H,Style.CORNER,active?Theme.now.accent:Theme.now.panel);else if(Look.now.bare){if(active)p.disc(x+(CHIP_W-6)/2,CHIP_Y+CHIP_H-3,2.5f,Theme.now.accent);}else{p.rect(x,CHIP_Y,CHIP_W-6,CHIP_H,Theme.now.panel);p.rect(x,CHIP_Y+CHIP_H-3,CHIP_W-6,3,active?Theme.now.accent:Theme.now.track);}
            p.text(T.t(i<extra?"Drive":offered[i-extra].name),x+(CHIP_W-6)/2,CHIP_Y+9,22,Painter.CENTER,active?Style.tabText():Theme.now.muted);
        }
    }


    TripsPage(TripStore store){this.store=store;}

    public void draw(Painter p,Readings readings) {
        long now=System.nanoTime();
        if(!requested||now-refreshed>REFRESH_NS){requested=true;refreshed=now;store.requestRefresh();}
        p.rect(0,0,Painter.WIDTH,Style.NAVIGATION_TOP,Theme.now.background);
        List<TripStore.Trip> trips=store.trips();
        if(trips==null||trips.isEmpty()){p.text(T.t(trips==null?"Loading trips":"No trips recorded yet"),Painter.WIDTH/2f,285,40,Painter.CENTER,Theme.now.muted);return;}
        date.setTimeZone(TimeZone.getDefault());
        TripStore.Trip trip=selected(trips);
        list(p,trips,trip);
        String route=trip.route(),when=date.format(new Date(trip.startedMs)),took=trip.elapsedMs<0?"--":duration(trip.elapsedMs);
        p.text(route.isEmpty()?when:SongText.plainCut(route,SWITCH_X-X-20,34),X,22,34,Painter.LEFT,Theme.now.text);
        p.text(route.isEmpty()?took:when+"   "+took,X,60,22,Painter.LEFT,Theme.now.muted);
        Style.tab(p,SWITCH_X,SWITCH_Y,SWITCH_W,SWITCH_H,T.t("Graph"),!map);Style.tab(p,SWITCH_X+SWITCH_W,SWITCH_Y,SWITCH_W,SWITCH_H,T.t("Map"),map);
        totals(p,trip);
        offered=offered(trip.points);if(metric>=offered.length)metric=0;
        if(offered.length>0)chips(p);
        if(map)route(p,trip.points,byDrive||offered.length==0?null:offered[metric]);else graph(p,trip.points,offered.length==0?METRICS[0]:offered[metric]);
    }
    public boolean tap(float x,float y) {
        List<TripStore.Trip> trips=store.trips();
        if(trips==null||trips.isEmpty()||y>=Style.NAVIGATION_TOP)return false;
        if(y>=SWITCH_Y&&y<SWITCH_Y+SWITCH_H&&x>=SWITCH_X&&x<SWITCH_X+2*SWITCH_W){map=x>=SWITCH_X+SWITCH_W;return true;}
        if(y>=CHIP_Y-6&&y<CHIP_Y+CHIP_H+6&&x>=X) {
            int i=(int)((x-X)/CHIP_W),extra=map?1:0;if(i>=offered.length+extra)return false;
            if(i<extra)byDrive=true;else{metric=i-extra;if(map)byDrive=false;}
            return true;
        }
        if(x<LIST_X||x>=LIST_X+LIST_W)return false;
        int start=first(trips);
        if(y>=LIST_Y&&y<LIST_Y+ROWS*ROW_H) {
            int index=start+(int)((y-LIST_Y)/ROW_H);
            if(index>=trips.size())return false;
            selected=trips.get(index).startedMs;return true;
        }
        if(y<PAGER_Y||y>=PAGER_Y+PAGER_H)return false;
        if(x<LIST_X+BUTTON_W&&start>0){first=start-ROWS;return true;}
        if(x>=LIST_X+LIST_W-BUTTON_W&&start+ROWS<trips.size()){first=start+ROWS;return true;}
        return false;
    }
    private TripStore.Trip selected(List<TripStore.Trip> trips){for(TripStore.Trip trip:trips)if(trip.startedMs==selected)return trip;return trips.get(0);}
    private int first(List<TripStore.Trip> trips){return Math.min(first,(trips.size()-1)/ROWS*ROWS);}

    private void list(Painter p,List<TripStore.Trip> trips,TripStore.Trip shown) {
        p.text(T.t("Trips"),LIST_X+20,28,40,Painter.LEFT,Theme.now.text);
        int start=first(trips);
        for(int i=start;i<Math.min(trips.size(),start+ROWS);i++) {
            TripStore.Trip trip=trips.get(i);float y=LIST_Y+(i-start)*ROW_H;
            if(trip==shown&&Look.now.bare)p.disc(LIST_X+6,y+27,3.5f,Theme.now.accent);
            else if(trip==shown&&Look.now.round)Style.card(p,LIST_X,y,LIST_W,ROW_H);
            else if(trip==shown){p.rect(LIST_X,y,LIST_W,ROW_H,Theme.now.panel);p.rect(LIST_X,y,4,ROW_H,Theme.now.accent);}
            else if(Look.now.slanted)p.rect(LIST_X+20,y+ROW_H-1,LIST_W-20,1,Theme.now.track);
            String route=trip.route(),when=date.format(new Date(trip.startedMs));
            p.text(route.isEmpty()?when:SongText.plainCut(route,LIST_W-40,27),LIST_X+20,y+9,27,Painter.LEFT,Theme.now.text);
            if(!route.isEmpty())p.text(when,LIST_X+20,y+42,23,Painter.LEFT,Theme.now.muted);
            p.text(number(trip.distanceKm,1)+" km",LIST_X+LIST_W-20,y+42,23,Painter.RIGHT,Theme.now.muted);
        }
        if(trips.size()<=ROWS)return;
        float y=PAGER_Y+20;
        p.text(T.t("Previous"),LIST_X+20,y,27,Painter.LEFT,start>0?Theme.now.accentText:Theme.now.track);
        p.text((start/ROWS+1)+" / "+((trips.size()-1)/ROWS+1),LIST_X+LIST_W/2,y,25,Painter.CENTER,Theme.now.muted);
        p.text(T.t("Next"),LIST_X+LIST_W-20,y,27,Painter.RIGHT,start+ROWS<trips.size()?Theme.now.accentText:Theme.now.track);
    }
    private static void totals(Painter p,TripStore.Trip t) {
        String[] names={"Distance","Used","Recovered","Net","Petrol","On battery","On petrol","Cost, estimated"},units={"km","kWh","kWh","kWh","l","km","km",""};
        double[] amounts={t.distanceKm,t.usedKwh,t.recoveredKwh,t.netKwh,t.fuelLitres,t.electricKm,t.petrolKm,Prices.saved().cost(t.netKwh,t.fuelLitres)};int count=0;
        // Only what the car supplied. Net is use minus recovery, so it is left out when use is there.
        for(int i=0;i<names.length;i++)if(Double.isNaN(amounts[i])||i==3&&!Double.isNaN(t.usedKwh))names[i]=null;else count++;
        float step=Math.min(198,(RIGHT_X-X)/(float)Math.max(1,count)),x=X,size=count>5?30:36,small=count>6?19:21;
        for(int i=0;i<names.length;i++) {
            if(names[i]==null)continue;
            p.text(i==7?Prices.euros(amounts[i]):number(amounts[i],i==4?2:1)+" "+units[i],x,102,size,Painter.LEFT,Theme.now.text);p.text(T.t(names[i]),x,146,small,Painter.LEFT,Theme.now.muted);x+=step;
        }
        String missing="";
        if(!t.counted&&t.coveragePower<.95)missing=T.f("Energy measured for {0} of the trip",percent(t.coveragePower));
        if(!t.counted&&t.coverageFuel<.95)missing+=(missing.isEmpty()?"":", ")+T.f("petrol measured for {0} of the trip",percent(t.coverageFuel));
        if(t.counted)p.text(T.t("Energy and petrol from the car's trip computer"),X,186,23,Painter.LEFT,Theme.now.muted);else p.text(missing,X,186,23,Painter.LEFT,Theme.now.pending);
        if(!Double.isNaN(t.acTimeShare))p.text(T.f(t.acKnownShare<.95?"AC active for {0} of the measured time":"AC active for {0} of the trip time",percent(t.acTimeShare)),RIGHT_X,186,23,Painter.RIGHT,Theme.now.muted);
    }

    private static void graph(Painter p,List<TripStore.Point> points,Metric metric) {
        long from=points.isEmpty()?0:points.get(0).at,to=points.isEmpty()?0:points.get(points.size()-1).at;
        if(to<=from){p.text(T.t("No readings recorded for this trip"),(X+RIGHT_X)/2,400,30,Painter.CENTER,Theme.now.muted);return;}
        plot(p,points,metric,VIEW_Y,300,from,to);
        double minutes=(to-from)/60000.0,step=step(minutes/6);
        for(int i=0;i*step<=minutes*1.0001;i++) {
            float x=(float)(X+60+(RIGHT_X-X-60)*(i*step/minutes));boolean end=x>RIGHT_X-40;
            p.text(number(i*step,step<1?1:0)+(i==0?" min":""),end?RIGHT_X:x,VIEW_BOTTOM-24,20,end?Painter.RIGHT:i==0?Painter.LEFT:Painter.CENTER,Theme.now.muted);
        }
    }
    private static void plot(Painter p,List<TripStore.Point> points,Metric metric,float y,float height,long from,long to) {
        double low=0,high=0;boolean any=false;
        for(TripStore.Point point:points){double v=metric.of(point);if(!Double.isNaN(v)){any=true;low=Math.min(low,v);high=Math.max(high,v);}}
        int color=metric.color();p.text(T.t(metric.name)+" "+metric.unit,X+60,y,20,Painter.LEFT,color);
        float top=y+34,bottom=y+height,left=X+60;
        if(!any){p.text("--",(left+RIGHT_X)/2,(top+bottom)/2-20,34,Painter.CENTER,Theme.now.muted);return;}
        double step=step(Math.max(1,high-low)/3);low=Math.floor(low/step)*step;high=Math.max(low+step,Math.ceil(high/step)*step);
        for(int i=(int)Math.round(low/step);i<=Math.round(high/step);i++) {
            float at=(float)(bottom-(i*step-low)/(high-low)*(bottom-top));
            p.rect(left,at,RIGHT_X-left,i==0?2:1,i==0?Theme.now.axis:Theme.now.track);
            p.text(number(i*step,step<1?1:0),left-12,at-10,20,Painter.RIGHT,Theme.now.muted);
        }
        float[] line=new float[points.size()*2];int n=0;
        for(TripStore.Point point:points) {
            double v=metric.of(point);
            if(point.gapBefore||Double.isNaN(v)){stroke(p,line,n,3,color);n=0;}
            if(Double.isNaN(v))continue;
            line[n++]=left+(RIGHT_X-left)*(point.at-from)/(to-from);line[n++]=(float)(bottom-(v-low)/(high-low)*(bottom-top));
        }
        stroke(p,line,n,3,color);
    }

    /** Little is teal, much is red; what flows back is green. */
    private static int heat(double v,double max) {
        if(v<0)return Theme.now.recovery;
        double f=Math.min(1,v/max)*2;int a=f<1?Theme.now.electric:Theme.now.pending,b=f<1?Theme.now.pending:Theme.now.warning,out=0xFF;if(f>=1)f-=1;
        // Few steps, so that neighbouring points stay one line.
        f=Math.round(f*6)/6.0;
        for(int shift=16;shift>=0;shift-=8)out=out<<8|(int)Math.round((a>>shift&255)+((b>>shift&255)-(a>>shift&255))*f);
        return out;
    }
    private static void route(Painter p,List<TripStore.Point> points,Metric metric) {
        double top=0;if(metric!=null)for(TripStore.Point point:points){double v=metric.of(point);if(v>top)top=v;}if(top==0)top=1;
        double south=90,north=-90,west=180,east=-180;int located=0;TripStore.Point start=null,end=null;
        for(TripStore.Point point:points)if(point.located()) {
            south=Math.min(south,point.latitude);north=Math.max(north,point.latitude);west=Math.min(west,point.longitude);east=Math.max(east,point.longitude);
            if(start==null)start=point;end=point;located++;
        }
        if(located<2){p.text(T.t("No route recorded for this trip"),(X+RIGHT_X)/2,400,30,Painter.CENTER,Theme.now.muted);return;}
        float width=RIGHT_X-X-200,height=VIEW_BOTTOM-VIEW_Y;
        double squeeze=Math.cos(Math.toRadians((south+north)/2)),wide=(east-west)*squeeze,tall=north-south;
        // A parked car still gets a sensible scale: at least about 100 m across.
        double scale=Math.min((width-40)/Math.max(wide,.001),(height-40)/Math.max(tall,.001));
        double middleX=(west+east)/2,middleY=(south+north)/2;float cx=X+width/2,cy=VIEW_Y+height/2;
        float[] line=new float[points.size()*2+2];int n=0,color=0;TripStore.Point last=null;float lastX=0,lastY=0;
        for(TripStore.Point point:points) {
            if(!point.located()){stroke(p,line,n,6,color);n=0;last=null;continue;}
            float x=(float)(cx+(point.longitude-middleX)*squeeze*scale),y=(float)(cy-(point.latitude-middleY)*scale);
            if(last!=null) {
                double v=metric==null?0:metric.of(point);
                int next=metric!=null?point.gapBefore||Double.isNaN(v)?Theme.now.muted:heat(v,top):point.gapBefore||last.drive()==TripStore.UNKNOWN||point.drive()==TripStore.UNKNOWN?Theme.now.muted
                    :last.drive()==TripStore.PETROL||point.drive()==TripStore.PETROL?Theme.now.petrol:Theme.now.electric;
                if(n==0||next!=color){stroke(p,line,n,6,color);n=0;color=next;line[n++]=lastX;line[n++]=lastY;}
                line[n++]=x;line[n++]=y;
            }
            last=point;lastX=x;lastY=y;
        }
        stroke(p,line,n,6,color);
        marker(p,(float)(cx+(start.longitude-middleX)*squeeze*scale),(float)(cy-(start.latitude-middleY)*scale),Theme.now.recovery);
        marker(p,(float)(cx+(end.longitude-middleX)*squeeze*scale),(float)(cy-(end.latitude-middleY)*scale),Theme.now.warning);
        String[] names={"Electric","Petrol","Unknown","Start","End"};int[] colors={Theme.now.electric,Theme.now.petrol,Theme.now.muted,Theme.now.recovery,Theme.now.warning};
        if(metric!=null) {
            for(int i=0;i<=12;i++)p.rect(RIGHT_X-160+i*12,VIEW_Y+34,12,8,heat(top*i/12,top));
            p.text("0",RIGHT_X-160,VIEW_Y+46,20,Painter.LEFT,Theme.now.muted);p.text(number(top,top<10?1:0)+" "+metric.unit,RIGHT_X,VIEW_Y+46,20,Painter.RIGHT,Theme.now.muted);
        }
        for(int i=metric==null?0:3;i<5;i++) {
            float y=VIEW_Y+30+i*42;
            if(i<3)p.rect(RIGHT_X-160,y+9,34,6,colors[i]);else marker(p,RIGHT_X-143,y+12,colors[i]);
            p.text(T.t(names[i]),RIGHT_X-110,y,24,Painter.LEFT,Theme.now.text);
        }
    }
    private static void marker(Painter p,float x,float y,int color){p.disc(x,y,12,Theme.now.background);p.disc(x,y,9,color);}
    private static void stroke(Painter p,float[] line,int length,float width,int color){if(length>=4)p.line(Arrays.copyOf(line,length),width,color);}
    private static double step(double rough){double ten=Math.pow(10,Math.floor(Math.log10(rough))),part=rough/ten;return (part<=1?1:part<=2?2:part<=5?5:10)*ten;}
    /** Rounded down, so an incomplete measurement never reads as a complete one. */
    private static String percent(double share){return (int)Math.floor(share*100+1e-9)+"%";}
    private static String duration(long ms){long minutes=ms/60000;return minutes<60?minutes+" min":minutes/60+" h "+minutes%60+" min";}
    private static String number(double value,int decimals) {
        if(Double.isNaN(value))return "--";
        String text=String.format(Locale.ROOT,"%."+decimals+"f",value);
        return text.startsWith("-")&&text.matches("-0(\\.0*)?")?text.substring(1):text;
    }
}
