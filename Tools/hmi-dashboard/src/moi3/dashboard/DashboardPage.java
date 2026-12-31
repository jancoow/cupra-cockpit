package moi3.dashboard;

/**
 * Full-screen view: speed and car values left, drive or map in the centre, battery and G-force right. Driving modes are
 * along the top and climate along the bottom, so that a tap for one cannot land on the other. Not final only for the test.
 */
class DashboardPage implements Page {
    /** Electric side only. */
    private static final double MAX_MOTOR=85,MAX_BACK=45;
    /** Brake pressure in bar for a full bar; an ordinary firm stop. */
    private static final double MAX_BRAKE=60;
    /** Full scale of the bars; larger readings fill the bar and the figure stays exact. */
    private static final double MAX_RPM=7000,MAX_G=1;static final double RED_RPM=6000;
    /** From here a temperature is a warning. */
    static final double[] HOT={120,110,115};static final String[] HOT_KEYS={"oil.c","coolant.c","gearbox.c"},HOT_NAMES={"Engine oil","Coolant","Gearbox"};
    private static final int SEGMENTS=22,RPM_SEGMENTS=20,TRAIL=20;
    private static final float LEFT_IN=26,LEFT_OUT=262,RIGHT_IN=1298;static final float MIDDLE=780;
    private static final float G_X=144,G_Y=390,G_RADIUS=78;
    private static final float[] LEFT_LINE={357.7f,0,284,102,284,528,356.2f,628},RIGHT_LINE={1202.3f,0,1276,102,1276,528,1203.8f,628},
        LEFT_INNER={368.8f,0,293,105,293,525,367.4f,628},RIGHT_INNER={1191.2f,0,1267,105,1267,525,1192.6f,628};
    /** Corner cut off the picture, with the slope of the line beside it. */
    private static final float CUT_X=26,CUT_Y=36;
    private final float[] trailX=new float[TRAIL],trailY=new float[TRAIL];private int trailNext,trailCount;

    /** Climate buttons as x, y, width, height: driver in the left panel, passenger in the right one, AUTO, AC, recirculation and Theme.now.flat between them. */
    static final float[][] CELLS={{106,576,77,48},{106,528,156,46},{185,576,77,48},{26,528,72,96},
        {1298,576,77,48},{1298,528,156,46},{1377,576,77,48},{1462,528,72,96},{454,580,62,44},{372,580,80,44},{792,580,108,44},{902,580,88,44},{588,580,62,44},{992,580,196,44},{682,580,68,44},{518,580,68,44}};
    /** The same buttons beside the large picture; those without a place there have no width. */
    private static final float[] AWAY={-9000,-9000,0,0};
    static final float[][] LARGE={{14,508,102,72},{14,446,102,62},{14,374,102,72},{14,594,102,92},{1444,508,102,72},{1444,446,102,62},{1444,374,102,72},{1444,594,102,92},{14,171,102,50},{14,119,102,50},AWAY,AWAY,{14,275,102,50},AWAY,{14,14,102,56},{14,223,102,50}};
    /** Mode row at the top: profile left, hybrid mode right, engine speed in the space that is left. */
    private static final float ROW_LEFT=374,ROW_RIGHT=1186,ROW_Y=8,ROW_HEIGHT=44,GROUP=232,GAP=2;
    private static final int NONE=0,PROFILE=1,HYBRID=2,MAX_OPTIONS=9;
    private static final long PANEL_NS=5000000000L,MESSAGE_NS=2500000000L;
    /** Taps count this far outside the drawn button, because the buttons are small. */
    static final float REACH=4,NEAR=14;
    private static final int MINUS=0,DEGREES=1,PLUS=2,SEAT=3,PASSENGER=4,AIR=8,AUTO=9,POWER=10,MAPS=11,OFF_BUTTON=12,PHONE=13,SIZE=14,RECIRCULATION=15;
    private final ClimateControl.State fixed;private final ModeControl.State fixedModes;

    /** map: something other than the figures is in the centre; phone: it is the full Android Auto screen. */
    private boolean map,phone;
    /** Which chooser was opened, when it was last touched, and since when the map has been wanted. */
    private volatile int panel;private volatile long touched,mapSince;

    DashboardPage(){this(null,null,null,Layout.saved());}
    /** Preview only: draws this climate state. */
    DashboardPage(ClimateControl.State fixed){this(fixed,null);}
    /** Preview only: draws these climate and mode states. */
    DashboardPage(ClimateControl.State fixed,ModeControl.State fixedModes){this(fixed,fixedModes,MusicControl.State.EMPTY,new Layout());}
    DashboardPage(ClimateControl.State fixed,ModeControl.State fixedModes,MusicControl.State fixedMusic,Layout layout){this.fixed=fixed;this.fixedModes=fixedModes;this.fixedMusic=fixedMusic;this.layout=layout;follow();}
    private final Layout layout;private final MusicControl.State fixedMusic;
    private MusicControl.State music(){return fixedMusic==null?MusicControl.snapshot():fixedMusic;}
    private void follow(){map=layout.centre!=Layout.FIGURES;phone=layout.centre==Layout.PHONE;}
    private void centre(int next){if(next!=layout.centre)mapSince=nanos();layout.centre(next);follow();}
    /** The large picture: only climate and seats stay beside it. */
    boolean wide(){return map&&layout.wide;}
    private float[][] cells(){return wide()?LARGE:CELLS;}
    boolean musicShown(){return !wide()&&layout.shows(Layout.MUSIC);}
    /** Address and place (x, y, size) of the covers to lie over the page; the same song can be on both sides. */
    String cover(){return musicShown()?music().track.cover:"";}
    String song(){MusicControl.Track t=music().track;return t.title+"\n"+t.artist;}
    boolean coverLeft(){return !wide()&&layout.left==Layout.MUSIC;}
    boolean coverRight(){return !wide()&&layout.right==Layout.MUSIC;}
    static final float COVER_X=56,COVER_Y=50,COVER=176,RIGHT_SIDE=1272;
    /** A swipe over a side shows its next block. Over the centre it does the same, except in Android Auto, where swipes are for the phone. */
    boolean swipe(float x,float y,int step){
        if(wide()||panel(modes())!=NONE)return false;
        if(x<284)layout.side(true,step);
        else if(x>=1276)layout.side(false,step);
        else if(phone)return false;
        else centre(Layout.turn(layout.centre,step,Layout.CENTRES));
        return true;
    }
    /** False while something else needs the map's place: the map widget lies on top of the page. */
    boolean mapSelected(){return map&&!phone&&free();}
    boolean phoneSelected(){return map&&phone&&free();}
    private boolean free(){return wide()||panel(modes())==NONE;} // The large view has its list beside the picture.

