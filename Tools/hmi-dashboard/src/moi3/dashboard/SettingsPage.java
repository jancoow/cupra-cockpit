package moi3.dashboard;

/** A few simple choices, one per row, in a few parts. */
final class SettingsPage implements Page {
    private static final int SWITCH=0,KWH=1,LITRE=2,ACTION=3;
    private static final int THEME=7,LOOK=8;
    /** The part it is in, kind, title and explanation. A new part appears by itself; at most five rows in one part. */
    private static final Object[][] ROWS={
        {"Display",LOOK,"Look","Shapes and letters of all pages."},
        {"Display",THEME,"Theme","The colours. Every theme goes with every look."},
        {"Display",SWITCH,"Open when the car starts","Shows the cockpit first. Tap Close for the normal Home screen."},
        {"Display",ACTION,"Reset the layout","Left, right and centre of the cockpit as they were at first."},
        {"Trip costs",KWH,"Electricity price","Per kWh, to estimate what a trip costs. In steps of 1 or 10 cents."},
        {"Trip costs",LITRE,"Petrol price","Per litre."}};
    private static final java.util.List<String> PARTS=new java.util.ArrayList<String>();
    static{for(Object[] row:ROWS)if(!PARTS.contains(row[0]))PARTS.add((String)row[0]);}
    static final float TOP=106,ROW=104,LEFT=48,RIGHT=1512,BUTTON=190,HEIGHT=62,STEP=92,GAP=2,AMOUNT=190,NAME=230,TAB=220,TAB_Y=20,TAB_HEIGHT=64;
    private int part;
    static int parts(){return PARTS.size();}
    static float[] tab(int i){return new float[]{RIGHT-(PARTS.size()-i)*TAB,TAB_Y,TAB,TAB_HEIGHT};}
    /** Row i of the part that is shown, or null. */
    private Object[] row(int i){for(Object[] row:ROWS)if(PARTS.get(part).equals(row[0])&&i--==0)return row;return null;}
    /** Rows in the fullest part. */
    static int most(){int most=0;for(String name:PARTS){int count=0;for(Object[] row:ROWS)if(name.equals(row[0]))count++;most=Math.max(most,count);}return most;}
    /** Cents per button: two before the amount and two after it. */
    private static final int[] STEPS={-10,-1,1,10};private static final String[] SIGNS={"-10","-1","+1","+10"};
    private final Settings settings;private final Layout layout;private final Prices prices;private final ThemeChoice theme;private long reset=Long.MIN_VALUE/2;
    SettingsPage(){this(Settings.saved(),Layout.saved(),Prices.saved(),ThemeChoice.saved());}
    SettingsPage(Settings settings,Layout layout,Prices prices){this(settings,layout,prices,new ThemeChoice());}
    SettingsPage(Settings settings,Layout layout,Prices prices,ThemeChoice theme){this.settings=settings;this.layout=layout;this.prices=prices;this.theme=theme;}

