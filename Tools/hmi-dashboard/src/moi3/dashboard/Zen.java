package moi3.dashboard;

/** What the Zen look shows instead of the figures and bars: one figure per side and one in the centre. What needs attention appears only when it is there. */
final class Zen {
    /** All main figures stand on this line. */
    private static final float LINE=292,SIDE=144;
    private Zen(){}
    private static void number(Painter p,String text,float x,float size,int color){p.text(text,x,LINE-size*.787f,size,Painter.CENTER,color);}
    /** A figure with its unit below it; a dash when the car does not send it. */
    private static void side(Painter p,Readings r,String key,int decimals,String unit,float at,float size) {
        boolean known=r.has(key);number(p,known?r.text(key,decimals):"-",at+SIDE,size,known?Theme.now.text:Theme.now.muted);small(p,unit,at,320,Theme.now.muted);
    }
    private static void small(Painter p,String text,float at,float y,int color){p.text(text,at+SIDE,y,26,Painter.CENTER,color);}

    static void drive(Painter p,Readings r,float at){side(p,r,"speed.kmh",0,"km/h",at,128);}
    static void battery(Painter p,Readings r,float at) {
        side(p,r,"soc.pct",0,"%",at,r.get("soc.pct")>=99.5?112:128);double minutes=r.get("charge.minutes");
        if(!(r.get("charge.kw")>0))return;
        small(p,r.text("charge.kw",1)+" kW",at,384,Theme.now.recovery);if(minutes>=0)small(p,DashboardPage.left(minutes),at,420,Theme.now.muted);
    }
    static void engine(Painter p,Readings r,float at){side(p,r,DashboardPage.HOT_KEYS[0],0,"°C",at,128);small(p,T.t(DashboardPage.HOT_NAMES[0]),at,356,Theme.now.muted);}
    static void trip(Painter p,Readings r,float at) {
        double km=r.get("trip.distance.km");side(p,r,"trip.distance.km",km>=99.95?0:1,T.t("km this trip"),at,km>=999.5?88:104);
        if(r.has("trip.used.kwh"))small(p,r.text("trip.used.kwh",2)+" kWh",at,384,Theme.now.electric);
        if(r.has("trip.fuel.l"))small(p,r.text("trip.fuel.l",2)+" l",at,420,Theme.now.petrol);
    }

    /** The power, or in one word what drives the car when there is no figure. */
    static void centre(Painter p,Readings r) {
        double kw=r.get("power.kw"),engine=r.get("flow.engine"),motor=r.get("flow.motor");
        if(Double.isNaN(kw)) {
            if(engine>=0||motor>=0)number(p,Look.say(T.t(engine==1?"PETROL":motor==1?"ELECTRIC":"READY")),DashboardPage.MIDDLE,96,engine==1?Theme.now.petrol:motor==1?Theme.now.electric:Theme.now.text);
            else if(!(r.get("charge.kw")>0)){number(p,"-",DashboardPage.MIDDLE,176,Theme.now.muted);p.text("kW",DashboardPage.MIDDLE,320,26,Painter.CENTER,Theme.now.muted);}
        } else {
            p.text(DashboardPage.wording(kw),DashboardPage.MIDDLE,112,28,Painter.CENTER,Theme.now.muted);
            number(p,DashboardPage.figure(kw),DashboardPage.MIDDLE,176,DashboardPage.color(kw));
            p.text("kW",DashboardPage.MIDDLE,320,26,Painter.CENTER,Theme.now.muted);
            indicator(p,DashboardPage.part(kw));
            // Not beside the figure, because that is electric.
            if(engine==1)p.text(T.t("Petrol engine running"),DashboardPage.MIDDLE,434,24,Painter.CENTER,Theme.now.petrol);
        }
        String warning=warning(r,4);if(!warning.isEmpty())p.text(warning,DashboardPage.MIDDLE,480,28,Painter.CENTER,Theme.now.warning);
    }
    /** A thin line with zero in the middle; the dot is where the value is now. */
    private static void indicator(Painter p,double part) {
        float half=170,y=404,to=DashboardPage.MIDDLE+(float)(half*part);
        p.rect(DashboardPage.MIDDLE-half,y-1,2*half,2,Theme.now.track);p.rect(DashboardPage.MIDDLE-half,y-4,2,8,Theme.now.ring);p.rect(DashboardPage.MIDDLE+half-2,y-4,2,8,Theme.now.ring);
        p.rect(Math.min(to,DashboardPage.MIDDLE),y-1.5f,Math.abs(to-DashboardPage.MIDDLE),3,part<0?Theme.now.recovery:DashboardPage.strong(part));
        p.rect(DashboardPage.MIDDLE-1,y-6,2,12,Theme.now.muted);p.disc(to,y,7,Theme.now.text);
    }
    /** What is too hot or too fast now, on one line; empty when all is well. Of what does not fit in most, only the number is given. */
    static String warning(Readings r,int most) {
        String text="";int found=0;
        for(int i=0;i<DashboardPage.HOT.length;i++)if(r.get(DashboardPage.HOT_KEYS[i])>=DashboardPage.HOT[i])if(found++<most)text+=(text.isEmpty()?"":"   ")+T.t(DashboardPage.HOT_NAMES[i])+" "+r.text(DashboardPage.HOT_KEYS[i],0)+" °C";
        if(r.get("rpm")>DashboardPage.RED_RPM)if(found++<most)text+=(text.isEmpty()?"":"   ")+r.text("rpm",0)+" rpm";
        return found>most?text+"  +"+(found-most):text;
    }
}
