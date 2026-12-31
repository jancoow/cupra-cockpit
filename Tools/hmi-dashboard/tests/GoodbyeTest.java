package moi3.dashboard;

import java.nio.file.*;
import moi3.dashboard.Goodbye.Step;

public final class GoodbyeTest {
    public static void main(String[] args)throws Exception {
        Goodbye g=new Goodbye();
        yes("unknown changes nothing",g.next(null,true,0)==Step.NONE);yes("off from the start",g.next(false,true,1)==Step.NONE);
        yes("on",g.next(true,true,2)==Step.NONE);yes("leaving",g.next(false,true,1000)==Step.SHOW&&g.showing());yes("stays",g.next(false,true,20000)==Step.NONE);
        yes("closes",g.next(false,true,21000)==Step.CLOSE&&!g.showing());yes("once",g.next(false,false,22000)==Step.NONE);
        yes("back after a short stop",g.next(true,false,300000)==Step.BACK);yes("only once",g.next(true,false,301000)==Step.NONE);
        g.next(false,true,400000);yes("ignition on again at once",g.next(true,true,402000)==Step.BACK&&!g.showing());
        g.next(false,true,500000);g.next(false,true,520000);yes("not after a night",g.next(true,false,40000000)==Step.NONE);
        g.next(false,false,41000000);yes("was not open",!g.showing()&&g.next(true,false,41001000)==Step.NONE);
        g.next(false,true,42000000);g.end();yes("tapped away",!g.showing()&&g.next(false,false,42001000)==Step.NONE&&g.next(true,false,42002000)==Step.NONE);
        g.next(false,true,43000000);yes("closes without a signal",g.next(null,true,43020000)==Step.CLOSE);
        Path f=Files.createTempDirectory("picture").resolve("log");PictureLog.append(f,"12345",8);PictureLog.append(f,"6789",8);yes("appends",Files.size(f)==9);PictureLog.append(f,"a",8);yes("starts again",Files.size(f)==1);
        g=new Goodbye();g.next(true,true,0);g.next(false,true,1000);g.stay(15000);yes("a button keeps it open",g.next(false,true,30000)==Step.NONE&&g.next(false,true,35000)==Step.CLOSE);g.stay(36000);yes("not reopened",!g.showing());
        System.out.println("GoodbyeTest passed");
    }
    private static void yes(String what,boolean ok){if(!ok)throw new AssertionError(what);}
}
