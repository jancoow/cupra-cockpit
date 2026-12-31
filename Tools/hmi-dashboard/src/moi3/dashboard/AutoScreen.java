package moi3.dashboard;

import de.vw.mib.asl.clientapi.smartphoneintegration.baseservice.SmartphoneIntegrationBaseApi;
import de.vw.mib.asl.framework.api.displaymanagement.ASLDisplaymanagementFactory;
import de.vw.mib.asl.framework.internal.framework.ServiceManager;
import de.vw.mib.event.FocusResponseHandler;
import de.vw.mib.event.TouchEvent;
import de.vw.mib.log4mib.LogMessage;
import de.vw.mib.widgets.Canvas;
import de.vw.mib.widgets.controller.DefaultTouchAreaController;
import de.vw.mib.widgets.models.CanvasModel;
import de.vw.mib.widgets.models.TouchAreaModel;
import de.vw.mib.widgets.params.CanvasParams;
import de.vw.mib.widgets.ui.CanvasUI;
import generated.de.vw.mib.asl.internal.ListManager;
import generated.de.vw.mib.asl.internal.androidauto.transformer.AndroidAutoStreamParametersCollector;

/**
 * Shows the normal Android Auto screen (displayable 59) with touch, the way the factory view ANDROIDAUTO_MAIN does.
 * The factory gives the phone video focus when displayable 59 is shown and takes it back when it is hidden, so this class never asks for focus.
 * All methods run on the HMI event thread. A widget with its own controller hides its children from touch, so the parent must call touch().
 */
final class AutoScreen {
    /** Room on the page; the picture is centred in it with its own proportions (1560 x 700 becomes 952 x 427). */
    static final int[] ROOM={296,64,968,502},WIDE={130,0,1300,700};
    private static final int SOURCE=CanvasModel.DISPLAYABLE_EXTERNAL_SMARTPHONE,SHOWN_ID=4; // DisplayableServiceImpl maps 59 to 4.
    private static final int STREAM_PARAMETERS=2910006,ANDROID_AUTO=0;
    /** The name under which AndroidAutoTarget registers its touch consumer (also published as ASL property 2910072). */
    private static final String TOUCH_TARGET="de.vw.mib.asl.internal.androidauto.target";
    private AutoScreen(){}

    /** Before showing: Android Auto is connected, its picture size is known and no factory view is using the picture. */
    static boolean canShow() {
        try{return stream()!=null&&connected()&&!ASLDisplaymanagementFactory.getDisplaymanagementApi().getDisplayableService().isDisplayableShown(SHOWN_ID);}
        catch(Throwable unavailable){return false;}
    }
    /** While shown: release the widget as soon as this is false, otherwise a reconnected phone gets no video focus. */
    static boolean canStay(){try{return stream()!=null&&connected();}catch(Throwable unavailable){return false;}}
    /** For the log: which of the two conditions is missing. */
    static String why(){try{return connected()?stream()==null?"no picture size":"back again":"phone not connected";}catch(Throwable error){return error.getClass().getSimpleName();}}
    private static boolean connected() {
        SmartphoneIntegrationBaseApi api=ServiceManager.aslClientAPIRegistry.getAPI(SmartphoneIntegrationBaseApi.class,0);
        return api!=null&&api.attributes().isConnectionMethodValid()&&api.attributes().getConnectionMethod()==ANDROID_AUTO;
    }
    /** Size and offset of the picture as negotiated with the phone; the factory view uses the same values. */
    private static AndroidAutoStreamParametersCollector stream() {
        Object row=ListManager.getGenericASLList(STREAM_PARAMETERS).getRowItem(0);
        if(!(row instanceof AndroidAutoStreamParametersCollector))return null;
        AndroidAutoStreamParametersCollector s=(AndroidAutoStreamParametersCollector)row;
        return s.androidauto_width>=400&&s.androidauto_width<=1920&&s.androidauto_height>=240&&s.androidauto_height<=1080?s:null;
    }
    /** Largest undistorted size inside the room. */
    static int[] fit(int[] room,int width,int height) {
        float scale=Math.min(room[2]/(float)width,room[3]/(float)height);
        return new int[]{Math.round(width*scale),Math.round(height*scale)};
    }

