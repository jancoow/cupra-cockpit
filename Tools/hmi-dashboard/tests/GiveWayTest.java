package moi3.dashboard;

public final class GiveWayTest {
    public static void main(String[] args) {
        GiveWay g=new GiveWay();
        yes("open",!g.away(true,false,0));yes("camera",g.away(true,true,100));yes("stays away",g.away(true,true,60000));
        yes("a moment longer",g.away(true,false,60500));yes("back",!g.away(true,false,61000));
        yes("again",g.away(true,true,62000));yes("closed meanwhile",!g.away(false,true,62100));yes("does not come back by itself",!g.away(false,false,64000));
        yes("opened while the camera is there: waits",g.away(true,true,65000)&&g.away(true,true,90000)&&g.away(true,false,90500)&&!g.away(true,false,91100));
        System.out.println("GiveWayTest passed");
    }
    private static void yes(String what,boolean ok){if(!ok)throw new AssertionError(what);}
}