    long nanos(){return System.nanoTime();}
    /** The one place that asks for another driving mode. */
    void choose(boolean profile,int id){if(profile)ModeControl.tapProfile(id);else ModeControl.tapHybrid(id);}
    private ModeControl.State modes(){return fixedModes==null?ModeControl.snapshot():fixedModes;}
    /** The open chooser; it closes by itself after a while and when its group disappears. */
    private int panel(ModeControl.State modes){
        int open=panel;if(open==NONE)return NONE;
        return nanos()-touched>=PANEL_NS||group(modes,open).options.isEmpty()?NONE:open;
    }
    private void open(int which){touched=nanos();panel=which;}
    private void close(){panel=NONE;mapSince=nanos();}
    private static ModeControl.Group group(ModeControl.State modes,int which){return which==PROFILE?modes.profile:modes.hybrid;}
    /** Up to two hybrid modes have their own buttons; everything else is one button that opens a chooser. */
    static boolean direct(int which,int count){return which==HYBRID&&count<=2;}
    /** Button i of a group in the top row. */
    static float[] modeCell(int which,int count,int i){
        float x=which==PROFILE?ROW_LEFT:ROW_RIGHT-GROUP;if(!direct(which,count))return new float[]{x,ROW_Y,GROUP,ROW_HEIGHT};
        float width=(GROUP-GAP*(count-1))/count;return new float[]{x+i*(width+GAP),ROW_Y,width,ROW_HEIGHT};
    }
    /** The large view: one button for the profile and one for the hybrid mode, opposite AUTO, AC and OFF. */
    static float[] largeMode(int which){return new float[]{1444,which==PROFILE?119:223,102,102};}
    /** Option i of the list that takes the place of the right column. */
    static float[] largeOption(int count,int i){float height=Math.min(66,(544f-2*(count-1))/count);return new float[]{1444,142+i*(height+2),102,height};}
    /** Option i in the chooser: large, in the middle of the centre. */
    static float[] optionCell(int count,int i){
        int columns=count==4?2:Math.min(3,count),rows=(count+columns-1)/columns;float gap=20,height=92;
        float width=Math.min(270,(ROW_RIGHT-ROW_LEFT-gap*(columns-1))/columns);if(columns==2)width=340;
        int inRow=Math.min(columns,count-i/columns*columns);
        return new float[]{MIDDLE-(inRow*width+(inRow-1)*gap)/2+i%columns*(width+gap),340-(rows*height+(rows-1)*gap)/2+i/columns*(height+gap),width,height};
    }
    private static boolean hit(float[] c,float x,float y){return x>=c[0]-REACH&&x<c[0]+c[2]+REACH&&y>=c[1]-REACH&&y<c[1]+c[3]+REACH;}
    /** The button under the finger, or the closest one just beside it. */
    private int nearest(float x,float y){
        int best=-1;float distance=NEAR;
        for(int i=0;i<CELLS.length;i++){
            if(i==SIZE&&!map)continue;
            float[] c=cells()[i];float d=Math.max(Math.max(c[0]-x,x-c[0]-c[2]),Math.max(c[1]-y,y-c[1]-c[3]));
            if(d<distance){distance=d;best=i;}
        }
        return best;
    }
    private void pick(int which,ModeControl.Group group,ModeControl.Option option){
        if(option.id!=group.active||group.pending!=-1)choose(which==PROFILE,option.id);
    }
    /** While a chooser is open every tap belongs to it, so a tap to close it cannot change anything else. */
    private void tapPanel(int which,ModeControl.Group group,float x,float y){
        int count=Math.min(MAX_OPTIONS,group.options.size());
        for(int i=0;i<count;i++)if(hit(wide()?largeOption(count,i):optionCell(count,i),x,y)){
            ModeControl.Option option=group.options.get(i);if(!option.selectable){touched=nanos();return;}
            pick(which,group,option);break;
        }
        close();
    }
    private boolean tapMode(int which,ModeControl.Group group,float x,float y){
        int count=group.options.size();if(count==0)return false;
        if(!direct(which,count)){if(!hit(modeCell(which,count,0),x,y))return false;open(which);return true;}
        for(int i=0;i<count;i++)if(hit(modeCell(which,count,i),x,y)){
            if(!group.options.get(i).selectable)return false;
            pick(which,group,group.options.get(i));return true;
        }
        return false;
    }
    public boolean tap(float x,float y){
        ModeControl.State modes=modes();int open=panel(modes);
        if(open!=NONE){tapPanel(open,group(modes,open),x,y);return true;}
        if(wide()){
            for(int which=PROFILE;which<=HYBRID;which++)if(!group(modes,which).options.isEmpty()&&hit(largeMode(which),x,y)){open(which);return true;}
            return tapButton(x,y);
        }
        if(tapMode(PROFILE,modes.profile,x,y)||tapMode(HYBRID,modes.hybrid,x,y))return true;
        return tapMusic(x,y)||tapButton(x,y);
    }
    private boolean tapButton(float x,float y){
        int i=nearest(x,y);
        if(i>=0){
            if(i==AIR)ClimateControl.tapAc();
            else if(i==AUTO)ClimateControl.tapAuto();
            else if(i==OFF_BUTTON)ClimateControl.tapPower();
            else if(i==RECIRCULATION)ClimateControl.tapRecirculation();
            else if(i==SIZE){panel=NONE;layout.wide(!layout.wide);mapSince=nanos();}
            else if(i>=POWER)centre(i==POWER?Layout.FIGURES:i==PHONE?Layout.PHONE:Layout.MAPS);
            else {
                boolean driver=i<PASSENGER;int part=i%PASSENGER;
                if(part==DEGREES)part=(wide()?y>=LARGE[i][1]+LARGE[i][3]/2:x<CELLS[i][0]+CELLS[i][2]/2)?MINUS:PLUS; // The figure belongs to the buttons beside it.
                if(part==SEAT)ClimateControl.tapSeat(driver);else ClimateControl.tapTemperature(driver,part==PLUS);
            }
            return true;
        }
        return false;
    }

    public void draw(Painter p,Readings r){
        follow();vacant=r.has("belt.passenger")&&r.get("belt.passenger")==0;
        Style.background(p);
        if(wide()){
            if(Look.now.round){Style.card(p,4,4,122,692);Style.card(p,1434,4,122,692);}else if(!Look.now.bare){p.rect(0,0,130,Painter.HEIGHT,Theme.now.panel);p.rect(1430,0,130,Painter.HEIGHT,Theme.now.panel);}noMap(p);
            ModeControl.State modes=modes();int open=panel(modes);ClimateControl.State climate=fixed==null?ClimateControl.snapshot():fixed;
            side(p,0,climate);switches(p,climate);size(p);
            if(open==NONE){
                side(p,PASSENGER,climate);
                largeMode(p,PROFILE,T.t("PROFILE"),modes.profile,!modes.hybrid.options.isEmpty());largeMode(p,HYBRID,T.t("DRIVE"),modes.hybrid,!modes.profile.options.isEmpty());
            }else{
                ModeControl.Group group=group(modes,open);int count=Math.min(MAX_OPTIONS,group.options.size());
                caps(p,T.t(open==PROFILE?"PROFILE":"DRIVE"),1495,118,16,Theme.now.muted);
                for(int i=0;i<count;i++)option(p,largeOption(count,i),group,group.options.get(i),19,Theme.now.panel,i==0,i==count-1);
            }
            caps(p,r.clock,1495,28,24,Style.quiet());caps(p,r.has("soc.pct")?r.text("soc.pct",0)+"%":NONE_TEXT,1495,58,24,Theme.now.electric);return;
        }
        ModeControl.State modes=modes();int open=panel(modes);
        if(Look.now.bare){zen(p,r,modes,open);return;}
        frame(p);p.text(r.clock,LEFT_IN,18,24,Painter.LEFT,Theme.now.muted);
        p.text(r.has("outside.c")?unit(r,"outside.c",0," °C"):NONE_TEXT+" °C",LEFT_OUT,18,24,Painter.RIGHT,Theme.now.muted);
        if(layout.right!=Layout.EMPTY)p.text(T.t(NAMES[layout.right]),RIGHT_IN,18,24,Painter.LEFT,Theme.now.muted);
        block(p,r,layout.left,0);block(p,r,layout.right,RIGHT_SIDE);dots(p,layout.left,10);dots(p,layout.right,1550);
        if(Look.now.slanted){p.rect(LEFT_IN,500,LEFT_OUT-LEFT_IN,2,Theme.now.divider);p.rect(RIGHT_IN,500,LEFT_OUT-LEFT_IN,2,Theme.now.divider);}engineSpeed(p,r,modes);mode(p,PROFILE,T.t("PROFILE"),modes.profile,open);mode(p,HYBRID,T.t("DRIVE MODE"),modes.hybrid,open);
        if(open!=NONE)chooser(p,open==PROFILE?T.t("Driving profile"):T.t("Drive mode"),group(modes,open));
        else if(map)noMap(p);
        else{if(Look.now.slanted){p.line(LEFT_INNER,1.5f,Theme.now.innerLine);p.line(RIGHT_INNER,1.5f,Theme.now.innerLine);}pedals(p,r);centre(p,r);energy(p,r);if(!layout.shows(Layout.TRIP))trip(p,r);}
        climate(p,fixed==null?ClimateControl.snapshot():fixed);view(p);
    }

