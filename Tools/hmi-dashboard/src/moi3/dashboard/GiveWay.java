package moi3.dashboard;

/**
 * Decides when the dashboard makes way for the car's parking and camera screen, and when it returns. The car always comes first. Pure, so
 * it is tested offline. Unknown counts as "no camera", because the dashboard would otherwise never open.
 */
final class GiveWay {
    static final long BACK_MS=1000;
    private boolean away;private long quiet;

    /** True while the dashboard must be gone. open: the dashboard would be on screen otherwise. */
    boolean away(boolean open,boolean camera,long now) {
        if(!open){away=false;return false;}
        if(camera){away=true;quiet=now;}
        else if(away&&now-quiet>=BACK_MS)away=false;
        return away;
    }
}
