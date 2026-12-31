package moi3.dashboard;

/** Plain checks for the parts of the race page that do not need the car. */
public final class DashboardPageTest {
    private static int checks;
    private static void yes(String what,boolean ok){checks++;if(!ok)throw new AssertionError(what);}
    private static long now=1;private static String asked="";
    private static DashboardPage page(final ModeControl.State modes){
        asked="";return new DashboardPage(ClimateControl.State.EMPTY,modes){long nanos(){return now;}void choose(boolean profile,int id){asked+=(profile?"P":"H")+id;}};
    }
    private static ModeControl.Group group(int count,int active,int muted){
        java.util.List<ModeControl.Option> list=new java.util.ArrayList<ModeControl.Option>();
        for(int i=1;i<=count;i++)list.add(new ModeControl.Option(i*10,"NAME"+i,i!=muted));
        return new ModeControl.Group(list,active,-1);
    }
    private static boolean tap(DashboardPage page,float[] c){return page.tap(c[0]+c[2]/2,c[1]+c[3]/2);}
    private static void apart(String what,java.util.List<float[]> all){
        for(int i=0;i<all.size();i++){
            float[] a=all.get(i);float e=2;yes(what+": height",a[3]>=44&&a[1]+a[3]+DashboardPage.REACH<=Style.NAVIGATION_TOP);
            for(int j=0;j<i;j++){float[] b=all.get(j);yes(what+": "+i+" and "+j+" overlap",a[0]>=b[0]+b[2]+e||b[0]>=a[0]+a[2]+e||a[1]>=b[1]+b[3]+e||b[1]>=a[1]+a[3]+e);}
        }
    }
    private static void modes(){
        for(int hybrid=1;hybrid<=4;hybrid++){
            java.util.List<float[]> all=new java.util.ArrayList<float[]>();
            for(int i=0;i<DashboardPage.CELLS.length;i++)if(i!=1&&i!=5)all.add(DashboardPage.CELLS[i]); // Without the two temperature figures.
            all.add(DashboardPage.modeCell(1,6,0));for(int i=0;i<(DashboardPage.direct(2,hybrid)?hybrid:1);i++)all.add(DashboardPage.modeCell(2,hybrid,i));
            apart("page",all);
            for(float[] c:all)yes("clear of the map",c[0]+c[2]<=AutoMap.X||c[0]>=AutoMap.X+AutoMap.WIDTH||c[1]+c[3]+DashboardPage.REACH<=AutoMap.Y||c[1]-DashboardPage.REACH>=AutoMap.Y+AutoMap.HEIGHT);
        }
        for(int count=1;count<=9;count++){
            java.util.List<float[]> all=new java.util.ArrayList<float[]>();for(int i=0;i<count;i++){float[] c=DashboardPage.optionCell(count,i);all.add(c);
                yes("inside the centre",c[0]>AutoMap.X&&c[0]+c[2]<AutoMap.X+AutoMap.WIDTH&&c[1]>AutoMap.Y+70&&c[1]+c[3]<AutoMap.Y+AutoMap.HEIGHT);}
            apart("chooser",all);
        }
        float[] button=DashboardPage.modeCell(1,6,0);
        DashboardPage page=page(new ModeControl.State(group(6,30,5),group(2,10,0)));page.tap(950,600);
        yes("map",page.mapSelected());yes("opens",tap(page,button)&&!page.mapSelected()&&asked.isEmpty());
        yes("profile id",tap(page,DashboardPage.optionCell(6,1))&&asked.equals("P20")&&page.mapSelected());
        tap(page,button);tap(page,DashboardPage.optionCell(6,4));yes("muted option is ignored and stays open",asked.equals("P20")&&!page.mapSelected());
        tap(page,DashboardPage.CELLS[10]);yes("tap elsewhere only closes",page.mapSelected()&&asked.equals("P20"));
        tap(page,button);tap(page,DashboardPage.optionCell(6,2));yes("active option only closes",page.mapSelected()&&asked.equals("P20"));
        tap(page,button);now+=4900000000L;yes("still open",!page.mapSelected());tap(page,DashboardPage.optionCell(6,4));
        now+=4900000000L;yes("a tap keeps it open",!page.mapSelected());now+=200000000L;yes("closes after 5 seconds",page.mapSelected());
        yes("option place does nothing when closed",!tap(page,DashboardPage.optionCell(6,0))&&asked.equals("P20"));
        yes("hybrid id",tap(page,DashboardPage.modeCell(2,2,1))&&asked.equals("P20H20"));
        yes("active hybrid mode asks nothing",tap(page,DashboardPage.modeCell(2,2,0))&&asked.equals("P20H20"));
        page=page(new ModeControl.State(group(2,10,0),group(2,10,2)));yes("muted hybrid mode",!tap(page,DashboardPage.modeCell(2,2,1))&&asked.isEmpty());
        page=page(new ModeControl.State(group(2,10,0),group(4,10,0)));
        tap(page,DashboardPage.modeCell(2,4,0));tap(page,DashboardPage.optionCell(4,3));yes("hybrid chooser",asked.equals("H40"));
        page=page(ModeControl.State.EMPTY);yes("no groups, no buttons",!tap(page,button)&&!tap(page,DashboardPage.modeCell(2,2,1))&&asked.isEmpty());
        String name="PERFORMANCE INDIVIDUAL";yes("shortened",Style.heavyWidth(Style.fit(name,150,20),20)<=150);yes("not shortened",Style.fit("SPORT",150,22).equals("SPORT"));
    }
    private static void layout()throws Exception {
        double none=Double.NaN;yes("brake at rest",DashboardPage.brake(.3,none)==0&&DashboardPage.brake(-.3,0)==0&&DashboardPage.brake(.9,0)==0&&DashboardPage.brake(.9,none)==0);
        yes("brake in use",DashboardPage.brake(0,1)>0&&DashboardPage.brake(none,1)>0&&DashboardPage.brake(6,none)==6&&DashboardPage.brake(6,0)==6&&DashboardPage.brake(40,1)==40);yes("brake unknown",Double.isNaN(DashboardPage.brake(none,none)));
        java.nio.file.Path file=java.nio.file.Files.createTempDirectory("layout").resolve("sub/layout");java.util.concurrent.Executor direct=Runnable::run;
        Layout l=new Layout(file,direct);final int[] key={-1};MusicControl.State song=new MusicControl.State("Android Auto",new MusicControl.Track("Song","Artist","","file:///c.jpg"),false,1,10,20,true,true,true);
        DashboardPage page=new DashboardPage(ClimateControl.State.EMPTY,ModeControl.State.EMPTY,song,l){void key(int i){key[0]=i;}};
        yes("default",l.left==Layout.DRIVE&&l.right==Layout.BATTERY&&!page.musicShown()&&page.cover().isEmpty());
        yes("empty side",page.swipe(100,300,-1)&&l.left==Layout.EMPTY&&!page.musicShown()&&!page.tap(144,390));FrameCheck empty=new FrameCheck();empty.begin();page.draw(empty,Readings.EMPTY);
        yes("swipe left",page.swipe(100,300,-1)&&l.left==Layout.MUSIC&&page.coverLeft()&&!page.coverRight()&&page.cover().equals("file:///c.jpg"));
        page.swipe(1400,300,1);yes("engine follows battery",l.right==Layout.ENGINE);page.swipe(1400,300,1);page.swipe(1400,300,1);yes("the same on both sides",l.right==Layout.MUSIC&&l.left==Layout.MUSIC&&page.coverRight());
        page.tap(144,390);yes("play",key[0]==1);page.tap(1272+223,390);yes("next right",key[0]==2);page.tap(60,390);yes("previous",key[0]==0);
        page.swipe(1400,300,1);yes("empty right",l.right==Layout.EMPTY&&!page.coverRight());page.draw(empty,Readings.EMPTY);page.swipe(1400,300,1);yes("around",l.right==Layout.DRIVE);key[0]=-1;yes("no music, no keys",!page.tap(1272+223,390)&&key[0]==-1);
        page.swipe(700,300,1);yes("centre to maps",page.mapSelected());
        Layout again=new Layout(file,direct);yes("remembered",again.left==Layout.MUSIC&&again.right==Layout.DRIVE&&again.centre==Layout.MAPS);
        yes("opens with it",new DashboardPage(ClimateControl.State.EMPTY,ModeControl.State.EMPTY,song,again).mapSelected());
        page.swipe(700,300,1);yes("then the phone",page.phoneSelected()&&!page.swipe(700,300,1)&&page.phoneSelected());yes("sides still turn",page.swipe(100,300,1)&&l.left==Layout.EMPTY&&page.swipe(100,300,1)&&l.left==Layout.DRIVE);
        float[] size=DashboardPage.CELLS[14];yes("larger",tap(page,size)&&page.wide()&&page.phoneSelected()&&!page.musicShown()&&new Layout(file,direct).wide);
        yes("no swipe, no other buttons",!page.swipe(100,300,1)&&!page.tap(780,300)&&!page.tap(65,100));
        for(int i=0;i<DashboardPage.LARGE.length;i++){float[] c=DashboardPage.LARGE[i];if(c[2]>0)yes("beside the picture",c[0]>=0&&(c[0]+c[2]<=130||c[0]>=1430&&c[0]+c[2]<=1560)&&c[1]+c[3]<=700);
            for(int j=0;j<i;j++){float[] b=DashboardPage.LARGE[j];if(c[2]>0&&b[2]>0)yes("apart",c[0]>b[0]+b[2]||b[0]>c[0]+c[2]||c[1]>=b[1]+b[3]||b[1]>=c[1]+c[3]);}}
        FrameCheck large=new FrameCheck();large.begin();page.draw(large,Readings.EMPTY);
        yes("smaller again",tap(page,DashboardPage.LARGE[14])&&!page.wide()&&page.phoneSelected());
        DashboardPage beside=new DashboardPage(ClimateControl.State.EMPTY,new ModeControl.State(group(6,30,5),group(3,10,0)),song,l){long nanos(){return now;}void choose(boolean profile,int id){asked+=(profile?"P":"H")+id;}};
        asked="";l.centre(Layout.PHONE);l.wide(true);yes("large",beside.wide()&&beside.phoneSelected());
        yes("list beside the picture",tap(beside,DashboardPage.largeMode(1))&&beside.phoneSelected()&&asked.isEmpty());yes("profile from the list",tap(beside,DashboardPage.largeOption(6,1))&&asked.equals("P20")&&beside.phoneSelected());
        tap(beside,DashboardPage.largeMode(2));tap(beside,DashboardPage.largeOption(3,2));yes("hybrid from the list",asked.equals("P20H30"));
        tap(beside,DashboardPage.largeMode(1));beside.tap(65,220);yes("a tap elsewhere only closes",asked.equals("P20H30")&&tap(beside,DashboardPage.largeMode(1)));beside.tap(65,220);
        for(int count=1;count<=9;count++)yes("list fits",DashboardPage.largeOption(count,count-1)[1]+DashboardPage.largeOption(count,count-1)[3]<=687&&DashboardPage.largeOption(count,0)[3]>=58);
        l.wide(false);
        int[] fit=AutoScreen.fit(AutoScreen.WIDE,1560,790);yes("keeps its shape",fit[0]==1300&&fit[1]==658);
        page.tap(850,600);yes("no size button without a picture",!tap(page,size)&&!l.wide);yes("button back",l.centre==Layout.FIGURES);
        for(String bad:new String[]{"9 0 0 0","x","1 1","-1 0 0 0","1 0 0 2","1 2 1",""}){java.nio.file.Files.write(file,bad.getBytes("US-ASCII"));Layout b=new Layout(file,direct);yes("bad file",b.left==0&&b.right==1&&b.centre==0);}
        Swipe w=new Swipe();w.step(1,100,300);yes("short",w.step(3,100,250)==0);yes("up",w.step(3,105,225)==1);yes("once",w.step(3,105,100)==0&&w.step(0,105,100)==0);
        w.step(1,100,300);yes("down on release",w.step(0,100,380)==-1);w.step(1,100,300);yes("sideways",w.step(0,300,380)==0);
        w.step(1,100,300);w.step(6,0,0);yes("two fingers",w.step(3,100,100)==0);w.step(1,100,300);w.step(0,100,300);yes("after release",w.step(3,100,100)==0);
        for(float[] k:DashboardPage.KEYS)yes("above the climate buttons",k[1]+k[3]+DashboardPage.REACH+DashboardPage.NEAR<DashboardPage.CELLS[0][1]);
    }
    public static void main(String[] args)throws Exception {
        DashboardPage page=new DashboardPage(ClimateControl.State.EMPTY);
        yes("starts with power",!page.mapSelected());
        yes("maps button",page.tap(950,600)&&page.mapSelected());yes("stays selected",page.tap(950,600)&&page.mapSelected());
        yes("power button",page.tap(850,600)&&!page.mapSelected());
        yes("full screen button",page.tap(1100,600)&&page.phoneSelected()&&!page.mapSelected());
        yes("back to maps",page.tap(950,600)&&page.mapSelected()&&!page.phoneSelected());
        page.tap(850,600);
        yes("centre is not a button",!page.tap(780,250)&&!page.mapSelected());
        yes("live map",AutoMap.active("boot=abc\nactive=1\n","abc"));
        yes("other start",!AutoMap.active("boot=abd\nactive=1\n","abc"));yes("inactive",!AutoMap.active("boot=abc\nactive=0\n","abc"));
        FrameCheck frame=new FrameCheck();java.util.Map<String,Double> v=new java.util.HashMap<String,Double>();v.put("speed.kmh",50.2);
        frame.begin();page.draw(frame,new Readings(v,"10:00"));long first=frame.result();
        v.put("speed.kmh",50.3);frame.begin();page.draw(frame,new Readings(v,"10:00"));yes("invisible change is skipped",first==frame.result());
        v.put("speed.kmh",51.0);frame.begin();page.draw(frame,new Readings(v,"10:00"));yes("visible change is drawn",first!=frame.result());
        double[] limits={1500,3000,4500};
        modes();
        layout();
        System.out.println("DashboardPageTest: "+checks+" checks passed");
    }
}