    private void zen(Painter p,Readings r,ModeControl.State modes,int open){
        // In the centre a warning has its own place; the picture and a chooser need all of that.
        String warning=map||open!=NONE?Zen.warning(r,1):"";
        if(warning.isEmpty())p.text(r.clock,LEFT_IN,18,24,Painter.LEFT,Theme.now.muted);else p.text(warning,LEFT_IN,18,24,Painter.LEFT,Theme.now.warning);
        for(int s=0;s<2;s++){
            int which=s==0?layout.left:layout.right;float at=s*RIGHT_SIDE;
            if(which==Layout.DRIVE)Zen.drive(p,r,at);else if(which==Layout.BATTERY)Zen.battery(p,r,at);else if(which==Layout.ENGINE)Zen.engine(p,r,at);else if(which==Layout.TRIP)Zen.trip(p,r,at);else if(which==Layout.MUSIC)musicBlock(p,at);
        }
        if(open!=NONE)chooser(p,open==PROFILE?T.t("Driving profile"):T.t("Drive mode"),group(modes,open));else if(map)noMap(p);else Zen.centre(p,r);
        mode(p,PROFILE,T.t("PROFILE"),modes.profile,open);mode(p,HYBRID,T.t("DRIVE MODE"),modes.hybrid,open);
        climate(p,fixed==null?ClimateControl.snapshot():fixed);view(p);
    }
    private static void frame(Painter p){
        if(Look.now.round){Style.card(p,4,6,276,622);Style.card(p,1280,6,276,622);return;}
        p.rect(0,0,284,630,Theme.now.panel);p.rect(1276,0,284,630,Theme.now.panel);
        if(Look.now.slanted)line(p);
    }
    /** The line of the slanted frame, with the slanted ends of the side panels behind it. */
    private static void line(Painter p){
        p.quad(284,0,357.7f,0,284,102,284,102,Theme.now.panel);p.quad(284,528,357.7f,630,284,630,284,630,Theme.now.panel);
        p.quad(1276,0,1202.3f,0,1276,102,1276,102,Theme.now.panel);p.quad(1276,528,1202.3f,630,1276,630,1276,630,Theme.now.panel);
        p.line(LEFT_LINE,3.5f,Theme.now.line);p.line(RIGHT_LINE,3.5f,Theme.now.line);
    }

