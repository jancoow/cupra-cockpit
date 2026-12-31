package moi3.dashboard;

import com.lge.mib3oi.dsi.base.ServiceManager;
import de.vw.mib.appadapter.webappcontainer.commands.CmdSyncWebAppList;
import de.vw.mib.cio.CioActionParameters;
import de.vw.mib.cio.CioDictionary;
import de.vw.mib.cio.CioDispatcher;
import de.vw.mib.cio.CioExecutor;
import de.vw.mib.cio.CioIntent;
import de.vw.mib.cio.ContentInformationObject;
import de.vw.mib.event.dispatcher.FrameworkEventDispatcher;
import de.vw.mib.graphics.image.spi.ImageSPI;
import de.vw.mib.graphics.image.spi.NativeImage;
import de.vw.mib.graphics.image.spi.NativeImageHeader;
import de.vw.mib.widgets.models.WidgetModel;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.io.InputStream;
import java.lang.reflect.Field;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.nio.ByteBuffer;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.Set;
import java.util.Timer;
import java.util.TimerTask;
import java.util.zip.InflaterInputStream;
import org.osgi.framework.ServiceReference;

/**
 * "Cockpit" and "Trip logbook" in the factory main menu, registered the way CmdSyncWebAppList registers a web app: a clone of
 * the factory menu template. The menu rebuilds its own list; no menu order or favourite is written.
 */
final class AppEntries {
    private static final String CLASS="MenuAction",USAGE="SEAT-WebappMainMenu",BAR_USAGE="SEAT-WebappMenuBar",HOME="SEATDesktopAppLayout",MENU="vSEATMainMenu";
    private static final long POLL_MS=200,OPEN_TIMEOUT_MS=5000;
    // The internal names stay as they are: the bottom bar remembers its buttons by them.
    private static final Entry RACE=new Entry("Moi3DashboardRace","Cockpit","moi3-dashboard-icon:race","icon-race.png");
    private static final Entry TRIPS=new Entry("Moi3DashboardTrips","Trip logbook","moi3-dashboard-icon:trips","icon-trips.png");
    private static final Entry[] ENTRIES={RACE,TRIPS};
    private static final Order order=new Order();
    private static final Pending pending=new Pending();
    private static volatile boolean disabled;private static boolean barFailed;
    private static Timer timer;
    private AppEntries(){}

