package moi3.dashboard;

/** Recognises one swipe up or down per touch, as soon as the finger has moved far enough. */
final class Swipe {
    static final float FAR=70;
    private static final int RELEASE=0,PRESS=1,DRAG=3,FLICK=4;
    private boolean pressed;
    /** Where the finger came down. */
    float x,y;
    /** 1 for up, -1 for down, 0 for none. Two fingers, or any other event, end the touch. */
    int step(int type,float atX,float atY) {
        if(type==PRESS){pressed=true;x=atX;y=atY;return 0;}
        if(type!=RELEASE&&type!=DRAG&&type!=FLICK){pressed=false;return 0;}
        if(!pressed)return 0;
        float across=Math.abs(atX-x),along=Math.abs(atY-y);
        if(along>=FAR&&along>=1.5f*across){pressed=false;return atY<y?1:-1;}
        if(type==RELEASE)pressed=false;
        return 0;
    }
}
