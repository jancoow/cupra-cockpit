package moi3.dashboard;

import java.nio.file.*;

public final class PricesTest {
    public static void main(String[] args)throws Exception {
        Path file=Files.createTempDirectory("prices").resolve("sub/prices");Prices p=new Prices(file,Runnable::run);
        yes("nothing set",!p.set()&&Double.isNaN(p.cost(5,1))&&Prices.euros(p.cost(5,1)).equals("-"));
        p.change(Prices.KWH,-1);yes("not below zero",p.cents(Prices.KWH)==0);p.change(Prices.KWH,1);yes("starts at a usual price",p.cents(Prices.KWH)==30);
        p.change(Prices.KWH,-1);p.change(Prices.KWH,-1);near(1.40,p.cost(5,0));yes("petrol without a price",Double.isNaN(p.cost(5,1)));
        p.change(Prices.LITRE,1);near(3.40,p.cost(5,1));near(2,p.cost(-.2,1));yes("no reading",Double.isNaN(p.cost(Double.NaN,1))&&Double.isNaN(p.cost(1,Double.NaN)));
        Prices again=new Prices(file,Runnable::run);yes("remembered",again.cents(Prices.KWH)==28&&again.cents(Prices.LITRE)==200);
        for(int i=0;i<60;i++)again.change(Prices.LITRE,10);yes("highest",again.cents(Prices.LITRE)==Prices.MAX);for(int i=0;i<60;i++)again.change(Prices.LITRE,-10);yes("off again",again.cents(Prices.LITRE)==0);
        for(String bad:new String[]{"","1","x 1","-1 5","1 501"}){Files.write(file,bad.getBytes("US-ASCII"));yes("bad file",!new Prices(file,Runnable::run).set());}
        Prices q=new Prices();SettingsPage page=new SettingsPage(new Settings(file.resolveSibling("settings"),Runnable::run),new Layout(),q);
        float[] plus=SettingsPage.step(0,2),ten=SettingsPage.step(1,3),less=SettingsPage.step(1,0),costs=SettingsPage.tab(1);yes("trip costs",page.tap(costs[0]+90,costs[1]+30)&&q.cents(Prices.KWH)==0);
        yes("plus",page.tap(plus[0]+40,plus[1]+30)&&page.tap(plus[0]+40,plus[1]+30)&&q.cents(Prices.KWH)==31);
        yes("ten",page.tap(ten[0]+40,ten[1]+30)&&page.tap(ten[0]+40,ten[1]+30)&&q.cents(Prices.LITRE)==210);page.tap(less[0]+40,less[1]+30);yes("ten less",q.cents(Prices.LITRE)==200);
        yes("the amount is no button",!page.tap(SettingsPage.step(0,1)[0]+SettingsPage.STEP+90,plus[1]+30)&&!page.tap(200,plus[1]+30));
        System.out.println("PricesTest passed");
    }
    private static void near(double expected,double value){if(!(Math.abs(expected-value)<.001))throw new AssertionError(expected+" but "+value);}
    private static void yes(String what,boolean ok){if(!ok)throw new AssertionError(what);}
}