    /** Drawn over the map or Android Auto: the unit shows that picture behind a hole in this page, so these corners hide it. */
    static void corners(Painter p,float x,float y,float width,float height){
        if(!Look.now.slanted){Style.roundCorners(p,x,y,width,height,22,Theme.now.background);return;}
        float right=x+width,end=y+height;int c=Theme.now.background;
        p.quad(x-1,y-1,x+CUT_X,y-1,x-1,y+CUT_Y,x-1,y+CUT_Y,c);p.quad(right+1,y-1,right-CUT_X,y-1,right+1,y+CUT_Y,right+1,y+CUT_Y,c);
        p.quad(x-1,end+1,x+CUT_X,end+1,x-1,end-CUT_Y,x-1,end-CUT_Y,c);p.quad(right+1,end+1,right-CUT_X,end+1,right+1,end-CUT_Y,right+1,end-CUT_Y,c);
        line(p); // It runs through the corners that were just covered.
    }
    /** Heavy text whose capitals and figures are centred on this height. */
    private static void caps(Painter p,String text,float x,float middle,float size,int color){Style.strong(p,Look.say(text),x,middle-size*.4f,size,Painter.CENTER,color);}
    private static final String[] NAMES={"Driving","Battery","Trip","Music","","Engine"};
    /** Which of the blocks is shown, at the outer edge. */
    private static void dots(Painter p,int chosen,float x){for(int i=0;i<Layout.BLOCKS;i++)p.disc(x,320+i*18,i==Layout.place(chosen)?4.5f:3,i==Layout.place(chosen)?Theme.now.accent:Theme.now.dim);}
    /** Every block fits in either side; at is the distance of that side from the left one. */
    private void block(Painter p,Readings r,int which,float at){
        if(which==Layout.DRIVE)drive(p,r,at);else if(which==Layout.BATTERY)battery(p,r,at);else if(which==Layout.ENGINE)engine(p,r,at);else if(which==Layout.TRIP)tripBlock(p,r,at);else if(which==Layout.MUSIC)musicBlock(p,at);
    }
    private static void big(Painter p,Readings r,String key,int decimals,String unit,float at,float size){
        boolean known=r.has(key);Style.figure(p,known?r.text(key,decimals):NONE_TEXT,at+LEFT_IN,146-size*.787f,size,Painter.LEFT,known?Theme.now.text:Theme.now.muted);p.text(unit,at+LEFT_IN,170,25,Painter.LEFT,Theme.now.muted);
    }
    /** Every value has its own fixed place; without data it shows a dash, so nothing moves. */
    private void drive(Painter p,Readings r,float at){
        big(p,r,"speed.kmh",0,"km/h",at,118);boolean gear=r.has("gear");
        p.text(T.t("Gear"),at+212,170,25,Painter.RIGHT,Theme.now.muted);Style.figure(p,gear?r.text("gear",0):NONE_TEXT,at+LEFT_OUT,157,48,Painter.RIGHT,gear?Theme.now.accentText:Theme.now.muted);
        plain(p,T.t("Range"),value(r,"range.total.km",0," km"),at,TOP-8);
        force(p,r,at,17);
    }
    /** What the petrol engine and its fluids do; the engine speed is at the top of the screen. */
    private static void engine(Painter p,Readings r,float at){
        boolean known=r.has(HOT_KEYS[0]);double oil=r.get(HOT_KEYS[0]);
        Style.figure(p,known?r.text(HOT_KEYS[0],0):NONE_TEXT,at+LEFT_IN,146-110*.787f,110,Painter.LEFT,!known?Theme.now.muted:oil>=HOT[0]?Theme.now.warning:Theme.now.text);
        p.text("°C",at+LEFT_OUT,119,34,Painter.RIGHT,Theme.now.muted);p.text(T.t(HOT_NAMES[0]),at+LEFT_IN,170,25,Painter.LEFT,Theme.now.muted);
        Style.bar(p,at+LEFT_IN,206,LEFT_OUT-LEFT_IN,5,known?oil/150:0,oil>=HOT[0]?Theme.now.warning:Theme.now.gauge);
        temperature(p,r,1,at,TOP+ROW/2,130);
        temperature(p,r,2,at,TOP+ROW*1.5f,140);
        plain(p,T.t("On petrol"),value(r,"range.petrol.km",0," km"),at,TOP+3*ROW);
        plain(p,T.t("In the tank"),value(r,"fuel.l",0," l"),at,TOP+4*ROW);
    }
    private static void tripBlock(Painter p,Readings r,float at){
        big(p,r,"trip.distance.km",r.get("trip.distance.km")>=99.95?0:1,T.t("km this trip"),at,88);
        double far=r.get("trip.distance.km"),kwh=r.get("trip.used.kwh"),litres=r.get("trip.fuel.l");boolean average=far>=.5;
        double ms=r.get("trip.elapsed.ms");
        plain(p,T.t("Time"),ms>=0?clock(ms):NONE_TEXT,at,TOP);
        plain(p,T.t("row.electric","Electric"),value(r,"trip.used.kwh",2," kWh"),at,TOP+ROW);
        plain(p,T.t("Petrol"),value(r,"trip.fuel.l",2," l"),at,TOP+2*ROW);
        plain(p,"kWh/100 km",average&&!Double.isNaN(kwh)?one(kwh/far*100):NONE_TEXT,at,TOP+3*ROW);
        plain(p,"l/100 km",average&&!Double.isNaN(litres)?one(litres/far*100):NONE_TEXT,at,TOP+4*ROW);
        if(Prices.saved().set())plain(p,T.t("Cost"),Prices.euros(Prices.saved().cost(kwh,litres)),at,TOP+5*ROW);
    }
    /** Hours and minutes, as on a clock. */
    static String clock(double ms){long m=(long)(ms/60000);return m/60+":"+(m%60<10?"0":"")+m%60;}
    private static String one(double value){return String.format(java.util.Locale.ROOT,"%.1f",value);}
    /** Previous, play and next, relative to the side. */
    static final float[][] KEYS={{26,360,78,58},{106,360,76,58},{184,360,78,58}};
    private void musicBlock(Painter p,float at){
        MusicControl.State s=music();MusicControl.Track t=s.track;float x=at+COVER_X,middle=at+144,width=LEFT_OUT-LEFT_IN;
        // The cover widget covers this square; without a cover the note stays.
        if(!Look.now.slanted)Style.round(p,x,COVER_Y,COVER,COVER,Style.CORNER,Theme.now.well);else p.rect(x,COVER_Y,COVER,COVER,Theme.now.well);p.disc(middle-22,168,15,Theme.now.dim);p.disc(middle+30,157,15,Theme.now.dim);
        p.line(new float[]{middle-10,168,middle-10,104,middle+42,93,middle+42,157},6,Theme.now.dim);
        String title=s.source.isEmpty()?T.t("Nothing is playing"):t.title.isEmpty()?s.source:t.title;
        Style.strong(p,SongText.heavyCut(title,width,25),middle,240,25,Painter.CENTER,s.source.isEmpty()?Theme.now.muted:Theme.now.text);
        if(!t.artist.isEmpty())p.text(SongText.plainCut(t.artist,width,22),middle,273,22,Painter.CENTER,Theme.now.muted);
        if(s.progress()&&!Look.now.bare){
            Style.bar(p,at+LEFT_IN,314,width,4,s.elapsed/(double)s.total,Theme.now.accent);
            p.text(SongText.time(s.elapsed),at+LEFT_IN,325,20,Painter.LEFT,Theme.now.muted);p.text(SongText.time(s.total),at+LEFT_OUT,325,20,Painter.RIGHT,Theme.now.muted);
        }
        for(int i=0;i<3;i++){
            boolean on=i==0?s.previous:i==1?s.toggle:s.next;float[] c=KEYS[i];float cx=at+c[0]+c[2]/2,cy=c[1]+c[3]/2;int ink=!on?Theme.now.dim:i==1?Theme.now.accent:Style.quiet();
            Style.block(p,new float[]{at+c[0],c[1],c[2],c[3]},on?Theme.now.button:Theme.now.flat,Theme.now.panel,i==0,i==2);
            if(i==1){if(s.play==MusicControl.PLAYING){p.rect(cx-12,cy-14,8,28,ink);p.rect(cx+4,cy-14,8,28,ink);}else p.quad(cx-10,cy-16,cx+15,cy,cx+15,cy,cx-10,cy+16,ink);}
            else{int d=i==0?-1:1;p.quad(cx-12*d,cy-13,cx+9*d,cy,cx+9*d,cy,cx-12*d,cy+13,ink);p.rect(d>0?cx+10:cx-14,cy-13,4,26,ink);}
        }
        if(!s.source.isEmpty()&&!t.title.isEmpty()&&!Look.now.bare)p.text(SongText.plainCut(s.source,width,20),middle,438,20,Painter.CENTER,Theme.now.muted);
    }
    private boolean tapMusic(float x,float y){
        boolean driver=x<284;if(!driver&&x<1276||(driver?layout.left:layout.right)!=Layout.MUSIC)return false;
        float at=x-(driver?0:RIGHT_SIDE);
        for(int i=0;i<3;i++)if(hit(KEYS[i],at,y)){key(i);return true;}
        return false;
    }
    /** The one place that asks the player for something. */
    void key(int i){if(i==1)MusicControl.tapPlay();else MusicControl.tapSkip(i==2);}
    private static final String NONE_TEXT="-";
    private static final float ROW=42,TOP=224;
    private static String value(Readings r,String key,int decimals,String unit){return r.has(key)?unit(r,key,decimals,unit):NONE_TEXT;}
    private static void plain(Painter p,String label,String value,float at,float y){
        p.text(label,at+LEFT_IN,y+3,25,Painter.LEFT,Theme.now.muted);p.heavy(value,at+LEFT_OUT,y+2,26,Painter.RIGHT,value.equals(NONE_TEXT)?Theme.now.muted:Theme.now.text);
    }

    private static void temperature(Painter p,Readings r,int which,float at,float y,double full){
        String key=HOT_KEYS[which],label=T.t(HOT_NAMES[which]);double value=r.get(key);
        p.text(label,at+LEFT_IN,y+3,25,Painter.LEFT,Theme.now.muted);
        p.heavy(value(r,key,0," °C"),at+LEFT_OUT,y+2,26,Painter.RIGHT,r.has(key)?Theme.now.text:Theme.now.muted);
        Style.bar(p,at+LEFT_IN,y+33,LEFT_OUT-LEFT_IN,3,r.has(key)?value/full:0,value>=HOT[which]?Theme.now.warning:Theme.now.gauge);
    }