    /** The entries that are shown now, in their order. */
    private static long[] own() {
        long[] ids=new long[ENTRIES.length];int count=0;
        for(Entry entry:ENTRIES)if(entry.open!=null)ids[count++]=entry.cio.getCioIntentId();
        return Arrays.copyOf(ids,count);
    }
    /** Call once per second on the HMI thread. An entry without an action is not shown. */
    static void tick(Runnable openRace,Runnable openTrips) {
        if(disabled)return;
        try {
            RACE.open=openRace;TRIPS.open=openTrips;
            CioDictionary dictionary=service(CioDictionary.class);if(dictionary==null)return;
            if(RACE.cio==null||TRIPS.cio==null) {
                ContentInformationObject template=CmdSyncWebAppList.mSeatMenuActionTemplate;
                if(template==null)return; // The web app container has not been started yet.
                if(!(template instanceof CioIntent)||!CLASS.equals(template.getCioIntentClass())||!USAGE.equals(((CioIntent)template).getUsage()))
                    throw new IllegalStateException("Unexpected main menu template: "+template);
                if(de.vw.mib.graphics.image.internal.ServiceManager.imageSPI==null)return;
                Icons.install();
                for(Entry entry:ENTRIES)if(entry.cio==null)entry.create(template);
            }
            for(Entry entry:ENTRIES)if(entry.open==null){if(entry.cio.isRegistered())entry.cio.unregister();}else if(!entry.cio.isRegistered()){entry.cio.register();System.err.println("[DASHBOARD] Main menu entry registered: "+entry.label);}
            bar();
            CioIntent[] intents=dictionary.getCioIntents(CLASS,USAGE);
            long[] ids=new long[intents.length];for(int i=0;i<ids.length;i++)ids[i]=intents[i].getCioIntentId();
            // A web app that the factory adds later would come after these entries: move them back to the end, never under a finger.
            if(order.misplaced(ids,own())&&!visible(MENU)) {
                order.attempted(ids);
                for(Entry entry:ENTRIES)if(entry.cio.isRegistered())entry.cio.unregister();
                for(Entry entry:ENTRIES)if(entry.open!=null)entry.cio.register();
            }
        } catch(Exception|LinkageError error){fail(error);}
    }
    /**
     * The editor of the bottom bar offers its own kind of entry, which the factory also registers for every web app. The bar stores
     * only numbers of entries and skips unknown ones, so a missing entry leaves the other buttons alone.
     */
    private static void bar()throws Exception {
        ContentInformationObject template=CmdSyncWebAppList.mSeatMenuBarActionTemplate;
        if(barFailed||template==null)return;
        try {
            if(!(template instanceof CioIntent)||!BAR_USAGE.equals(((CioIntent)template).getUsage()))throw new IllegalStateException("Unexpected bottom bar template: "+template);
            for(Entry entry:ENTRIES) {
                if(entry.open==null){if(entry.bar!=null&&entry.bar.isRegistered())entry.bar.unregister();continue;}
                if(entry.bar==null)entry.bar=entry.copy(template,entry.name); // Same name as in the menu: the bar editor finds it by that.
                if(!entry.bar.isRegistered()){entry.bar.register();System.err.println("[DASHBOARD] Bottom bar entry registered: "+entry.label);}
            }
        }catch(Exception|LinkageError error){barFailed=true;System.err.println("[DASHBOARD] Bottom bar entries not available: "+error);removeBar();}
    }
    private static void removeBar() {
        for(Entry entry:ENTRIES)try{if(entry.bar!=null&&entry.bar.isRegistered())entry.bar.unregister();}
        catch(Exception|LinkageError error){System.err.println("[DASHBOARD] Bottom bar entry not removed: "+error);}
    }
    /** Takes the entries out of the menu; the next tick would add them again. */
    static void remove() {
        try{stopTimer();}catch(Exception|LinkageError ignored){}
        pending.clear();removeBar();
        for(Entry entry:ENTRIES)try{if(entry.cio!=null&&entry.cio.isRegistered())entry.cio.unregister();}
        catch(Exception|LinkageError error){System.err.println("[DASHBOARD] Main menu entry not removed: "+error);}
        // Icons stay installed: bitmaps that were handed out must be released through the same object.
    }
    private static void fail(Throwable error) {
        if(disabled)return;
        disabled=true;System.err.println("[DASHBOARD] Main menu entries disabled: "+error);remove();
    }

    /** Runs on the thread of the factory menu adapter, so everything else is handed to the HMI thread. */
    private static void tapped(Entry entry){if(!disabled&&entry.open!=null)post(()->goHome(entry));}
    /** The overlay lies on Home. Leave the menu as SEATHomescreenCioExecutor.showSEATHomeScreen does, then open the page. */
    private static void goHome(Entry entry) {
        CioDictionary dictionary=service(CioDictionary.class);CioDispatcher dispatcher=service(CioDispatcher.class);
        CioIntent home=dictionary==null?null:dictionary.getCioIntent("ShowContent","HMI_SEAT_HOMESCREEN");
        if(home==null||dispatcher==null){System.err.println("[DASHBOARD] Home is not available");return;}
        pending.start(entry.open,now()+OPEN_TIMEOUT_MS);
        dispatcher.dispatch(home,null);
        if(timer==null){timer=new Timer("HMI-dashboard-menu",true);timer.schedule(new TimerTask(){public void run(){post(AppEntries::openWhenHome);}},POLL_MS,POLL_MS);}
    }
    private static void openWhenHome() {
        if(!pending.active()){stopTimer();return;}
        Runnable open=pending.poll(visible(HOME),visible(MENU),now());
        if(!pending.active())stopTimer();
        if(open!=null)open.run();
    }
    private static void stopTimer(){Timer old=timer;timer=null;if(old!=null)old.cancel();}
    private static void post(Runnable work) {
        try {
            FrameworkEventDispatcher dispatcher=service(FrameworkEventDispatcher.class);
            if(dispatcher!=null)dispatcher.invoke(()->{if(!disabled)try{work.run();}catch(Exception|LinkageError error){fail(error);}});
        } catch(Exception|LinkageError error){fail(error);}
    }
    /** Home is shown without the menu. Something else can still lie over it; then the dashboard is not painted and closes again. */
    static boolean homeFree(){return visible(HOME)&&!visible(MENU);}
    private static boolean visible(String name) {
        try {
            ServiceReference reference=ServiceManager.bundleContext.getServiceReference("de.vw.mib.desktop.DesktopManager");
            Object desktop=reference==null?null:ServiceManager.bundleContext.getService(reference);if(desktop==null)return false;
            Method method=desktop.getClass().getMethod("getCurrentViews");method.setAccessible(true);
            Object[] views=(Object[])method.invoke(desktop);if(views==null)return false;
            for(Object view:views)if(view instanceof WidgetModel&&name.equals(((WidgetModel)view).get_name())&&((WidgetModel)view).is_visible())return true;
            return false;
        } catch(ReflectiveOperationException error){throw new IllegalStateException(error);}
    }
    private static <T> T service(Class<T> type) {
        if(ServiceManager.bundleContext==null)return null;
        ServiceReference reference=ServiceManager.bundleContext.getServiceReference(type.getName());
        return reference==null?null:type.cast(ServiceManager.bundleContext.getService(reference));
    }
    private static long now(){return System.nanoTime()/1000000;}

