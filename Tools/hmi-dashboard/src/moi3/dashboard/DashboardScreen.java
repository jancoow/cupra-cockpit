package moi3.dashboard;

import de.vw.mib.event.HMIEvent;
import de.vw.mib.event.TouchEvent;
import de.vw.mib.graphics.Graphics3D;
import de.vw.mib.graphics.Rectangle;
import de.vw.mib.widgets.Canvas;
import de.vw.mib.widgets.Container;
import de.vw.mib.widgets.DynamicImage;
import de.vw.mib.widgets.controller.AbstractWidgetController;
import de.vw.mib.widgets.models.ViewModel;
import de.vw.mib.widgets.models.WidgetModel;
import de.vw.mib.widgets.params.ContainerParams;
import de.vw.mib.widgets.params.DynamicImageParams;
import de.vw.mib.widgets.ui.ContainerUI;
import de.vw.mib.widgets.ui.DynamicImageUI;
import org.dsi.ifc.global.ResourceLocator;

/** Opaque full-screen overlay: one page above the shared navigation. It owns every touch while it is open. */
final class DashboardScreen extends Container {
    static final int MAIN=0,TRIPS=1;
    private static final long REPEAT_MS=200;
    /** In the order of the pages; the last one closes. */
    private static final String[] LABELS={
        "Cockpit",
        "Trips",
        "Settings",
        "Close"};
    private static final int CLOSE=LABELS.length-1,CELL=Painter.WIDTH/LABELS.length;static final int SETTINGS=CLOSE-1;
    private static long lastClick=Long.MIN_VALUE/2;
    private final Page[] pages;private final Runnable close,tripsOpened;private final float scale;private Canvas map,phone;private final DynamicImage[] covers=new DynamicImage[2];private final String[] coverNames={"",""};private boolean coversFailed,placedWide;private long phoneTried=Long.MIN_VALUE/2;
    private final FrameCheck check=new FrameCheck();private long drawn,requested;
    private int selected;private Readings readings=Readings.EMPTY;
    private volatile long painted;private volatile Throwable failure;

