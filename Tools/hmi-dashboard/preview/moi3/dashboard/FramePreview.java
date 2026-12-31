package moi3.dashboard;

import java.io.File;

/** The page with a stand-in for the Android Auto picture and the corners that are drawn over it. Arguments: font, output directory. */
final class FramePreview {
    public static void main(String[] args)throws Exception {
        MusicControl.State song=new MusicControl.State("Android Auto",new MusicControl.Track("Midnight City","M83",""),false,1,83000,243000,true,true,true);
        Layout layout=new Layout();layout.centre=Layout.PHONE;
        final DashboardPage page=new DashboardPage(DashboardPreview.climate(false),DashboardPreview.modes(3,-1),song,layout);
        Page framed=new Page() {
            public void draw(Painter p,Readings r) {
                page.draw(p,r);DashboardScreen.navigation(p,DashboardScreen.MAIN);
                int[] room=AutoScreen.ROOM,size=AutoScreen.fit(room,1560,790);float x=room[0]+(room[2]-size[0])/2f,y=room[1]+(room[3]-size[1])/2f;
                p.rect(x,y,size[0],size[1],0xFF3A4654);p.rect(x,y,84,size[1],0xFF20262E);
                p.line(new float[]{x+240,y+size[1],x+330,y+300,x+560,y+210,x+640,y},16,0xFF6C7C8E);p.disc(x+330,y+300,15,0xFFFFFFFF);
                DashboardPage.corners(p,x,y,size[0],size[1]);
            }
            public boolean tap(float x,float y){return false;}
        };
        Preview.save(framed,DashboardPreview.readings(72,4,18,62,6.4,98,2450),new File(args[0]),new File(args[1],"frame.png"));
    }
}