    /** Creates the hidden widget, or null when there is no picture. The parent adds, initialises and activates it, then calls show(). */
    static Canvas canvas(float scale,boolean wide) {
        try {
            AndroidAutoStreamParametersCollector s=stream();if(s==null)return null;
            int[] room=wide?WIDE:ROOM,size=fit(room,s.androidauto_width,s.androidauto_height);
            CanvasParams p=new CanvasParams();p.layoutable=false;
            p.x=Math.round((room[0]+(room[2]-size[0])/2f)*scale);p.y=Math.round((room[1]+(room[3]-size[1])/2f)*scale);p.width=Math.round(size[0]*scale);p.height=Math.round(size[1]*scale);
            p.displayable=SOURCE;p.displayableWidth=s.androidauto_width;p.displayableHeight=s.androidauto_height;
            p.displayableOffsetX=s.androidauto_offset_x;p.displayableOffsetY=s.androidauto_offset_y;
            p.aspectratio=CanvasModel.ASPECT_RATIO_AUTO;p.scalemode=CanvasModel.SCALEMODE_ASPECT_RATIO;
            p.touchTarget=TOUCH_TARGET;p.touchTargetType=TouchAreaModel.TOUCH_TARGET_TYPE_INTERNAL;
            Canvas canvas=new Canvas();canvas.init(p,"Dashboard_AndroidAuto",0);canvas.setUI(new CanvasUI());canvas.setController(new Touch());canvas.set_visible(false);return canvas;
        }catch(Throwable unavailable){return null;}
    }
    /**
     * Shows an activated widget. A Canvas enables its source by itself only when its view is entered after the Canvas was added; Home is
     * already open here, so the source is enabled explicitly. The factory still disables it when Home is left.
     */
    static boolean show(Canvas canvas) {
        try {
            canvas.set_visible(true);
            if(!canvas.isDisplayableEnabled())canvas.enableDisplayable();
            return canvas.isDisplayableEnabled();
        }catch(Throwable unavailable){return false;}
    }
    /** Offers a touch to the picture; true when the picture used it. The factory widget converts it to phone coordinates. */
    static boolean touch(Canvas canvas,TouchEvent event) {
        if(canvas==null||!(canvas.getController() instanceof Touch))return false;
        Touch touch=(Touch)canvas.getController();
        int x=event.getX()-canvas.getAbsX(),y=event.getY()-canvas.getAbsY();
        boolean inside=x>=0&&y>=0&&x<canvas.get_width()&&y<canvas.get_height();
        return (inside||touch.fingers>0)&&touch.consumeTouchEvent(event);
    }
    /** Ends a touch, hides the picture (which returns the video focus) and frees the widget. Every step runs, also after an error. */
    static void release(Canvas canvas) {
        if(canvas==null)return;
        try{if(canvas.getController() instanceof Touch)((Touch)canvas.getController()).cancel();}catch(Throwable ignored){}
        try{canvas.set_visible(false);}catch(Throwable ignored){}
        try{canvas.deActivate();}catch(Throwable ignored){}
        try{canvas.deInit();}catch(Throwable ignored){}
    }

    /** Factory touch handling that only lets complete gestures through: a press first, then moves, then one end. */
    private static final class Touch extends DefaultTouchAreaController {
        private int fingers;
        public boolean consumeTouchEvent(TouchEvent event) {
            try {
                switch(event.getType()) {
                    case TouchEvent.PRESS: if(fingers==1)cancel();fingers=1;break; // After two fingers this means that one was lifted.
                    case TouchEvent.PRESS2: if(fingers==2)cancel();fingers=2;break;
                    case TouchEvent.DRAG: case TouchEvent.FLICK: if(fingers!=1)return true;break;
                    case TouchEvent.RAW2: case TouchEvent.RAW2PLUS: if(fingers!=2)return true;break;
                    case TouchEvent.RELEASE: case TouchEvent.CLICK: case TouchEvent.CANCEL: if(fingers==0)return true;fingers=0;break;
                    default: return true; // Derived gestures; the phone recognises its own.
                }
                super.consumeTouchEvent(event);
            }catch(Throwable error){cancel();}
            return true;
        }
        void cancel() {
            if(fingers==0)return;
            fingers=0;
            try{super.consumeTouchEvent(new Cancel());}catch(Throwable ignored){}
        }
    }
    private static final class Cancel implements TouchEvent {
        public int getType(){return CANCEL;}
        public int getX(){return 0;}
        public int getY(){return 0;}
        public int getZDelta(){return 0;}
        public int getGestureParam1(){return 0;}
        public int getGestureParam2(){return 0;}
        public int getTimestamp(){return (int)DashboardScreen.now();}
        public void setCoordinates(int x,int y){}
        public void toString(LogMessage message){}
        public String getId(){return "";}
        public FocusResponseHandler getFocusResponseHandler(){return null;}
    }
}