    DashboardScreen(int width,int height,Page[] pages,Runnable tripsOpened,Runnable close) {
        this.pages=pages;this.tripsOpened=tripsOpened;this.close=close;
        scale=Math.min(width/(float)Painter.WIDTH,height/(float)Painter.HEIGHT);
        ContainerParams params=new ContainerParams();params.width=width;params.height=height;params.layoutable=false;
        init(params,"Dashboard_Screen",0);setUI(new UI());setController(new Touch());
    }
    /** Shown instead of the pages, without the navigation; a tap closes it. Null for the normal pages. */
    private Page last;
    /** A tap on a button of the last page keeps that page open. */
    Runnable stay=()->{};
    void goodbye(Page page){if(page==last)return;last=page;drawn=0;repaint();}
    private Page page(){return last!=null?last:pages[selected];}
    /** While a picture lies over the page its figures change less often, because every change draws the whole screen again and Android Auto has to share the unit. */
    private static final long BEHIND_MAP_MS=500,BEHIND_PHONE_MS=1000;private long lost;
    static long now(){return System.nanoTime()/1000000;}
    /** The unit can deliver one tap twice; only the first counts. */
    static boolean firstClick(){long now=now();boolean first=now-lastClick>=REPEAT_MS;if(first)lastClick=now;return first;}
    /** A picture is shown and the figures around it were drawn a moment ago, so new readings would not be used yet. */
    boolean calm(long now){return last==null&&now-requested<(phone!=null?BEHIND_PHONE_MS:map!=null?BEHIND_MAP_MS:0);}
    void refresh(Readings next) {
        readings=next;
        DashboardPage main=page() instanceof DashboardPage?(DashboardPage)page():null;boolean wanted=main!=null&&main.mapSelected();AutoMap.want(wanted);MusicControl.want(main!=null&&main.musicShown());
        boolean wide=main!=null&&main.wide();
        // The picture cannot change its size: it is given back and taken again at the new size.
        if(wide!=placedWide){map(false);phone(false);placedWide=wide;}
        phone(main!=null&&main.phoneSelected());
        map(wanted&&phone==null&&AutoMap.available()&&AutoMap.sourceReady());
        covers(main);
        // Painting is the expensive part, so it happens only for a visible change, and once a second as a sign of life.
        long now=now();if(calm(now))return;
        check.begin();page().draw(check,readings);long frame=check.result()*31+selected;
        if(frame!=drawn||now-requested>=1000){drawn=frame;requested=now;repaint();}
    }
    /** The factory map widget exists only while the map is on screen, so it cannot hold on to the picture otherwise. */
    private void map(boolean show) {
        if(show==(map!=null))return;
        if(show) {
            map=AutoMap.canvas(scale,placedWide);children();map.init(getView());map.activate();map.set_visible(true);
            // A Canvas switches its source on when the view is entered, and Home already was. It stays on afterwards: the Navigation tile uses the same source.
            map.enableDisplayable();
        }else{Canvas old=map;map=null;AutoMap.release(old);children();}
    }
    private static final long LOST_MS=1500;
    /** The full Android Auto screen. It is given back as soon as it is not wanted or the phone is gone. */
    private void phone(boolean show) {
        if(phone!=null) {
            // One missing answer is not a lost phone: giving the picture back and taking it again costs a second of black screen.
            boolean there=AutoScreen.canStay();if(there)lost=0;else if(lost==0)lost=now();
            if(show&&(there||now()-lost<LOST_MS))return;
            PictureLog.event(show?"Android Auto lost: "+AutoScreen.why():"Android Auto put away");lost=0;
            Canvas old=phone;phone=null;phoneTried=now();
            try{AutoScreen.release(old);}finally{children();}
            return;
        }
        // One try per second: the factory must have let go of the picture first.
        if(!show||now()-phoneTried<1000)return;
        phoneTried=now();map(false);
        if(!AutoScreen.canShow())return;
        Canvas next=AutoScreen.canvas(scale,placedWide);if(next==null)return;
        phone=next;children();next.init(getView());next.activate();
        if(AutoScreen.show(next))PictureLog.event("Android Auto shown");else{PictureLog.event("Android Auto refused");phone=null;try{AutoScreen.release(next);}finally{children();}}
    }
    /** Everything that lies over the page now. */
    private void children() {
        java.util.List<WidgetModel> list=new java.util.ArrayList<WidgetModel>();
        for(WidgetModel widget:new WidgetModel[]{covers[0],covers[1],map,phone})if(widget!=null)list.add(widget);
        setChildren(list.toArray(new WidgetModel[0]));
    }
    /** The factory's own widget loads a cover outside the HMI thread, by the route for pictures that do not belong to the skin. One failure ends covers, not the page. */
    private void covers(DashboardPage main) {
        if(coversFailed)return;
        try{for(int side=0;side<2;side++)cover(side,main!=null&&(side==0?main.coverLeft():main.coverRight())?main.cover():"",main==null?"":main.song());}
        catch(Exception|LinkageError error) {
            coversFailed=true;System.err.println("[DASHBOARD] covers off: "+error.getClass().getName());
            for(int side=0;side<2;side++)try{cover(side,"","");}catch(Exception|LinkageError ignored){covers[side]=null;}
            children();
        }
    }
    private void cover(int side,String address,String song) {
        // The phone may use one address for every song.
        String name=address.isEmpty()?"":address+"\n"+song;if(name.equals(coverNames[side]))return;
        coverNames[side]=name;DynamicImage old=covers[side];
        if(old!=null){covers[side]=null;old.set_visible(false);children();old.deActivate();old.deInit();}
        if(address.isEmpty())return;
        DynamicImageParams params=new DynamicImageParams();
        params.x=Math.round((DashboardPage.COVER_X+side*DashboardPage.RIGHT_SIDE)*scale);params.y=Math.round(DashboardPage.COVER_Y*scale);params.width=params.height=Math.round(DashboardPage.COVER*scale);
        params.layoutable=false;params.imageResource=new ResourceLocator(address);
        DynamicImage next=new DynamicImage();next.init(params,"Dashboard_Cover_"+side,0);next.setUI(new DynamicImageUI());
        covers[side]=next;children();next.init(getView());next.activate();next.set_visible(true);
    }
    /** Called when the overlay closes. */
    void hidden() {
        phone(false);covers(null);
        AutoMap.want(false);MusicControl.want(false);map(false);drawn=0;
    }
    long painted(){return painted;}
    Throwable failure(){return failure;}