    private void battery(Painter p,Readings r,float at){
        float in=at+LEFT_IN,out=at+LEFT_OUT;boolean charge=r.has("soc.pct"),range=r.has("range.electric.km");
        big(p,r,"soc.pct",0,T.t("Charge"),at,r.get("soc.pct")>=99.5?88:110);p.text("%",out,119,34,Painter.RIGHT,Theme.now.muted);
        p.text(value(r,"range.electric.km",0," km"),out,170,25,Painter.RIGHT,range?Theme.now.electric:Theme.now.muted);
        Style.bar(p,in,206,out-in,5,charge?r.get("soc.pct")/100:0,Theme.now.electric);
        if(r.get("charge.kw")>0){charging(p,r,in,out);return;}
        plain(p,T.t("Energy"),value(r,"battery.kwh",1," kWh"),at,TOP+ROW/2);
        plain(p,T.t("Climate"),value(r,"climate.kw",1," kW"),at,TOP+ROW*1.5f);
        plain(p,T.t("12 V battery"),value(r,"volt.12",1," V"),at,TOP+ROW*2.5f);
        // The centre already shows the power, except while the map is there.
        if(!map)return;
        double kw=r.get("power.kw");boolean power=!Double.isNaN(kw);
        p.text(power?wording(kw):T.t("Power"),in,TOP+ROW*3.5f+3,25,Painter.LEFT,Theme.now.muted);p.heavy(power?figure(kw)+" kW":NONE_TEXT,out,TOP+ROW*3.5f+2,26,Painter.RIGHT,power?color(kw):Theme.now.muted);
    }

    /** Takes the place of the rows while the car stands at a charger. */
    private static void charging(Painter p,Readings r,float in,float out){
        p.text(T.t("Charging"),in,250,25,Painter.LEFT,Theme.now.muted);
        Style.figure(p,r.text("charge.kw",1),in,282,72,Painter.LEFT,Theme.now.recovery);p.text("kW",out,322,30,Painter.RIGHT,Theme.now.muted);
        double minutes=r.get("charge.minutes");if(!(minutes>=0))return;
        p.text(left(minutes),in,378,27,Painter.LEFT,Theme.now.text);
    }
    static String left(double minutes){long m=Math.round(minutes);return T.f("{0} left",m>=60?m/60+" h "+m%60+" min":m+" min");}
    private void force(Painter p,Readings r,float at,float down){
        float centre=at+G_X,middle=G_Y+down/2;
        double side=r.get("accel.lateral.g"),along=r.get("accel.longitudinal.g"),total=Math.sqrt(side*side+along*along);
        boolean known=!Double.isNaN(total);if(!known)trailCount=0;
        p.text(T.t("G-force"),at+LEFT_IN,258+down,24,Painter.LEFT,Theme.now.muted);
        p.text(known?String.format(java.util.Locale.ROOT,"%.2f g",total):NONE_TEXT,at+LEFT_OUT,255+down,27,Painter.RIGHT,known?Theme.now.text:Theme.now.muted);
        p.disc(centre,middle,G_RADIUS,Theme.now.well);
        p.arc(centre,middle,G_RADIUS,2,0,360,Theme.now.ring);p.arc(centre,middle,G_RADIUS/2,1.5f,0,360,Theme.now.grid);
        p.rect(centre-G_RADIUS,middle-.75f,2*G_RADIUS,1.5f,Theme.now.grid);p.rect(centre-.75f,middle-G_RADIUS,1.5f,2*G_RADIUS,Theme.now.grid);
        p.text("1 g",at+LEFT_OUT,middle-88,18,Painter.RIGHT,Theme.now.muted);
        if(!known)return;
        double scale=G_RADIUS/MAX_G/Math.max(1,total/MAX_G);
        float x=(float)(side*scale),y=middle-(float)(along*scale);
        int last=(trailNext+TRAIL-1)%TRAIL;
        if(trailCount==0||Math.abs(trailX[last]-x)+Math.abs(trailY[last]-y)>2){
            trailX[trailNext]=x;trailY[trailNext]=y;trailNext=(trailNext+1)%TRAIL;if(trailCount<TRAIL)trailCount++;
        }
        for(int i=1;i<trailCount;i++){
            int spot=(trailNext+TRAIL-1-i)%TRAIL,alpha=150*(TRAIL-i)/TRAIL;
            p.disc(centre+trailX[spot],trailY[spot],3.5f,alpha<<24|Theme.now.gauge&0xFFFFFF);
        }
        p.disc(centre+x,y,10,Theme.now.gauge);
    }

    /** The pressure to show. The sensor rests a few steps of 0.3 bar around zero, and one step would light a whole segment. */
    static double brake(double bar,double braking){
        // Light braking hardly builds pressure, for example while the motor recovers energy.
        if(braking==1)return bar>=MAX_BRAKE/SEGMENTS*2?bar:MAX_BRAKE/SEGMENTS*2;
        return bar<(braking==0?2:1)?0:bar;
    }
    /** Side bars fill from the bottom, as in a racing broadcast: brake on the left, throttle on the right. */
    private static void pedals(Painter p,Readings r){
        double brake=brake(r.get("brake.bar"),r.get("braking")),throttle=r.get("throttle.pct");
        pedal(p,Look.say(T.t("BRAKE")),brake/MAX_BRAKE,false,Theme.now.warning);pedal(p,Look.say(T.t("THROTTLE")),throttle/100,true,Theme.now.recovery);
    }
    private static void pedal(Painter p,String label,double part,boolean right,int color){
        if(Double.isNaN(part))return;
        if(!Look.now.slanted){
            float x=right?1245:307,height=(float)(413*Math.max(0,Math.min(1,part)));
            Style.piece(p,x,109,8,413,Theme.now.track);if(height>0)Style.piece(p,x,522-height,8,height,color);p.text(label,right?1235:325,503,20,right?Painter.RIGHT:Painter.LEFT,Theme.now.muted);return;
        }
        int lit=lit(Math.max(0,part),SEGMENTS);
        for(int i=0;i<SEGMENTS;i++){
            float y=508-i*19,top=302+(SEGMENTS-1-i)*.9f,bottom=top+.8f;int ink=i<lit?color:Theme.now.track;
            if(right)p.quad(1560-top,y,1206,y,1206,y+14,1560-bottom,y+14,ink);else p.quad(top,y,354,y,354,y+14,bottom,y+14,ink);
        }
        p.text(label,right?1196:364,503,20,right?Painter.RIGHT:Painter.LEFT,Theme.now.muted);
    }
    /**
     * Electric power from the middle: to the left what goes back into the battery, to the right what is used. The
     * figure is here only while the petrol engine runs: then it is an average of the trip computer.
     */
    private static void energy(Painter p,Readings r){
        double kw=r.get("power.kw"),part=part(kw);
        if(Double.isNaN(part))return;
        float half=230,y=376,middle=MIDDLE;
        float inset=Look.now.slanted?0:5,height=18-2*inset;
        Style.piece(p,middle-half,y+inset,2*half,height,Theme.now.track);
        if(part>0)p.rect(middle,y+inset,(float)(half*part),height,strong(part));else if(part<0)p.rect(middle+(float)(half*part),y+inset,(float)(-half*part),height,Theme.now.recovery);
        if(Look.now.round){
            p.disc(middle-half+5,y+9,2,Theme.now.muted);p.disc(middle+half-5,y+9,2,Theme.now.muted);p.rect(middle-1,y+2,2,14,Theme.now.muted);
            p.disc(middle+(float)(half*part),y+9,15,Theme.now.background);p.disc(middle+(float)(half*part),y+9,11,Theme.now.text);
        }else{
        // Quiet marks for both ends and for zero; the white one is where the value is now.
        p.rect(middle-half-3,y-6,3,30,Theme.now.muted);p.rect(middle+half,y-6,3,30,Theme.now.muted);
        p.rect(middle-1,y,2,24,Theme.now.muted);
        p.rect(middle+(float)(half*part)-3,y-7,6,32,Theme.now.text);
        }
        p.text("0",middle,y+26,18,Painter.CENTER,Theme.now.muted);
        p.text(Look.say(T.t("RECOVERY")),middle-half,y-32,22,Painter.LEFT,part<0?Theme.now.recovery:Theme.now.muted);p.text(Look.say(T.t("POWER")),middle+half,y-32,22,Painter.RIGHT,part>0?Theme.now.electric:Theme.now.muted);
        if(!r.has("power.kw"))p.heavy(figure(kw)+" kW",middle,y-36,26,Painter.CENTER,part<0?Theme.now.recovery:Theme.now.text);
    }

