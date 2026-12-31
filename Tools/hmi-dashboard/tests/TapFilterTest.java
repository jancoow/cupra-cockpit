package moi3.dashboard;

public final class TapFilterTest {
    public static void main(String[] args) {
        TapFilter f=new TapFilter();
        yes("press alone",!f.tap(1,100,100));yes("still finger",f.tap(0,100,100));yes("release without press",!f.tap(0,100,100));
        f.tap(1,100,100);yes("moving",!f.tap(3,120,110));yes("small slide is a tap",f.tap(0,130,110)&&f.x==100&&f.y==100);
        f.tap(1,100,100);yes("swipe is not a tap",!f.tap(0,180,100));
        f.tap(1,100,100);yes("click",f.tap(2,104,100)&&f.x==100);yes("release after a click",!f.tap(0,104,100));
        yes("click without press",f.tap(2,50,60)&&f.x==50&&f.y==60);
        f.tap(1,100,100);f.tap(6,100,100);yes("two fingers",!f.tap(0,100,100));
        f.tap(1,100,100);f.tap(11,0,0);yes("cancelled",!f.tap(0,100,100));
        System.out.println("TapFilterTest passed");
    }
    private static void yes(String what,boolean ok){if(!ok)throw new AssertionError(what);}
}
