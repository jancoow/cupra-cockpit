package moi3.dashboard;

/**
 * When the ignition goes off while the dashboard is open, a last page with the trip is shown for a moment. Then the dashboard closes, so
 * that the car can show its own screen and go to sleep. Pure, so it is tested offline. An unknown ignition changes nothing.
 */
final class Goodbye {
    static final long SHOW_MS=20000,BACK_MS=600000;
    enum Step{NONE,SHOW,CLOSE,BACK}
    private boolean on,showing,left;private long since;

    boolean showing(){return showing;}
    /** now must run on while the unit sleeps: after a night nothing opens by itself, that is what the setting is for. */
    Step next(Boolean ignition,boolean open,long now) {
        if(ignition==null)return showing&&now-since>=SHOW_MS?close():Step.NONE;
        if(ignition) {
            boolean back=showing||left&&now-since<BACK_MS;on=true;showing=left=false;
            return back?Step.BACK:Step.NONE;
        }
        if(on){on=false;if(open){showing=left=true;since=now;return Step.SHOW;}}
        return showing&&now-since>=SHOW_MS?close():Step.NONE;
    }
    private Step close(){showing=false;return Step.CLOSE;}
    /** A button on the page was used: time to read the answer. */
    void stay(long now){if(showing)since=now;}
    /** A tap on the page, or the car's camera. */
    void end(){showing=left=false;}
}
