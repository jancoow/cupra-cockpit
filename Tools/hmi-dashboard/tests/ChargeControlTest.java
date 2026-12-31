package moi3.dashboard;

import java.util.ArrayList;
import java.util.List;
import moi3.dashboard.ChargeControl.State;

public final class ChargeControlTest {
    private static final class FakeCar implements ChargeControl.Car {
        final List<Boolean> sent=new ArrayList<>();int opens,closes;boolean ready=true;
        public boolean open(ChargeControl.Logic to){opens++;return ready;}
        public void close(){closes++;}
        public void chargeNow(boolean on){sent.add(on);}
    }
    static long time;
    public static void main(String[] args) {
        FakeCar car=new FakeCar();ChargeControl.Logic l=new ChargeControl.Logic(car,()->time);
        l.tap(true);l.immediate(true,true);yes("nothing before it is wanted",car.sent.isEmpty()&&l.snapshot().now==ChargeControl.UNKNOWN);
        car.ready=false;l.want(true);l.want(true);yes("no hurry",car.opens==1);time=5000;car.ready=true;l.want(true);time=20000;l.want(true);yes("tried again until complete",car.opens==2);
        yes("unknown",l.snapshot().timer==ChargeControl.UNKNOWN);
        for(int i=0;i<3;i++)l.timer(i,ChargeControl.NO,false);l.immediate(true,false);l.offered(true);
        yes("without a timer the car charges at once",l.snapshot().timer==ChargeControl.NO&&!l.snapshot().writable);l.tap(true);yes("so nothing to ask",car.sent.isEmpty());
        l.next(0,true,1);l.next(1,true,7);l.next(2,true,5);l.next(3,true,4);l.next(4,true,0);l.charges(true,true);l.timer(1,ChargeControl.YES,true);l.hours(1,ChargeControl.hours(23,0,6,30));l.hours(0,"other");
        State s=l.snapshot();yes("departure",s.timer==ChargeControl.YES&&s.hour==7&&s.minute==5&&s.day==4&&!s.today&&s.charges==ChargeControl.YES&&s.cheap.equals("23:00 \u2013 6:30")&&s.writable);
        l.offered(false);l.tap(true);yes("only when the car offers it",car.sent.isEmpty());l.offered(true);
        l.tap(false);yes("already on the timer",car.sent.isEmpty());l.tap(true);l.tap(true);l.tap(false);yes("one request",car.sent.size()==1&&car.sent.get(0)&&l.snapshot().pending==ChargeControl.YES);
        l.immediate(true,true);yes("confirmed",l.snapshot().pending==ChargeControl.UNKNOWN&&l.snapshot().now==ChargeControl.YES);
        l.tap(false);time+=5000;yes("no answer: what the car last said",l.snapshot().pending==ChargeControl.UNKNOWN&&l.snapshot().now==ChargeControl.YES&&car.sent.size()==2);
        l.next(1,true,24);yes("no invalid time",l.snapshot().hour<0&&l.snapshot().cheap==null);
        l.want(false);l.want(false);yes("closed once and forgotten",car.closes==1&&l.snapshot().timer==ChargeControl.UNKNOWN);l.tap(true);yes("nothing afterwards",car.sent.size()==2);
        yes("no hours set",ChargeControl.hours(0,0,0,0)==null&&ChargeControl.hours(0,0,24,0)==null&&ChargeControl.hours(-1,0,6,0)==null);

        State on=new State(1,7,30,3,false,1,null,0,-1,true);final int[] asked={-1};
        GoodbyePage page=new GoodbyePage(Readings.EMPTY,"",on){void ask(boolean now){asked[0]=now?1:0;}};float y=GoodbyePage.BUTTON_Y+30;
        yes("now",page.tap(GoodbyePage.BUTTON_X+GoodbyePage.BUTTON_W+40,y)&&asked[0]==1);yes("timer",page.tap(GoodbyePage.BUTTON_X+40,y)&&asked[0]==0);yes("elsewhere closes",!page.tap(300,300)&&!page.tap(GoodbyePage.BUTTON_X-60,y));
        yes("no buttons, no taps",!new GoodbyePage(Readings.EMPTY).tap(GoodbyePage.BUTTON_X+40,y));
        System.out.println("ChargeControlTest passed");
    }
    private static void yes(String what,boolean ok){if(!ok)throw new AssertionError(what);}
}
