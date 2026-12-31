package moi3.dashboard;

import com.lge.mib3oi.dsi.base.ServiceManager;
import de.vw.mib.event.dispatcher.FrameworkEventDispatcher;
import de.vw.mib.widgets.Container;
import de.vw.mib.widgets.models.ContainerModel;
import de.vw.mib.widgets.models.WidgetModel;
import java.lang.ref.WeakReference;
import java.lang.reflect.Method;
import java.nio.file.Paths;
import java.util.Arrays;
import java.util.Map;
import java.util.Timer;
import java.util.TimerTask;
import java.util.WeakHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import org.osgi.framework.ServiceReference;

/** Read-only dashboard overlay on Home. All widget work runs on the HMI event thread; a failure disables only this module. */
public final class DashboardModule {
    private static final long FRAME_MS=200,CLOSE_MS=250,UNPAINTED_MS=3000;
    private static final Map<ContainerModel,WeakReference<DashboardScreen>> screens=new WeakHashMap<ContainerModel,WeakReference<DashboardScreen>>();
    private static final AtomicBoolean queued=new AtomicBoolean();
    private static TripStore trips;private static Timer timer;
    private static volatile boolean shown;private static boolean disabled;private static long opened,closing;
    private DashboardModule(){}

    public static void tick() {
        if(disabled)return;
        try {
            boolean home=false;
            for(Object view:currentViews()) {
                if(!(view instanceof ContainerModel))continue;
                ContainerModel root=(ContainerModel)view;
                if(!"SEATDesktopAppLayout".equals(root.get_name())||root.get_width()<1500||root.get_height()<600||root.getView()==null)continue;
                home=true;
                DashboardScreen screen=get(screens,root);
                if(screen==null||!Arrays.asList(root.getChildren()).contains(screen))attach(root);
            }
            if(shown&&(!home||stale()))shown=false;
            goodbye();
            refresh();
            try {
                boolean free=home&&!ParkingScreen.open()&&AppEntries.homeFree();
                if(autoOpen().due(DashboardScreen.now(),uptime(),free,shown))open(DashboardScreen.MAIN);
            }catch(Exception|LinkageError error){System.err.println("[DASHBOARD] opening at the start: "+error);}
            try{CanWatch.tick(shown);}catch(Exception|LinkageError error){System.err.println("[DASHBOARD] CAN: "+error);}
            AppEntries.tick(()->open(DashboardScreen.MAIN),()->open(DashboardScreen.TRIPS));
        } catch(Throwable error){fail(error);}
    }
    private static Object[] currentViews()throws Exception {
        if(ServiceManager.bundleContext==null)return new Object[0];
        ServiceReference reference=ServiceManager.bundleContext.getServiceReference("de.vw.mib.desktop.DesktopManager");
        Object desktop=reference==null?null:ServiceManager.bundleContext.getService(reference);
        if(desktop==null)return new Object[0];
        Method method=desktop.getClass().getMethod("getCurrentViews");method.setAccessible(true);
        Object[] views=(Object[])method.invoke(desktop);return views==null?new Object[0]:views;
    }
    /** Home can stay listed while something else covers it; then the overlay is no longer painted. */
    private static boolean stale() {
        long latest=opened;
        for(WeakReference<DashboardScreen> reference:screens.values()){DashboardScreen screen=reference.get();if(screen!=null)latest=Math.max(latest,screen.painted());}
        return DashboardScreen.now()-latest>UNPAINTED_MS;
    }
    private static void attach(ContainerModel root) {
        if(trips==null)trips=new TripStore(Storage.TRIPS);
        DashboardScreen screen=new DashboardScreen(root.get_width(),root.get_height(),new Page[]{
            new DashboardPage(),
            new TripsPage(trips),
            new SettingsPage()},
            ()->trips.requestRefresh(),()->{autoOpen().closed();goodbye.end();if(closing==0)closing=DashboardScreen.now();});
        screen.stay=()->goodbye.stay(uptime());screen.set_visible(false);
        WidgetModel[] original=root.getChildren(),children=Arrays.copyOf(original,original.length+1,WidgetModel[].class);
        children[original.length]=screen;
        screens.put(root,new WeakReference<DashboardScreen>(screen));
        root.setChildren(children);
        screen.init(root.getView());screen.activate();
        System.err.println("[DASHBOARD] Attached to "+root.getQualifiedName());
    }
    /** Milliseconds since the start of the unit, sleep included. */
    private static long uptime() {
        try{return (long)(Double.parseDouble(new String(java.nio.file.Files.readAllBytes(java.nio.file.Paths.get("/proc/uptime"))).split(" ")[0])*1000);}
        catch(java.io.IOException|RuntimeException unavailable){return DashboardScreen.now();}
    }
    private static AutoOpen auto;
    private static AutoOpen autoOpen(){if(auto==null)auto=new AutoOpen(Settings.saved());return auto;}
    private static void open(int page) {
        try{
            for(WeakReference<DashboardScreen> reference:screens.values()){DashboardScreen screen=reference.get();if(screen!=null)screen.select(page);}
            shown=true;closing=0;opened=DashboardScreen.now();if(trips!=null)trips.requestRefresh();refresh();}
        catch(Throwable error){fail(error);}
    }
    private static final Goodbye goodbye=new Goodbye();private static Page last;
    /** Without this the dashboard stayed on the screen after the driver had left. */
    private static void goodbye() {
        switch(goodbye.next(Ignition.on(),shown&&closing==0,uptime())) {
            case SHOW:last=new GoodbyePage(LiveReadings.snapshot(),TripStore.route(moi3.trip.TripFeed.towns()[0],moi3.trip.TripFeed.towns()[1]));break;
            case CLOSE:last=null;autoOpen().closed();shown=false;break;
            case BACK:last=null;if(!shown)open(DashboardScreen.MAIN);break;
            default:if(!goodbye.showing()&&closing==0)last=null;
        }
        for(WeakReference<DashboardScreen> reference:screens.values()){DashboardScreen screen=reference.get();if(screen!=null)screen.goodbye(last);}
    }
    private static Readings readings=Readings.EMPTY;
    private static final GiveWay giveWay=new GiveWay();
    /** From a callback of the car, on any thread: do not wait for the next look. */
    static void cameraOpened(){if(shown)post();}
    private static void refresh() {
        if(disabled)return;
        for(WeakReference<DashboardScreen> reference:screens.values()) {
            DashboardScreen screen=reference.get();
            if(screen!=null&&screen.failure()!=null){fail(screen.failure());return;}
        }
        // The overlay stays a moment after Close, so a repeated tap cannot reach the Home screen below it.
        if(closing!=0&&DashboardScreen.now()-closing>=CLOSE_MS)shown=false;
        if(!shown)closing=0;
        // Watched as long as the dashboard is open, also while it is away for the camera.
        ParkingScreen.watch(shown||autoOpen().waiting());
        boolean visible=shown&&!giveWay.away(true,ParkingScreen.open(),DashboardScreen.now());if(!shown)giveWay.away(false,false,0);
        if(shown&&!visible)opened=DashboardScreen.now(); // Not painted now, but not forgotten.
        LiveReadings.want(shown);ClimateControl.want(shown);ModeControl.want(shown);ChargeControl.want(shown);animate(shown);
        boolean calm=shown;for(WeakReference<DashboardScreen> reference:screens.values()){DashboardScreen screen=reference.get();if(screen!=null&&!screen.calm(DashboardScreen.now()))calm=false;}
        if(!shown)readings=Readings.EMPTY;else if(!calm)readings=LiveReadings.snapshot();
        for(WeakReference<DashboardScreen> reference:screens.values()) {
            DashboardScreen screen=reference.get();if(screen==null)continue;
            screen.set_visible(visible);if(visible)screen.refresh(readings);else screen.hidden();
        }
    }
    /** Looks for changes five times per second, only while the overlay is open. */
    private static void animate(boolean wanted) {
        if(wanted&&timer==null){timer=new Timer("HMI-dashboard-frame",true);timer.schedule(new TimerTask(){public void run(){post();}},FRAME_MS,FRAME_MS);}
        else if(!wanted&&timer!=null){timer.cancel();timer=null;}
    }
    private static void post() {
        if(!queued.compareAndSet(false,true))return;
        boolean sent=false;final long asked=DashboardScreen.now();
        try {
            ServiceReference reference=ServiceManager.bundleContext.getServiceReference(FrameworkEventDispatcher.class.getName());
            FrameworkEventDispatcher dispatcher=reference==null?null:(FrameworkEventDispatcher)ServiceManager.bundleContext.getService(reference);
            if(dispatcher==null)return;
            dispatcher.invoke(new Runnable(){public void run(){try{if(shown){PictureLog.delay(DashboardScreen.now()-asked);refresh();}}catch(Throwable error){fail(error);}finally{queued.set(false);}}});
            sent=true;
        } catch(Throwable error) { /* The one-second tick keeps refreshing and closing the overlay. */ }
        finally{if(!sent)queued.set(false);}
    }
    private static void fail(Throwable error) {
        if(disabled)return;
        disabled=true;shown=false;
        System.err.println("[DASHBOARD] Disabled: "+error);
        try{animate(false);}catch(Throwable ignored){}
        try{AppEntries.remove();}catch(Throwable ignored){}
        try{LiveReadings.want(false);}catch(Throwable ignored){}
        try{ClimateControl.want(false);}catch(Throwable ignored){}
        try{ModeControl.want(false);}catch(Throwable ignored){}
        try{ChargeControl.want(false);}catch(Throwable ignored){}
        try{AutoMap.want(false);}catch(Throwable ignored){}
        try{MusicControl.want(false);}catch(Throwable ignored){}
        try{ParkingScreen.watch(false);}catch(Throwable ignored){}
        for(WeakReference<DashboardScreen> reference:screens.values()){DashboardScreen screen=reference.get();if(screen!=null)try{screen.hidden();}catch(Throwable ignored){}hide(screen);}
    }
    private static void hide(Container widget){try{if(widget!=null)widget.set_visible(false);}catch(Throwable ignored){}}
    private static <T> T get(Map<ContainerModel,WeakReference<T>> map,ContainerModel root){WeakReference<T> reference=map.get(root);return reference==null?null:reference.get();}
}