    /** The power as a part of what the motor can do, from -1 to 1. */
    static double part(double kw){return Math.max(-1,Math.min(1,kw>0?kw/MAX_MOTOR:kw/MAX_BACK));}
    static int strong(double part){return part>.85?Theme.now.warning:Theme.now.electric;}

    /** Bar between the mode buttons, wider where a group is absent. The figure is below it unless the centre shows it. */
    private void engineSpeed(Painter p,Readings r,ModeControl.State modes){
        double rpm=r.get("rpm");if(Double.isNaN(rpm))return;
        float left=modes.profile.options.isEmpty()?402:ROW_LEFT+GROUP+30,right=modes.hybrid.options.isEmpty()?1162:ROW_RIGHT-GROUP-30,step=(right-left)/RPM_SEGMENTS;
        boolean figure=map||r.has("power.kw");float top=figure?10:16,bottom=figure?28:44,lean=(bottom-top)/3;int lit=lit(rpm/MAX_RPM,RPM_SEGMENTS);
        if(!Look.now.slanted){
            float y=figure?17:27,width=right-left-4,high=(float)(width*(1-RED_RPM/MAX_RPM));Style.piece(p,left,y,width-high-(Look.now.round?4:0),8,Theme.now.track);Style.piece(p,left+width-high,y,high,8,Theme.now.warningTrack);
            Style.piece(p,left,y,(float)(width*Math.max(0,Math.min(1,rpm/MAX_RPM))),8,rpm>RED_RPM?Theme.now.warning:rpm>RED_RPM-1100?Theme.now.pending:Theme.now.gauge);
        }else for(int i=0;i<RPM_SEGMENTS;i++){
            float x=left+i*step;double at=(i+1)*MAX_RPM/RPM_SEGMENTS;
            boolean high=at>RED_RPM,near=at>RED_RPM-1100;
            p.quad(x+lean,top,x+step-4+lean,top,x+step-4,bottom,x,bottom,i<lit?high?Theme.now.warning:near?Theme.now.pending:Theme.now.gauge:high?Theme.now.warningTrack:near?Theme.now.cautionTrack:Theme.now.track); // The end of the scale is always visible.
        }
        if(figure)p.text(unit(r,"rpm",0," rpm"),(left+right)/2,31,22,Painter.CENTER,Theme.now.text);
    }

    private static ModeControl.Option option(ModeControl.Group group,int id){
        if(id!=-1)for(int i=0;i<group.options.size();i++)if(group.options.get(i).id==id)return group.options.get(i);
        return null;
    }
    private static void mode(Painter p,int which,String title,ModeControl.Group group,int open){
        int count=group.options.size();if(count==0)return;
        if(direct(which,count)){for(int i=0;i<count;i++)option(p,modeCell(which,count,i),group,group.options.get(i),22,Theme.now.background,i==0,i==count-1);return;}
        ModeControl.Option waiting=option(group,group.pending),shown=waiting==null?option(group,group.active):waiting;
        float[] c=modeCell(which,count,0);float y=c[1]+(open==which?25:19),turn=open==which?-7:7,x=c[0]+c[2]-26;
        int ink=waiting!=null?Theme.now.pending:Look.now.bare?Theme.now.muted:shown!=null?Theme.now.accentText:Theme.now.text;
        Style.block(p,c,Theme.now.button,Theme.now.background,true,true);label(p,shown==null?title:shown.name,c[0]+(c[2]-32)/2,c[1],c[3],c[2]-60,22,ink);
        p.line(new float[]{x-8,y,x,y+turn,x+8,y},3.5f,ink);mark(p,c,waiting!=null,shown!=null&&!Look.now.bare);
    }
    /** Small title with the active name below it; joined when both groups are there. */
    private static void largeMode(Painter p,int which,String title,ModeControl.Group group,boolean both){
        if(group.options.isEmpty())return;
        ModeControl.Option waiting=option(group,group.pending),shown=waiting==null?option(group,group.active):waiting;float[] c=largeMode(which);
        Style.block(p,c,Theme.now.button,Theme.now.panel,which==PROFILE||!both,which==HYBRID||!both);caps(p,title,c[0]+51,c[1]+24,14,Theme.now.muted);
        label(p,shown==null?"-":shown.name,c[0]+51,c[1]+30,c[3]-32,c[2]-14,20,waiting!=null?Theme.now.pending:shown!=null?Theme.now.accentText:Theme.now.text);
    }
    /** Active: copper with a full line. Requested: yellow with a broken line. Not possible now: dim and flat. */
    private static void option(Painter p,float[] c,ModeControl.Group group,ModeControl.Option option,float size,int behind,boolean first,boolean last){
        boolean waiting=option.id==group.pending,active=option.id==group.active;
        boolean full=active&&!waiting&&Style.filled();Style.block(p,c,full?Theme.now.accent:option.selectable?Theme.now.button:Theme.now.flat,behind,first,last);
        label(p,option.name,c[0]+c[2]/2,c[1],c[3],c[2]-16,size,waiting?Theme.now.pending:active?Style.chosen():option.selectable?Style.quiet():Theme.now.dim);
        if(!full)mark(p,c,waiting,active);
    }
    private static void label(Painter p,String name,float x,float y,float height,float width,float size,int color){
        name=Look.say(name);float fitting=Style.fitSize(name,width,size,size>20?20:14);caps(p,Style.fit(name,width,fitting),x,y+height/2-1,fitting,color);
    }
    /** Short line under the text. */
    private static void mark(Painter p,float[] c,boolean waiting,boolean active){
        float x=c[0]+14,y=c[1]+c[3]-(c[3]>60?16:8),width=c[2]-28;
        if(waiting)for(int i=0;i<4;i++)p.rect(x+i*width/4,y,width/4-6,3,Theme.now.pending);else if(active&&Look.now.bare)p.disc(c[0]+c[2]/2,y+2,2.5f,Theme.now.accent);else if(active&&!Look.now.round)p.rect(x,y,width,3,Theme.now.accent);
    }
    private static void chooser(Painter p,String title,ModeControl.Group group){
        int count=Math.min(MAX_OPTIONS,group.options.size());
        Style.card(p,AutoMap.X,AutoMap.Y,AutoMap.WIDTH,AutoMap.HEIGHT);if(Look.now.slanted)p.rect(AutoMap.X,AutoMap.Y,AutoMap.WIDTH,3,Theme.now.accent);
        p.text(title,MIDDLE,optionCell(count,0)[1]-64,30,Painter.CENTER,Theme.now.muted);
        for(int i=0;i<count;i++)option(p,optionCell(count,i),group,group.options.get(i),34,Theme.now.panel,true,true);
    }

