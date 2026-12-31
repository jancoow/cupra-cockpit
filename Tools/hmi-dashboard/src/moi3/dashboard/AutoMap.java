package moi3.dashboard;

import de.vw.mib.graphics.Dimension;
import de.vw.mib.widgets.Canvas;
import de.vw.mib.widgets.internal.ServiceManager;
import de.vw.mib.widgets.models.CanvasModel;
import de.vw.mib.widgets.params.CanvasParams;
import de.vw.mib.widgets.ui.CanvasUI;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;

/**
 * Shows the map that HMI+ already receives from Android Auto for the cockpit (displayable 7005, 1280 x 480). View only.
 * The picture is used only while HMI+ reports it as live for this start of the head unit.
 */
final class AutoMap {
    /** Place on the page. FIT fills it and crops the sides of the wider source picture. */
    static final int X=296,Y=64,WIDTH=968,HEIGHT=502;
    private static final int SOURCE=7005,SOURCE_WIDTH=1280,SOURCE_HEIGHT=480;
    private static final Path STATE=Paths.get("/vw/moi3-hmi-trial/cluster-map.state"),BOOT=Paths.get("/proc/sys/kernel/random/boot_id");
    private static volatile boolean live,wanted;private static Thread watcher;
    private AutoMap(){}

    /** True while the map can be shown; checked about once per second and only while wanted. */
    static boolean available(){return live;}
    static synchronized void want(boolean value) {
        wanted=value;if(!value){live=false;return;}
        if(watcher!=null&&watcher.isAlive())return;
        watcher=new Thread(new Runnable(){public void run(){watch();}},"HMI-dashboard-map");watcher.setDaemon(true);watcher.start();
    }
    private static void watch() {
        try{while(wanted){live=wanted&&read();Thread.sleep(1000);}}
        catch(InterruptedException stopped){}
        finally{live=false;}
    }
    private static boolean read() {
        try {
            if(!Files.isRegularFile(STATE,LinkOption.NOFOLLOW_LINKS)||Files.size(STATE)>128)return false;
            return active(new String(Files.readAllBytes(STATE),StandardCharsets.US_ASCII),new String(Files.readAllBytes(BOOT),StandardCharsets.US_ASCII).trim());
        }catch(IOException|SecurityException absent){return false;}
    }
    static boolean active(String state,String boot){return state.equals("boot="+boot+"\nactive=1\n");}

    static Canvas canvas(float scale,boolean wide) {
        int[] r=wide?AutoScreen.WIDE:AutoScreen.ROOM;
        CanvasParams p=new CanvasParams();p.x=Math.round(r[0]*scale);p.y=Math.round(r[1]*scale);p.width=Math.round(r[2]*scale);p.height=Math.round(r[3]*scale);p.layoutable=false;
        p.displayable=SOURCE;p.displayableWidth=SOURCE_WIDTH;p.displayableHeight=SOURCE_HEIGHT;p.aspectratio=CanvasModel.ASPECT_RATIO_AUTO;p.scalemode=CanvasModel.SCALEMODE_FIT;
        Canvas canvas=new Canvas();canvas.init(p,"Dashboard_Map",0);canvas.setUI(new CanvasUI());canvas.set_visible(false);return canvas;
    }
    /** Frees the widget. That also switches the shared source off, and it stays off: a picture left on keeps its place on the screen and could cover the
     * reversing camera. The Navigation tile gets its map back when Home is opened again. */
    static void release(Canvas canvas) {
        canvas.set_visible(false);canvas.deActivate();canvas.deInit();
    }
    /** The source exists only while Android Auto delivers it; an unexpected size is not shown. */
    static boolean sourceReady() {
        try{Dimension size=ServiceManager.displayManager.getDisplayableSize(0,SOURCE);return size!=null&&size.width==SOURCE_WIDTH&&size.height==SOURCE_HEIGHT;}
        catch(Exception unavailable){return false;}
    }
}
