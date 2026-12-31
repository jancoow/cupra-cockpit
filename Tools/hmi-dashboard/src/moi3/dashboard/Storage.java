package moi3.dashboard;

import java.nio.file.*;
import java.util.concurrent.*;

/** The two folders of the add-ons on the head unit, and one quiet thread for small files, so the HMI thread never waits for storage. */
final class Storage {
    private static final Path ROOT=Boolean.getBoolean("moi3.oncar")?Paths.get("/vw"):Paths.get(System.getProperty("moi3.local.root",""),"tmp");
    /** Trips and settings; the same folder as moi3.trip.TripModule. */
    static final Path TRIPS=ROOT.resolve("moi3-hmi-trips");
    /** Logs; the trip recorder copies files named observations-... to a USB stick. */
    static final Path OBSERVATIONS=ROOT.resolve("moi3-hmi-observations");
    static final Executor WRITER=Executors.newSingleThreadExecutor(task->{Thread thread=new Thread(task,"hmi-dashboard-files");thread.setDaemon(true);thread.setPriority(Thread.MIN_PRIORITY);return thread;});
    private Storage(){}
}