    /** The map widget covers this. The advice waits a moment, because the map needs a second to come back. */
    private void noMap(Painter p){
        if(!phone&&AutoMap.available())return;
        if(!wide())Style.card(p,AutoMap.X,AutoMap.Y,AutoMap.WIDTH,AutoMap.HEIGHT);
        if(nanos()-mapSince<MESSAGE_NS)return;
        if(phone) {
            p.text(T.t("No Android Auto picture"),MIDDLE,240,40,Painter.CENTER,Theme.now.text);
            p.text(T.t("Connect your phone and open Android Auto once in the normal way"),MIDDLE,296,26,Painter.CENTER,Theme.now.muted);
            return;
        }
        p.text(T.t("No map yet"),MIDDLE,240,40,Painter.CENTER,Theme.now.text);
        p.text(T.t("Start navigation in Android Auto, and in HMI+ set"),MIDDLE,296,26,Painter.CENTER,Theme.now.muted);
        p.text(T.t("Navigation & maps, Navigation tile to Android Auto"),MIDDLE,330,26,Painter.CENTER,Theme.now.muted);
    }

    /** One main figure: the power, or the engine speed when the car sends no power, or what drives the car when the engine is off. */
    private static void centre(Painter p,Readings r){
        double kw=r.get("power.kw"),rpm=r.get("rpm"),engine=r.get("flow.engine"),motor=r.get("flow.motor");boolean power=!Double.isNaN(kw),word=!power&&!(rpm>=1);
        float y=word?175:160; // The word stands alone, so it is in the middle.
        if(Look.now.slanted)for(int i=0;i<3;i++){
            int shade=(i==0?0xFF:i==1?0x90:0x40)<<24|Theme.now.accent&0xFFFFFF;float d=i*26;
            p.line(new float[]{450-d,y,420-d,y+60,450-d,y+120},7,shade);p.line(new float[]{1110+d,y,1140+d,y+60,1110+d,y+120},7,shade);
        }
        if(word){
            if(Double.isNaN(engine)&&Double.isNaN(motor))return;
            Style.figure(p,Look.say(T.t(engine==1?"PETROL":motor==1?"ELECTRIC":"READY")),MIDDLE,y+20,92,Painter.CENTER,engine==1?Theme.now.petrol:motor==1?Theme.now.electric:Theme.now.text);
            return;
        }
        p.text(power?wording(kw):T.t("Engine speed"),MIDDLE,96,30,Painter.CENTER,Theme.now.muted);
        Style.figure(p,power?figure(kw):r.text("rpm",0),MIDDLE,142,power?150:128,Painter.CENTER,power?color(kw):Theme.now.text);
        p.text(!power?"rpm":"kW",MIDDLE,power?292:276,28,Painter.CENTER,Theme.now.muted);
        source(p,T.t("PETROL"),MIDDLE-171,engine,Theme.now.petrol);source(p,T.t("ELECTRIC"),MIDDLE+1,motor,Theme.now.electric);
    }
    /** What drives the car now: lit when active, absent when the car does not say. */
    private static void source(Painter p,String label,float x,double state,int color){
        if(Double.isNaN(state))return;
        boolean left=x<MIDDLE;float[] c={x,444,170,44};Style.block(p,c,Theme.now.flat,Theme.now.background,left,!left);
        caps(p,label,x+85,464,20,state==1?color:Theme.now.dim);if(Look.now.round)p.disc(x+17,466,5,state==1?color:Theme.now.dim);else if(state==1)p.rect(x+14,480,142,3,color);
    }
    /** What the trip has used, when the car supplies it; the distance is in the left panel. */
    private static void trip(Painter p,Readings r){
        boolean electric=r.has("trip.used.kwh"),petrol=r.has("trip.fuel.l");
        if(electric)used(p,T.t("Electric"),unit(r,"trip.used.kwh",2," kWh"),petrol?660:MIDDLE,Theme.now.electric);
        if(petrol)used(p,T.t("Petrol"),unit(r,"trip.fuel.l",2," l"),electric?910:MIDDLE,Theme.now.petrol);
    }
    private static void used(Painter p,String label,String value,float x,int color){
        p.text(label,x-20,522,24,Painter.RIGHT,Theme.now.muted);p.heavy(value,x-8,520,26,Painter.LEFT,color);
    }