    private static final class Entry implements CioExecutor {
        final String name,label,uri,file;volatile Runnable open;ContentInformationObject cio,bar;
        Entry(String name,String label,String uri,String file){this.name=name;this.label=label;this.uri=uri;this.file=file;}
        /** The clone keeps the class, usage, rank and look of a factory entry; only what a tap does is ours. */
        void create(ContentInformationObject template)throws Exception{cio=copy(template,name);}
        ContentInformationObject copy(ContentInformationObject template,String name)throws Exception {
            ContentInformationObject copy=template.clone(name);
            Field executor=copy.getClass().getDeclaredField("executor");executor.setAccessible(true);executor.set(copy,this);
            if(executor.get(copy)!=this)throw new IllegalStateException("Main menu executor not set");
            copy.setCustomTextOfVisualization(T.t(label));copy.setCustomDynamicImage(uri);
            return copy;
        }
        public void execute(ContentInformationObject source,CioActionParameters parameters){tapped(this);}
        public boolean onCioIntentRegistration(ContentInformationObject source){return ALLOW_REGISTRATION;}
    }

    /** Decides when the entries must move back to the end; one attempt per list, so a ranked factory entry cannot cause a loop. */
    static final class Order {
        private long[] tried;
        boolean misplaced(long[] ids,long... own) {
            boolean last=true;
            for(int k=0;k<own.length;k++) {
                int at=-1;for(int i=0;i<ids.length;i++)if(ids[i]==own[k])at=i;
                if(at<0)return false;
                last&=at==ids.length-own.length+k;
            }
            if(last)return false;
            return tried==null||!Arrays.equals(tried,sorted(ids));
        }
        void attempted(long[] ids){tried=sorted(ids);}
        private static long[] sorted(long[] ids){long[] copy=ids.clone();Arrays.sort(copy);return copy;}
    }

    /** One requested page, opened as soon as Home is shown without the menu, or dropped at the deadline. */
    static final class Pending {
        private Runnable open;private long deadline;
        synchronized void start(Runnable open,long deadline){this.open=open;this.deadline=deadline;}
        synchronized void clear(){open=null;}
        synchronized boolean active(){return open!=null;}
        synchronized Runnable poll(boolean home,boolean menu,long now) {
            Runnable result=home&&!menu?open:null;
            if(result!=null||now-deadline>=0)open=null;
            return result;
        }
    }