    /** Button i of a price row. */
    static float[] step(int row,int i){float x=RIGHT-4*STEP-3*GAP-AMOUNT+i*(STEP+GAP)+(i>1?AMOUNT:0);return new float[]{x,middle(row)-HEIGHT/2,STEP,HEIGHT};}
    /** Previous and next look or theme, with the name between them. */
    static float[] arrow(int row,boolean next){return new float[]{next?RIGHT-STEP:RIGHT-2*STEP-NAME,middle(row)-HEIGHT/2,STEP,HEIGHT};}
    static float middle(int row){return TOP+(row+.5f)*ROW-4;}
    public void draw(Painter p,Readings readings) {
        Style.background(p);Style.strong(p,T.t("Settings"),LEFT,30,44,Painter.LEFT,Theme.now.text);
        for(int i=0;i<PARTS.size();i++){float[] c=tab(i);Style.tab(p,c[0],c[1],c[2],c[3],T.t(PARTS.get(i)),i==part);}
        Object[] row;
        for(int i=0;(row=row(i))!=null;i++) {
            int kind=(Integer)row[1];float y=middle(i);
            if(Look.now.round)Style.card(p,LEFT-24,TOP+i*ROW-1,RIGHT-LEFT+48,ROW-6);else if(i>0&&Look.now.slanted)p.rect(LEFT,TOP+i*ROW-4,RIGHT-LEFT,2,Theme.now.track);
            Style.strong(p,T.t((String)row[2]),LEFT,y-34,30,Painter.LEFT,Theme.now.text);p.text(T.t((String)row[3]),LEFT,y+7,24,Painter.LEFT,Theme.now.muted);
            if(kind==KWH||kind==LITRE){price(p,i,prices.cents(kind==KWH?Prices.KWH:Prices.LITRE));continue;}
            if(kind==LOOK||kind==THEME){picker(p,i,kind==LOOK?Look.now.name:Theme.now.name);continue;}
            boolean on=kind==SWITCH&&settings.open(),done=kind==ACTION&&DashboardScreen.now()-reset<2000;
            Style.block(p,new float[]{RIGHT-BUTTON,y-HEIGHT/2,BUTTON,HEIGHT},on?Theme.now.accent:Theme.now.button,Theme.now.background,true,true);
            Style.strong(p,Look.say(T.t(kind==ACTION?done?"DONE":"RESET":on?"ON":"OFF")),RIGHT-BUTTON/2,y-28*.4f,28,Painter.CENTER,on?Look.now.bare?Theme.now.accentText:Theme.now.onAccent:Style.quiet());
        }
    }
    private static void picker(Painter p,int row,String name) {
        for(int d=-1;d<=1;d+=2) {
            float[] c=arrow(row,d>0);float x=c[0]+STEP/2,y=middle(row);
            Style.block(p,c,Theme.now.button,Theme.now.background,true,true);p.line(new float[]{x-5*d,y-11,x+6*d,y,x-5*d,y+11},4,Style.quiet());
        }
        Style.strong(p,T.t(name),RIGHT-STEP-NAME/2,middle(row)-32*.4f,32,Painter.CENTER,Theme.now.accentText);
    }
    private static void price(Painter p,int row,int cents) {
        for(int i=0;i<4;i++) {
            float[] c=step(row,i);boolean usable=cents>0||i>1;
            Style.block(p,c,usable?Theme.now.button:Theme.now.flat,Theme.now.background,i==0||i==2,i==1||i==3);Style.strong(p,SIGNS[i],c[0]+STEP/2,c[1]+HEIGHT/2-26*.4f,26,Painter.CENTER,usable?Style.quiet():Theme.now.dim);
        }
        float x=step(row,1)[0]+STEP+AMOUNT/2+GAP/2f;boolean set=cents>0;
        if(set)Style.strong(p,Prices.euros(cents/100.0),x,middle(row)-36*.4f,36,Painter.CENTER,Theme.now.accentText);else p.text(T.t("Not set"),x,middle(row)-14,26,Painter.CENTER,Theme.now.muted);
    }
    public boolean tap(float x,float y) {
        for(int i=0;i<PARTS.size();i++){float[] c=tab(i);if(x>=c[0]&&x<c[0]+c[2]&&y>=c[1]&&y<c[1]+c[3]){part=i;return true;}}
        int row=(int)Math.floor((y-TOP+4)/ROW);Object[] shown=row<0?null:row(row);if(shown==null)return false;
        int kind=(Integer)shown[1];
        if(kind==KWH||kind==LITRE) {
            for(int i=0;i<4;i++){float[] c=step(row,i);if(x>=c[0]-1&&x<c[0]+STEP+1){prices.change(kind==KWH?Prices.KWH:Prices.LITRE,STEPS[i]);return true;}}
            return false;
        }
        if(kind==LOOK||kind==THEME) {
            for(int i=0;i<2;i++){float[] c=arrow(row,i==1);if(x>=c[0]-15&&x<c[0]+STEP+15){if(kind==LOOK)theme.look(i==0?-1:1);else theme.theme(i==0?-1:1);return true;}}
            return false;
        }
        if(x<RIGHT-BUTTON-60)return false;
        if(kind==ACTION){layout.reset();reset=DashboardScreen.now();}else settings.open(!settings.open());
        return true;
    }
}
