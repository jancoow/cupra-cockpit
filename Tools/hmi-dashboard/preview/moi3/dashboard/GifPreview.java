package moi3.dashboard;

import java.io.File;
import java.util.HashMap;
import java.util.Map;

/** Frames for the moving pictures in the readme. Arguments: font file, output directory. -Dphone=picture.png adds the switch to Android Auto. */
final class GifPreview {
    private static File font,out;private static int count;
    public static void main(String[] args)throws Exception {
        font=new File(args[0]);out=new File(args[1]);Prices.saved().change(Prices.KWH,1);Prices.saved().change(Prices.LITRE,1);
        MusicControl.State song=new MusicControl.State("Android Auto",new MusicControl.Track("Example song","Example artist","",""),false,MusicControl.PLAYING,83000,243000,true,true,true);
        // Pull away, drive on and slow down again, so that the last frame meets the first one.
        DashboardPage page=page(song,new Layout());double speed=50,kw=12;count=0;
        for(int i=0;i<96;i++) {
            double wanted=i<8?12:i<36?74:i<52?19:i<84?-41:12;kw+=(wanted-kw)*.22;
            speed=i<8?50:i<36?speed+(i-6)*.14:i<52?speed:i<84?Math.max(50,speed-1.9):50;
            Map<String,Double> v=car();double along=i>=8&&i<36?.24*(kw/74):i>=52&&i<84?-.21*(kw/-41):0;
            v.put("speed.kmh",speed);v.put("power.kw",kw);v.put("accel.longitudinal.g",along);v.put("accel.lateral.g",.16*Math.sin(i*Math.PI/24));
            v.put("throttle.pct",Math.max(0,Math.min(100,kw*1.15)));v.put("brake.bar",i>=60&&i<80?9d:0d);frame("driving",page,v);
        }
        count=0;
        for(int i=0;i<Layout.BLOCKS;i++) {
            Layout l=new Layout();l.left=Layout.ORDER[i];l.right=Layout.ORDER[(i+1)%Layout.BLOCKS];frame("views",page(song,l),car());
        }
        if(System.getProperty("phone")!=null)phone(song,javax.imageio.ImageIO.read(new File(System.getProperty("phone"))));
        count=0;Theme[] t=Theme.ALL;int[][] pick={{0,0},{0,3},{0,2},{1,6},{1,0},{1,4},{2,0},{2,5}};
        for(int[] p:pick){Look.now=Look.ALL[p[0]];Theme.now=t[p[1]];frame("looks",page(song,new Layout()),car());}
    }
    /** Figures, tap, Android Auto, tap, enlarged, tap, back again, tap. The picture is where the car puts it. */
    private static void phone(MusicControl.State song,final java.awt.image.BufferedImage picture)throws Exception {
        count=0;float[][] taps={DashboardPage.CELLS[13],DashboardPage.CELLS[14],DashboardPage.LARGE[14],DashboardPage.CELLS[10]};
        for(int i=0;i<8;i++) {
            final int step=i/2;final boolean shown=step>0,wide=step==2;final float[] tap=i%2==1?taps[step]:null;
            Layout l=new Layout();l.centre=shown?Layout.PHONE:Layout.FIGURES;l.wide=wide;final DashboardPage page=page(song,l);
            frame("phone",new Page() {
                public void draw(Painter p,Readings r) {
                    page.draw(p,r);if(!wide)DashboardScreen.navigation(p,DashboardScreen.MAIN);
                    if(shown) {
                        int[] room=wide?AutoScreen.WIDE:AutoScreen.ROOM,size=AutoScreen.fit(room,picture.getWidth(),picture.getHeight());int x=room[0]+(room[2]-size[0])/2,y=room[1]+(room[3]-size[1])/2;
                        java.awt.Graphics2D g=((Preview)p).image.createGraphics();g.setRenderingHint(java.awt.RenderingHints.KEY_INTERPOLATION,java.awt.RenderingHints.VALUE_INTERPOLATION_BICUBIC);
                        g.drawImage(picture,x,y,size[0],size[1],null);g.dispose();if(!wide)DashboardPage.corners(p,x,y,size[0],size[1]);
                    }
                    if(tap!=null){float x=tap[0]+tap[2]/2,y=tap[1]+tap[3]/2;p.disc(x,y,44,0x40FFFFFF);p.disc(x,y,26,0x90FFFFFF);}
                }
                public boolean tap(float x,float y){return false;}
            },car());
        }
    }
    private static DashboardPage page(MusicControl.State song,Layout layout){return new DashboardPage(DashboardPreview.climate(false),DashboardPreview.modes(3,-1),song,layout);}
    private static Map<String,Double> car() {
        Map<String,Double> v=new HashMap<String,Double>();Object[] all={"speed.kmh",72d,"power.kw",18d,"rpm",0d,"flow.engine",0d,"flow.motor",1d,"soc.pct",64d,"range.electric.km",31d,"range.total.km",412d,"range.petrol.km",381d,"fuel.l",28d,
            "battery.kwh",8.1,"volt.12",14.6,"climate.kw",.9,"outside.c",12d,"gear",5d,"oil.c",92d,"coolant.c",89d,"gearbox.c",64d,"accel.lateral.g",.05,"accel.longitudinal.g",.03,"throttle.pct",22d,"brake.bar",0d,
            "trip.distance.km",30.4,"trip.elapsed.ms",1457000d,"trip.used.kwh",4.62,"trip.fuel.l",.27};
        for(int i=0;i<all.length;i+=2)v.put((String)all[i],(Double)all[i+1]);return v;
    }
    private static void frame(String name,Page page,Map<String,Double> v)throws Exception{Preview.save(page,new Readings(v,"14:32"),font,new File(out,String.format("%s-%03d.png",name,count++)));}
}