    private void climate(Painter p,ClimateControl.State s){
        side(p,0,s);side(p,PASSENGER,s);switches(p,s);
    }
    private void switches(Painter p,ClimateControl.State s){
        toggle(p,AIR,"AC",s.ac,s.writable,1);toggle(p,AUTO,"AUTO",s.auto,s.writable,1);toggle(p,OFF_BUTTON,T.t("OFF"),s.power,s.writable,0);recirculation(p,s.recirculation,s.writable);
    }
    /** A car with the air going round inside it. */
    private void recirculation(Painter p,ClimateControl.Control control,boolean writable){
        boolean on=control.available&&control.value==1;int ink=cell(p,RECIRCULATION,control,writable,on);
        float[] c=cells()[RECIRCULATION];float x=c[0]+c[2]/2,y=c[1]+c[3]/2-2;
        p.line(new float[]{x-17,y+10,x-24,y+10,x-24,y+1,x-15,y-2,x-8,y-12,x+9,y-12,x+17,y-2,x+24,y,x+24,y+10,x+17,y+10},2.5f,ink);
        p.line(new float[]{x-7,y+10,x+7,y+10},2.5f,ink);p.disc(x-12,y+10,4,ink);p.disc(x+12,y+10,4,ink);
        p.line(new float[]{x-5,y-6,x+4,y-6,x+7,y-3,x+7,y,x+4,y+3,x-4,y+3},2.2f,ink);p.line(new float[]{x-1,y-1,x-5,y+3,x-1,y+7},2.2f,ink);
        if(!full(control,on))mark(p,c,false,on);
    }
    /** Nobody has fastened the belt of the passenger seat. A tap still works; the car decides. */
    private boolean vacant;
    /** All grey while the climate is off; otherwise the temperature has the colour of what the car does: heating or cooling. */
    private void side(Painter p,int first,ClimateControl.State s){
        boolean passenger=first!=0,off=s.power.value==0;ClimateControl.Control t=passenger?s.passengerTemperature:s.driverTemperature,seat=passenger?s.passengerSeat:s.driverSeat;
        int air=passenger?s.passengerAir:s.driverAir;boolean writable=s.writable&&!off,empty=passenger&&vacant&&seat.level<1&&!seat.pending;
        for(int part=MINUS;part<=PLUS;part+=PLUS-MINUS){
            int ink=cell(p,first+part,t,writable,false);float[] c=cells()[first+part];float x=c[0]+c[2]/2,y=c[1]+c[3]/2;
            float half=wide()?12:10;p.rect(x-half,y-2,2*half,4,ink);if(part==PLUS)p.rect(x-2,y-half,4,2*half,ink);
        }
        float[] c=cells()[first+DEGREES];float cut=Style.CUT;if(Look.now.slanted)p.rect(c[0],c[1],c[2],c[3],Theme.now.well);if(Look.now.slanted&&!wide())p.quad(c[0],c[1],c[0]+cut,c[1],c[0],c[1]+cut,c[0],c[1]+cut,Theme.now.panel);
        if(!t.available)caps(p,NONE_TEXT,c[0]+c[2]/2,c[1]+c[3]/2,28,Theme.now.muted);else caps(p,t.text+(t.unit.length()>0?"°":""),c[0]+c[2]/2,c[1]+c[3]/2,wide()?28:29,t.pending?Theme.now.pending:off?Theme.now.dim:air==ClimateControl.HEATING?Theme.now.heating():air==ClimateControl.COOLING?Theme.now.cooling():Theme.now.text);
        seat(p,first+SEAT,seat,s.writable&&!empty&&(!off||seat.level>0),passenger,empty);
    }
    /** Arrows apart for a larger picture, towards each other for the normal page. */
    private void size(Painter p){
        float[] c=cells()[SIZE];float x=c[0]+c[2]/2,y=c[1]+c[3]/2;boolean back=wide();float k=back?1.1f:1;int ink=Look.now.bare?Theme.now.muted:Theme.now.accent;Style.block(p,c,Theme.now.button,back?Theme.now.panel:Theme.now.background,true,true);
        for(int d=-1;d<=1;d+=2){
            float ax=x+d*17*k,ay=y-d*11*k,bx=x+d*5*k,by=y-d*3*k;p.line(new float[]{ax,ay,bx,by},3,ink);
            if(back)p.line(new float[]{bx+d*9*k,by,bx,by,bx,by-d*8*k},3,ink);else p.line(new float[]{ax-d*9,ay,ax,ay,ax,ay+d*8},3,ink);
        }
    }
    private void view(Painter p){
        if(map)size(p);
        for(int i:new int[]{POWER,MAPS,PHONE}){
            boolean on=i==(!map?POWER:phone?PHONE:MAPS);float[] c=CELLS[i];Style.block(p,c,on?Style.filled()?Theme.now.accent:Theme.now.button:Theme.now.flat,Theme.now.background,i==POWER,i==PHONE);
            caps(p,i==MAPS?T.t("MAPS"):i==PHONE?"ANDROID AUTO":T.t("view.figures","POWER"),c[0]+c[2]/2,c[1]+c[3]/2-1,22,on?Style.chosen():Theme.now.muted);if(!Style.filled())mark(p,c,false,on);
        }
    }
    private static boolean full(ClimateControl.Control control,boolean on){return on&&!control.pending&&Style.filled();}
    /** Draws the button face and returns the colour for what is on it. */
    private int cell(Painter p,int i,ClimateControl.Control control,boolean writable,boolean on){
        boolean usable=control.available&&writable;float[] c=cells()[i];if(c[2]<=0)return Theme.now.dim;
        // Joined groups: plus above or before minus, and AUTO, AC and OFF.
        boolean first=i>=AIR?i==AUTO:i%PASSENGER==SEAT||wide()&&i%PASSENGER==PLUS,last=i>=AIR?i==OFF_BUTTON:i%PASSENGER==SEAT||i%PASSENGER==(wide()?MINUS:PLUS);
        Style.block(p,c,full(control,on)?Theme.now.accent:usable?Theme.now.button:Theme.now.flat,wide()||i<AIR?Theme.now.panel:Theme.now.background,first,last);
        return control.pending?Theme.now.pending:on?Style.chosen():usable?Style.quiet():Theme.now.dim;
    }
    private void toggle(Painter p,int i,String label,ClimateControl.Control control,boolean writable,int lit){
        boolean on=control.available&&control.value==lit;int ink=cell(p,i,control,writable,on);float[] c=cells()[i];if(c[2]<=0)return;
        caps(p,label,c[0]+c[2]/2,c[1]+c[3]/2-1,22,ink);
        if(!full(control,on))mark(p,c,false,on);
    }
    /** Seat facing the centre of the car, with one bar per heating level below it. */
    private void seat(Painter p,int i,ClimateControl.Control control,boolean writable,boolean mirrored,boolean empty){
        int ink=cell(p,i,control,writable,false);float[] c=cells()[i];float side=mirrored?-1:1,centre=c[0]+c[2]/2,y=c[1]+5;
        float k=1.3f; // Everything below is measured from the top middle of the symbol.
        // Side view: headrest, backrest and cushion; the heat waves stand above the cushion.
        p.line(new float[]{centre-15*k*side,y+8*k,centre-14*k*side,y+10*k},6*k,ink);
        p.line(new float[]{centre-12*k*side,y+17*k,centre-7*k*side,y+34*k},6.5f*k,ink);
        p.line(new float[]{centre-7*k*side,y+35*k,centre+14*k*side,y+35*k},6.5f*k,ink);
        int heat=control.available&&control.level>0?Theme.now.accent:ink;
        for(int n=0;n<3;n++){float x=centre+(1+n*7)*k*side,t=y+10*k;p.line(new float[]{x,t,x+2.5f*k,t+4*k,x,t+8.5f*k,x-2.5f*k,t+13*k,x,t+17*k},2.2f*k,heat);}
        int levels=control.levels;
        // No bars: those would mean that the heating is off.
        if(empty||levels<1||!control.available){p.rect(centre-8,c[1]+74,16,3,Theme.now.muted);return;}
        if(Look.now.bare&&control.level<1)return;
        float edge=c[2]>90?14:9,gap=5,width=(c[2]-2*edge-gap*(levels-1))/levels;
        for(int n=0;n<levels;n++)p.rect(c[0]+edge+n*(width+gap),c[1]+72,width,8,n<control.level?control.available?Theme.now.accent:Theme.now.dim:Theme.now.seatOff);
    }

    private static int lit(double fraction,int count){return Double.isNaN(fraction)||fraction<=0?0:(int)Math.min(count,Math.ceil(fraction*count));}
    private static String unit(Readings r,String key,int decimals,String unit){return r.has(key)?r.text(key,decimals)+unit:"--";}
    /** Direction is given by the wording and colour, so the figure has no sign. */
    static String figure(double kw){return Double.isNaN(kw)?"--":String.valueOf(Math.round(Math.abs(kw)));}
    static String wording(double kw){return T.t(Math.round(Math.abs(kw))==0?"Power":kw<0?"Recovering":"Using");}
    static int color(double kw){return Double.isNaN(kw)||Math.round(Math.abs(kw))==0?Theme.now.text:kw<0?Theme.now.recovery:Theme.now.electric;}
}
