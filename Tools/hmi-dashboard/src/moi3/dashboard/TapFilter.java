package moi3.dashboard;

/** Turns finger events into taps. The unit reports no click when the finger slides a little, so a short slide counts as a tap here. */
final class TapFilter {
    static final float SLIDE=40;
    private static final int RELEASE=0,PRESS=1,CLICK=2,CANCEL=11,PRESS2=6;
    private boolean pressed;private float startX,startY;
    /** The place of the tap is where the finger came down. */
    float x,y;
    void cancel(){pressed=false;}
    /** True when this event completes a tap. A click and a release of the same tap can both arrive; the caller drops the second. */
    boolean tap(int type,float atX,float atY) {
        switch(type) {
            case PRESS: pressed=true;startX=atX;startY=atY;return false;
            case PRESS2: case CANCEL: pressed=false;return false;
            case CLICK: x=pressed?startX:atX;y=pressed?startY:atY;pressed=false;return true;
            case RELEASE:
                boolean tap=pressed&&Math.abs(atX-startX)<=SLIDE&&Math.abs(atY-startY)<=SLIDE;
                pressed=false;x=startX;y=startY;return tap;
            default: return false;
        }
    }
}