    /** Supplies the icons and passes every other image to the previous provider, as TileIcons does for the tile picker. */
    static final class Icons implements InvocationHandler {
        private static boolean installed;
        private final ImageSPI delegate;private final Map<String,Png> icons=new HashMap<String,Png>();
        private final Set<ByteBuffer> owned=Collections.newSetFromMap(new IdentityHashMap<ByteBuffer,Boolean>());
        Icons(ImageSPI delegate)throws IOException {
            this.delegate=delegate;
            for(Entry entry:ENTRIES)try(InputStream input=AppEntries.class.getResourceAsStream(entry.file)) {
                if(input==null)throw new FileNotFoundException(entry.file);
                icons.put(entry.uri,Png.read(input));
            }
        }
        static void install()throws IOException {
            if(installed)return;
            de.vw.mib.graphics.image.internal.ServiceManager.imageSPI=wrap(de.vw.mib.graphics.image.internal.ServiceManager.imageSPI);
            installed=true;
        }
        static ImageSPI wrap(ImageSPI previous)throws IOException {
            return (ImageSPI)Proxy.newProxyInstance(ImageSPI.class.getClassLoader(),new Class<?>[]{ImageSPI.class},new Icons(previous));
        }
        public Object invoke(Object proxy,Method method,Object[] args)throws Throwable {
            String name=method.getName();
            if(args!=null&&args.length>0) {
                Object source=args[0];
                String uri=source instanceof String?(String)source:source instanceof org.dsi.ifc.global.ResourceLocator?((org.dsi.ifc.global.ResourceLocator)source).url:null;
                Png icon=uri==null?null:icons.get(plain(uri));
                if(icon!=null) {
                    if(name.startsWith("getImageHeaderFrom"))return new NativeImageHeader(4,icon.width,icon.height,32,icon.rgba.length,false,false);
                    if(name.startsWith("loadImageFrom")||name.startsWith("loadThumbnailImageFrom"))return image(icon);
                    if(name.startsWith("getExifTagsFrom"))return Collections.emptyMap();
                    throw new IOException("Unsupported icon operation: "+name);
                }
                if("releaseImage".equals(name))synchronized(owned){if(owned.remove(source))return null;}
            }
            try{return method.invoke(delegate,args);}catch(InvocationTargetException error){throw error.getCause();}
        }
        /** The menu's image widget adds the wanted size to the address: "name?width=..." */
        static String plain(String uri){int query=uri.indexOf('?');return query<0?uri:uri.substring(0,query);}
        private NativeImage image(Png icon) {
            ByteBuffer buffer=ByteBuffer.allocateDirect(icon.rgba.length);buffer.put(icon.rgba);buffer.flip();
            synchronized(owned){owned.add(buffer);}
            return new NativeImage(buffer,icon.width,icon.height,NativeImage.FORMAT_RGBA8,false);
        }
    }

    /** The head unit has no ImageIO. Reads 8-bit RGBA PNG without interlacing, which is what the icons are. */
    static final class Png {
        final int width,height;final byte[] rgba;
        private Png(int width,int height,byte[] rgba){this.width=width;this.height=height;this.rgba=rgba;}
        static Png read(InputStream source)throws IOException {
            DataInputStream in=new DataInputStream(source);
            if(in.readLong()!=0x89504e470d0a1a0aL)throw new IOException("Not a PNG");
            int width=0,height=0;ByteArrayOutputStream packed=new ByteArrayOutputStream();
            for(;;) {
                int length=in.readInt(),type=in.readInt();if(length<0||length>1<<20)throw new IOException("PNG chunk");
                byte[] data=new byte[length];in.readFully(data);in.readInt();
                if(type==0x49454e44)break;
                if(type==0x49444154)packed.write(data);
                if(type==0x49484452) {
                    DataInputStream header=new DataInputStream(new ByteArrayInputStream(data));width=header.readInt();height=header.readInt();
                    if(header.readInt()!=0x08060000||header.readByte()!=0||width<1||height<1||width>512||height>512)throw new IOException("PNG format");
                }
            }
            if(width==0)throw new IOException("PNG header");
            int stride=width*4;byte[] out=new byte[stride*height],row=new byte[stride];
            try(DataInputStream pixels=new DataInputStream(new InflaterInputStream(new ByteArrayInputStream(packed.toByteArray())))) {
                for(int y=0;y<height;y++) {
                    int filter=pixels.readUnsignedByte();pixels.readFully(row);
                    for(int x=0,at=y*stride;x<stride;x++,at++) {
                        int left=x<4?0:out[at-4]&255,up=y==0?0:out[at-stride]&255,corner=x<4||y==0?0:out[at-stride-4]&255,add;
                        switch(filter){case 0:add=0;break;case 1:add=left;break;case 2:add=up;break;case 3:add=(left+up)/2;break;case 4:add=paeth(left,up,corner);break;default:throw new IOException("PNG filter");}
                        out[at]=(byte)(row[x]+add);
                    }
                }
            }
            return new Png(width,height,out);
        }
        private static int paeth(int a,int b,int c){int p=a+b-c,x=Math.abs(p-a),y=Math.abs(p-b),z=Math.abs(p-c);return x<=y&&x<=z?a:y<=z?b:c;}
    }
}
