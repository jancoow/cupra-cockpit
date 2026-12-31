package moi3.dashboard;

import java.lang.reflect.*;
import java.nio.file.*;
import java.util.*;

/** Every theme in every look: readable, meanings apart, no colour left from another theme, and remembered. */
public final class ThemeTest {
    private static int checks;
    private static void yes(String what,boolean ok){checks++;if(!ok)throw new AssertionError(Look.now.key+" "+Theme.now.key+": "+what);}
    private static double part(int c){double v=(c&255)/255.0;return v<=.04045?v/12.92:Math.pow((v+.055)/1.055,2.4);}
    private static double light(int c){return .2126*part(c>>16)+.7152*part(c>>8)+.0722*part(c);}
    static double contrast(int a,int b){double x=light(a),y=light(b);return (Math.max(x,y)+.05)/(Math.min(x,y)+.05);}
    private static void readable(String what,double least,int ink,int... under){for(int i=0;i<under.length;i++){double c=contrast(ink,under[i]);yes(what+" on surface "+i+": "+c,c>=least);}}
    private static double[] lab(int c) {
        double r=part(c>>16),g=part(c>>8),b=part(c);
        double x=root((.4124*r+.3576*g+.1805*b)/.9505),y=root(.2126*r+.7152*g+.0722*b),z=root((.0193*r+.1192*g+.9505*b)/1.089);
        return new double[]{116*y-16,500*(x-y),200*(y-z)};
    }
    private static double root(double t){return t>.008856?Math.cbrt(t):7.787*t+16/116.0;}
    /** Difference as people see it; 25 is another colour at a glance. */
    private static double apart(int a,int b){double[] p=lab(a),q=lab(b);return Math.sqrt(Math.pow(p[0]-q[0],2)+Math.pow(p[1]-q[1],2)+Math.pow(p[2]-q[2],2));}
    private static void colours(Theme t) {
        int[] pages={t.background,t.panel},faces={t.background,t.panel,t.button,t.flat};
        readable("text",4.5,t.text,t.background,t.panel,t.button,t.flat,t.well);readable("secondary text",4.5,t.muted,faces);readable("active text",4.5,t.accentText,faces);
        readable("text on accent",4.5,t.onAccent,t.accent);readable("electric",4.5,t.electric,t.background,t.panel,t.flat);readable("petrol",4.5,t.petrol,t.background,t.panel,t.flat);
        readable("recovery",4.5,t.recovery,pages);readable("pending",4.5,t.pending,faces);readable("graph",4.5,t.gauge,pages);readable("electric graph",4.5,t.electricGraph,pages);
        readable("warning",4.5,t.warning,t.background);readable("warning",3,t.warning,t.panel,t.well);readable("accent symbol",3,t.accent,t.background,t.panel,t.button);
        for(int c:new int[]{t.gauge,t.electric,t.petrol,t.recovery,t.warning})readable("lit against unlit",2,c,t.track);
        int[] meanings={t.electric,t.petrol,t.recovery,t.warning,t.pending};
        for(int i=0;i<meanings.length;i++) {
            for(int j=0;j<i;j++)yes("meanings "+j+" and "+i+": "+apart(meanings[i],meanings[j]),apart(meanings[i],meanings[j])>=25);
            if(t!=Theme.ALL[0])yes("meaning "+i+" against readings",apart(meanings[i],t.gauge)>=25);
        }
        if(t!=Theme.ALL[0])yes("accent is not petrol",apart(t.accent,t.petrol)>=25&&apart(t.accent,t.electric)>=25);
        yes("chosen is not normal text",t.filled||apart(t.accentText,t.text)>=20);
    }
    /** Remembers colours, rectangles, and where texts and lines are. */
    private static final class Record implements Painter {
        final Set<Integer> colours=new HashSet<Integer>();final Set<String> rects=new HashSet<String>();final List<float[]> signs=new ArrayList<float[]>();int calls;
        private void add(int c){calls++;colours.add(c&0xFFFFFF);}
        public void rect(float x,float y,float w,float h,int c){add(c);rects.add(x+","+y+","+w+","+h);if(w<=20)signs.add(new float[]{x+w/2,y+h/2});}
        public void quad(float a,float b,float c,float d,float e,float f,float g,float h,int color){add(color);}
        public void line(float[] p,float w,int c){add(c);signs.add(p);}
        public void arc(float x,float y,float r,float w,float s,float a,int c){add(c);}
        public void disc(float x,float y,float r,int c){add(c);}
        public void text(String t,float x,float y,float s,int a,int c){add(c);signs.add(new float[]{x,y});}
        public void heavy(String t,float x,float y,float s,int a,int c){text(t,x,y,s,a,c);}
    }
    private static ClimateControl.Control on(int value,int level,int levels){return new ClimateControl.Control("20","°C",value,level,levels,true,false);}
    private static Readings readings(boolean power) {
        Map<String,Double> v=new HashMap<String,Double>();
        for(String key:new String[]{"speed.kmh","gear","rpm","soc.pct","oil.c","coolant.c","climate.kw","outside.c","trip.distance.km","trip.used.kwh","trip.fuel.l","trip.elapsed.ms","range.electric.km","throttle.pct","brake.bar"})v.put(key,20d);
        v.put("rpm",6500d);v.put("accel.lateral.g",.2);v.put("accel.longitudinal.g",.1);v.put("flow.engine",1d);v.put("flow.motor",1d);v.put(power?"power.kw":"trip.electric.kw",30d);
        return new Readings(v,"10:00");
    }
    private static Page[] pages(Page trips) {
        ClimateControl.State climate=new ClimateControl.State(on(20,0,0),on(20,0,0),on(2,2,3),on(0,0,3),on(1,0,0),on(0,0,0),on(1,0,0),on(1,0,0),true);
        ModeControl.Group group=new ModeControl.Group(Arrays.asList(new ModeControl.Option(1,"ONE",true),new ModeControl.Option(2,"TWO",true),new ModeControl.Option(3,"SIX",false)),1,2);
        ModeControl.State modes=new ModeControl.State(group,group);MusicControl.State song=new MusicControl.State("Radio",new MusicControl.Track("Song","Artist",""),false,1,10,20,true,true,true);
        Layout music=new Layout();music.left=Layout.MUSIC;music.centre=Layout.PHONE;Layout wide=new Layout();wide.centre=Layout.PHONE;wide.wide=true;
        DashboardPage chooser=new DashboardPage(climate,modes);chooser.tap(400,30);
        return new Page[]{new DashboardPage(climate,modes),new DashboardPage(climate,modes,song,music),new DashboardPage(climate,modes,song,wide),chooser,new GoodbyePage(readings(true),"A",new ChargeControl.State(1,7,30,3,false,1,"23:00 \u2013 6:00",0,1,true)),
            trips,new SettingsPage(new Settings(Paths.get("none/settings"),Runnable::run),new Layout(),new Prices())};
    }
    private static void drawn(Page[] pages)throws Exception {
        Set<Integer> known=new HashSet<Integer>();
        for(Field f:Theme.class.getDeclaredFields())if(f.getType()==int.class&&!Modifier.isStatic(f.getModifiers())){int c=f.getInt(Theme.now);if(c>>>24!=0){known.add(c&0xFFFFFF);}else yes(f.getName()+" is not set",false);}
        for(int i=0;i<pages.length;i++)for(boolean power:new boolean[]{true,false}) {
            Record r=new Record();pages[i].draw(r,readings(power));DashboardScreen.navigation(r,0);
            Set<Integer> strange=new HashSet<Integer>(r.colours);strange.removeAll(known);yes("page "+i+" has a colour of its own "+strange,strange.isEmpty());
            if(i==0)for(int c=0;c<DashboardPage.CELLS.length;c++)if(c!=14) {
                float[] b=DashboardPage.CELLS[c];boolean sign=false;for(float[] at:r.signs)sign|=at[0]>=b[0]&&at[0]<=b[0]+b[2]&&at[1]>=b[1]&&at[1]<=b[1]+b[3];
                yes("button "+c+" shows something where it is tapped",sign);if(c==1||c==5)continue; // The figures have no face of their own.
                float in=Look.now.round?2:0,corner=Look.now.round?Style.CORNER:0;
                if(Look.now.slanted||Look.now.round)yes("button "+c+" is where it is tapped",r.rects.contains((b[0]+in)+","+(b[1]+in+corner)+","+(b[2]-2*in)+","+(b[3]-2*in-2*corner)));
            }
        }
        Record r=new Record();DashboardPage.corners(r,296,70,968,490);yes("corners follow the look",r.calls>4);
    }
    /** Zen hides the lists, so what needs attention must appear by itself. */
    private static void zen() {
        Map<String,Double> v=new HashMap<String,Double>();v.put("oil.c",119d);v.put("coolant.c",90d);yes("nothing to report",Zen.warning(new Readings(v,""),4).isEmpty());
        v.put("oil.c",121d);yes("hot oil",Zen.warning(new Readings(v,""),4).equals("Engine oil 121 °C"));
        v.put("gearbox.c",130d);v.put("rpm",6500d);yes("all",Zen.warning(new Readings(v,""),4).equals("Engine oil 121 °C   Gearbox 130 °C   6500 rpm"));yes("short",Zen.warning(new Readings(v,""),1).equals("Engine oil 121 °C  +2"));
        Layout side=new Layout();DashboardPage page=new DashboardPage(ClimateControl.State.EMPTY,ModeControl.State.EMPTY,MusicControl.State.EMPTY,side);
        for(int centre=0;centre<Layout.CENTRES;centre++) {
            side.centre(centre);Record hot=new Record(),cool=new Record();page.draw(hot,new Readings(v,""));page.draw(cool,Readings.EMPTY);
            yes("a warning is shown in centre "+centre,hot.colours.contains(Theme.now.warning&0xFFFFFF)&&!cool.colours.contains(Theme.now.warning&0xFFFFFF));
        }
    }
    private static float centre(float[] c){return c[0]+c[2]/2;}
    /** A short trip on electricity and petrol, with a gap; the page shows its route. */
    private static TripsPage trips(Path folder)throws Exception {
        StringBuilder text=new StringBuilder("t_ms\tspeed_kmh\tpower_kw\tfuel_lph\tlat\tlon\tflow_ac\tused_kwh\tused_l\n");
        for(int i=0;i<60;i++)if(i<20||i>25)text.append(i*1000L+"\t50\t"+(i%7-2)+"\t"+(i>40?2:0)+"\t"+(52+i*.001)+"\t"+(5+i*.001)+"\t1\t.1\t.1\n");
        for(int i=0;i<8;i++){Files.write(folder.resolve("trip-"+(1000+i)+".tsv"),text.toString().getBytes("UTF-8"));Files.write(folder.resolve("trip-"+(1000+i)+".properties"),"elapsed_ms=59000\ndistance_km=1.5\nused_kwh=1\ncoverage_power=0.82\n".getBytes("UTF-8"));}
        TripStore store=new TripStore(folder);store.requestRefresh();for(int i=0;i<500&&(store.trips()==null||store.trips().isEmpty());i++)Thread.sleep(10);
        yes("trips",store.trips()!=null&&store.trips().size()==8);return new TripsPage(store);
    }
    private static void stored(Path folder)throws Exception {
        Path file=folder.resolve("sub/theme");
        ThemeChoice choice=new ThemeChoice(file,Runnable::run);yes("default without a file",Theme.now==Theme.ALL[0]&&Look.now==Look.ALL[0]&&!Files.exists(file));
        SettingsPage page=new SettingsPage(new Settings(folder.resolve("settings"),Runnable::run),new Layout(),new Prices(),choice);float look=SettingsPage.middle(0),y=SettingsPage.middle(1);
        for(int i=1;i<=Theme.ALL.length;i++){yes("next",page.tap(centre(SettingsPage.arrow(1,true)),y));yes("applies at once",Theme.now==Theme.ALL[i%Theme.ALL.length]&&Look.now==Look.ALL[0]);}
        for(int i=1;i<=Look.ALL.length;i++){yes("next look",page.tap(centre(SettingsPage.arrow(0,true)),look));yes("look applies at once",Look.now==Look.ALL[i%Look.ALL.length]&&Theme.now==Theme.ALL[0]);}
        yes("previous, around the end",page.tap(centre(SettingsPage.arrow(1,false)),y)&&Theme.now==Theme.ALL[Theme.ALL.length-1]);
        page.tap(centre(SettingsPage.arrow(0,false)),look);yes("previous look",Look.now==Look.ALL[Look.ALL.length-1]);
        yes("the name is no button",!page.tap(SettingsPage.RIGHT-SettingsPage.STEP-SettingsPage.NAME/2,y)&&!page.tap(200,y));
        Theme last=Theme.now;Look shape=Look.now;Theme.now=Theme.ALL[0];Look.now=Look.ALL[0];new ThemeChoice(file,Runnable::run);yes("remembered",Theme.now==last&&Look.now==shape);
        for(String bad:new String[]{"","unknown","x y","modern red more","\u0000\u0001",new String(new char[500]).replace('\0','x')}){Theme.now=last;Look.now=shape;yes("bad file gives the default",read(file,bad).equals("sport copper"));}
        String[][] kept={{"night","sport night"},{"copper","sport copper"},{"sport","sport red"},{"modern","modern graphite"},{"gone night","sport night"},{"modern gone","modern copper"}};
        for(String[] pair:kept)yes("file "+pair[0],read(file,pair[0]).equals(pair[1]));
        for(Look l:Look.ALL)for(Theme t:Theme.ALL)yes("both kept",read(file,l.key+" "+t.key+"\n").equals(l.key+" "+t.key));
        Theme.now=last;Files.delete(file);Files.createDirectory(file);new ThemeChoice(file,Runnable::run);yes("a folder gives the default",Theme.now==Theme.ALL[0]);
        yes("rows end above the navigation",SettingsPage.TOP+SettingsPage.ROW*SettingsPage.most()-4<=Style.NAVIGATION_TOP);
        FrameCheck check=new FrameCheck();Set<Long> parts=new HashSet<Long>();
        for(int i=0;i<SettingsPage.parts();i++){float[] c=SettingsPage.tab(i);yes("tab",c[0]>600&&page.tap(centre(c),c[1]+30));check.begin();page.draw(check,Readings.EMPTY);yes("another part",parts.add(check.result()));}
    }
    private static String read(Path file,String text)throws Exception{Files.write(file,text.getBytes("UTF-8"));new ThemeChoice(file,Runnable::run);return Look.now.key+" "+Theme.now.key;}
    private static boolean fits(String name){return name!=null&&Style.heavyWidth(name,32)<=SettingsPage.NAME-10;}
    public static void main(String[] args)throws Exception {
        Path folder=Files.createTempDirectory("theme");
        try {
            Set<String> keys=new HashSet<String>(),looks=new HashSet<String>();Path recorded=Files.createDirectory(folder.resolve("trips"));
            TripsPage trips=trips(recorded);trips.tap(TripsPage.SWITCH_X+TripsPage.SWITCH_W+10,TripsPage.SWITCH_Y+10);Page[] pages=pages(trips);
            List<Set<Long>> frames=new ArrayList<Set<Long>>();for(Page page:pages)frames.add(new HashSet<Long>());
            Properties dutch=new Properties();dutch.load(new java.io.InputStreamReader(T.class.getResourceAsStream("i18n/nl.properties"),"UTF-8"));
            for(Theme theme:Theme.ALL){Theme.now=theme;yes("key",theme.key.matches("[a-z]{1,20}")&&keys.add(theme.key));yes("name fits",fits(theme.name)&&fits(dutch.getProperty(theme.name)));colours(theme);}
            for(Look look:Look.ALL) {
                Look.now=look;yes("key",look.key.matches("[a-z]{1,20}")&&looks.add(look.key));yes("name fits",fits(look.name)&&fits(dutch.getProperty(look.name)));
                yes("capitals",look.light?Look.say("ANDROID AUTO").equals("Android Auto")&&Look.say("E-MODE").equals("E-Mode")&&Look.say("AC").equals("AC")&&Look.say("21.5°").equals("21.5°"):Look.say("OFF").equals("OFF"));
                for(Theme theme:Theme.ALL) {
                    Theme.now=theme;drawn(pages);if(look.bare)zen();
                    FrameCheck check=new FrameCheck();for(int i=0;i<pages.length;i++){check.begin();pages[i].draw(check,readings(true));yes("page "+i+" is painted again",frames.get(i).add(check.result()));}
                }
            }
            stored(folder);
        }finally{Theme.now=Theme.ALL[0];Look.now=Look.ALL[0];try(java.util.stream.Stream<Path> all=Files.walk(folder)){for(Object path:all.sorted(Comparator.reverseOrder()).toArray())Files.delete((Path)path);}}
        System.out.println("ThemeTest: "+checks+" checks passed");
    }
}