    /** Shows a page by its place in the navigation bar. */
    void select(int page){if(page>=0&&page<pages.length){selected=page;if(page==TRIPS)tripsOpened.run();}}
    private void tap(float x,float y) {
        if(last!=null){if(last.tap(x,y)){stay.run();repaint();}else close.run();return;}
        if(y<Style.NAVIGATION_TOP||wide()){pages[selected].tap(x,y);repaint();return;}
        int cell=Math.max(0,Math.min(CLOSE,(int)(x/CELL)));
        if(cell==CLOSE){close.run();return;}
        select(cell);
        repaint();
    }
    private boolean wide(){return last==null&&pages[selected] instanceof DashboardPage&&((DashboardPage)pages[selected]).wide();}
    static void navigation(Painter p,int selected) {
        p.rect(0,Style.NAVIGATION_TOP,Painter.WIDTH,Painter.HEIGHT-Style.NAVIGATION_TOP,Look.now.slanted?Theme.now.panel:Theme.now.background);
        for(int i=0;i<LABELS.length;i++) {
            if(i==selected&&i<CLOSE&&!Look.now.bare)if(Look.now.round)Style.round(p,i*CELL+75,Style.NAVIGATION_TOP+7,CELL-150,48,24,Theme.now.button);else p.rect(i*CELL+40,Painter.HEIGHT-6,CELL-80,4,Theme.now.accent);
            p.text(T.t(LABELS[i]),i*CELL+CELL/2f,Style.NAVIGATION_TOP+17,30,Painter.CENTER,i==selected&&i<CLOSE?Theme.now.text:Theme.now.muted);
        }
    }
    private final class Touch extends AbstractWidgetController {
        private final TapFilter filter=new TapFilter();private final Swipe swipe=new Swipe();
        public boolean consumeHMIEvent(HMIEvent event,String name){return false;}
        public boolean consumeTouchEvent(TouchEvent event) {
            if(failure!=null)return false;
            if(phone!=null&&AutoScreen.touch(phone,event))return true;
            try {
                float x=(event.getX()-getAbsX())/scale,y=(event.getY()-getAbsY())/scale;
                int step=swipe.step(event.getType(),x,y);
                if(step!=0&&last==null&&swipe.y<Style.NAVIGATION_TOP&&pages[selected] instanceof DashboardPage&&((DashboardPage)pages[selected]).swipe(swipe.x,swipe.y,step))refresh(readings);
                if(step!=0)filter.cancel(); // One touch is a swipe or a tap, never both.
                if(filter.tap(event.getType(),x,y)&&firstClick()){tap(filter.x,filter.y);lastClick=now();}
            }
            catch(Throwable error){failure=error;}
            return true;
        }
    }
    private final class UI extends ContainerUI {
        private final NativePainter painter=new NativePainter();
        public void deInit(){painter.dispose();super.deInit();}
        public void paint(Graphics3D graphics,ViewModel view,WidgetModel widget,Rectangle clip,Rectangle bounds,boolean debug,float alpha,int effect) {
            if(failure!=null)return;
            try {
                painter.begin(graphics,alpha,scale);
                painter.rect(0,0,get_width()/scale,get_height()/scale,Theme.now.background);
                page().draw(painter,readings);if(last==null&&!wide())navigation(painter,selected);
                painter.end();painted=now();
                super.paint(graphics,view,widget,clip,bounds,debug,alpha,effect); // The map lies on top of the page.
                Canvas picture=phone!=null?phone:map;
                if(picture!=null&&!wide()){painter.begin(graphics,alpha,scale);DashboardPage.corners(painter,picture.get_x()/scale,picture.get_y()/scale,picture.get_width()/scale,picture.get_height()/scale);painter.end();}
            } catch(Throwable error){failure=error;} // Nothing may leave paint; the module hides the overlay on its next refresh.
        }
    }
}
