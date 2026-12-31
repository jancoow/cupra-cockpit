package moi3.dashboard;

/**
 * Opens the dashboard once after every start of the car, as soon as Home has been free for a moment. Pure, so it is tested offline.
 * A start counts as failed until the dashboard has been on screen for a few seconds; after three of those in a row, which only a crash
 * can cause, the setting switches itself off.
 */
final class AutoOpen {
    static final long QUIET_MS=2000,GOOD_MS=5000,AGAIN_MS=15000,SLEEP_MS=60000,LIMIT_MS=90000;
    static final int TRIES=3,FAILURES=3;
    private final Settings settings;
    private boolean begun,done,proving;private int tries;private long began,slept,free=-1,opened;
    AutoOpen(Settings settings){this.settings=settings;}

    boolean waiting(){return settings.open()&&!done;}
    /**
     * Once per second. now stands still while the unit sleeps with the car; asleep is a clock that runs on, so the difference shows a new
     * start. A correction of the time of day has no influence. True when the dashboard must open now.
     */
    boolean due(long now,long asleep,boolean home,boolean shown) {
        if(!begun||asleep-now-slept>SLEEP_MS) {
            begun=true;began=now;done=false;proving=false;tries=0;free=-1;
            if(settings.open()&&settings.failed()>=FAILURES){System.err.println("[DASHBOARD] Opening at the start switched off after "+settings.failed()+" failed starts");settings.open(false);}
        }
        slept=asleep-now;
        if(proving) {
            if(shown){if(now-opened>=GOOD_MS)end();return false;}
            // Something covered it. That is no failure: nothing crashed.
            settings.failed(0);
            if(now-opened<AGAIN_MS)return false;
            proving=false;if(tries>=TRIES){end();return false;}
        }
        if(shown){done=true;return false;}
        // Later than this the driver is doing something else, and a page that opens by itself would catch a tap.
        if(!settings.open()||done||!home||now-began>LIMIT_MS){free=-1;return false;}
        if(free<0)free=now;
        if(now-free<QUIET_MS)return false;
        free=-1;tries++;proving=true;opened=now;settings.failed(settings.failed()+1);
        return true;
    }
    private void end(){proving=false;done=true;settings.failed(0);}
    /** The owner closed the dashboard: it works, and it stays closed until the next start. */
    void closed(){if(proving)settings.failed(0);proving=false;done=true;}
}
