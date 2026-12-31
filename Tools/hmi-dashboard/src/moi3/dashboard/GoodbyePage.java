package moi3.dashboard;

/** The trip in a few figures and the next charge, for the moment after the ignition went off. Figures that are unknown are left out. */
class GoodbyePage implements Page {
    private static final float LEFT=130,RIGHT=1430,STEP=222;
    static final float BUTTON_W=230,BUTTON_H=72,BUTTON_X=RIGHT-2*BUTTON_W,BUTTON_Y=566;
    private static final String[] DAYS={"Monday","Tuesday","Wednesday","Thursday","Friday","Saturday","Sunday"};
    private final Readings trip;private final String route;private final ChargeControl.State fixed;
    /** The readings of the moment the ignition went off; afterwards the car stops sending them. */
    GoodbyePage(Readings trip){this(trip,"",ChargeControl.State.EMPTY);}
    GoodbyePage(Readings trip,String route){this(trip,route,null);}
    /** fixed: for previews and tests; null follows the car. */
    GoodbyePage(Readings trip,String route,ChargeControl.State fixed){this.trip=trip;this.route=route;this.fixed=fixed;}
    private ChargeControl.State charge(){return fixed==null?ChargeControl.snapshot():fixed;}

    public void draw(Painter p,Readings now) {
        Readings r=trip;p.rect(0,0,Painter.WIDTH,Painter.HEIGHT,Theme.now.background);
        double km=r.get("trip.distance.km"),ms=r.get("trip.elapsed.ms");boolean drove=km>=.1;
        Style.strong(p,T.t(drove?"Trip finished":"Goodbye"),LEFT,72,72,Painter.LEFT,Theme.now.text);
        if(!Look.now.bare)p.rect(LEFT,172,96,4,Theme.now.accent);
        if(drove) {
            p.text(SongText.plainCut(route,RIGHT-LEFT,34),LEFT,198,34,Painter.LEFT,Theme.now.muted);
            float x=LEFT;x=figure(p,x,r.text("trip.distance.km",1),"km",Theme.now.text);
            if(ms>=60000) {
                long m=(long)(ms/60000);x=figure(p,x,m<60?""+m:DashboardPage.clock(ms),m<60?"min":T.t("hours"),Theme.now.text);
                x=figure(p,x,""+Math.round(km/(ms/3600000)),T.t("km/h average"),Theme.now.text);
            }
            if(r.has("trip.used.kwh"))x=figure(p,x,r.text("trip.used.kwh",1),"kWh",Theme.now.electric);
            if(r.get("trip.fuel.l")>=.05)x=figure(p,x,r.text("trip.fuel.l",1),T.t("litres"),Theme.now.petrol);
            double cost=Prices.saved().cost(r.get("trip.used.kwh"),r.get("trip.fuel.l"));if(!Double.isNaN(cost))figure(p,x,Prices.euros(cost),T.t("estimated"),Theme.now.text);
        }
        if(r.has("soc.pct")) {
            Style.bar(p,LEFT,460,RIGHT-LEFT,4,r.get("soc.pct")/100,Theme.now.electric);
            p.text(T.f("Battery {0}%",r.text("soc.pct",0)),LEFT,480,28,Painter.LEFT,Theme.now.muted);
            if(r.has("range.electric.km"))p.text(T.f("{0} km electric",r.text("range.electric.km",0)),RIGHT,480,28,Painter.RIGHT,Theme.now.muted);
        }
        charging(p,charge());
    }
    /** What the car is going to do once it is plugged in. */
    private static void charging(Painter p,ChargeControl.State c) {
        if(c.timer==ChargeControl.UNKNOWN)return;
        boolean direct=c.now==ChargeControl.YES;
        String title,detail;
        if(c.timer==ChargeControl.NO){title=T.t("Charges as soon as you plug in");detail=T.t("No departure time is set");}
        else {
            title=direct?T.t("Charges as soon as you plug in"):c.hour<0?T.t("Charges for your departure time"):c.today?T.f("Ready today at {0}",ChargeControl.clock(c.hour,c.minute))
                :c.day<0?T.f("Ready at {0}",ChargeControl.clock(c.hour,c.minute)):T.f("Ready {0} at {1}",T.t(DAYS[c.day]),ChargeControl.clock(c.hour,c.minute));
            if(!direct&&c.charges==ChargeControl.NO)title=T.t("The departure timer does not charge");
            detail=c.pending!=ChargeControl.UNKNOWN?T.t("Asked the car, waiting for its answer"):direct?T.t("The departure time is skipped"):c.cheap!=null?T.f("Low tariff {0}",c.cheap):T.t("The car picks the start itself");
        }
        p.text(title,LEFT,570,34,Painter.LEFT,Theme.now.text);p.text(detail,LEFT,617,25,Painter.LEFT,c.pending!=ChargeControl.UNKNOWN?Theme.now.pending:Theme.now.muted);
        if(!c.writable)return;
        if(Look.now.slanted)for(int i=0;i<2;i++)Style.block(p,new float[]{BUTTON_X+i*BUTTON_W,BUTTON_Y,BUTTON_W-2+i*2,BUTTON_H},Theme.now.button,Theme.now.background,i==0,i==1);
        Style.tab(p,BUTTON_X,BUTTON_Y,BUTTON_W,BUTTON_H,T.t("On timer"),!direct);Style.tab(p,BUTTON_X+BUTTON_W,BUTTON_Y,BUTTON_W,BUTTON_H,T.t("Charge now"),direct);
    }
    private static float figure(Painter p,float x,String value,String unit,int color) {
        Style.figure(p,value,x,282,72,Painter.LEFT,color);p.text(unit,x,374,27,Painter.LEFT,Theme.now.muted);return x+STEP;
    }
    /** True when the tap was for this page, so that it stays; any other tap closes it. */
    public boolean tap(float x,float y) {
        if(!charge().writable||x<BUTTON_X-10||x>=RIGHT+10||y<BUTTON_Y-14||y>=BUTTON_Y+BUTTON_H+14)return false;
        ask(x>=BUTTON_X+BUTTON_W);return true;
    }
    /** The one place that asks the car for something. */
    void ask(boolean now){ChargeControl.tap(now);}
}
