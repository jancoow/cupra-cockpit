package moi3.dashboard;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;

/**
 * Short log for a map or Android Auto picture that drops out or stutters: when it came and went and why, and how long the HMI thread was
 * busy. Only while such a picture is wanted. The trip recorder copies the file to USB. HMI thread, except the writing.
 */
final class PictureLog {
    static final int CAP=60000;static final long SLOW_MS=400,EVERY_MS=60000;
    private static final Path FILE=Storage.OBSERVATIONS.resolve("observations-picture.tsv");
    private static String last="";private static long slowest,count,reported;
    private PictureLog(){}
    static void event(String what){if(what.equals(last))return;last=what;write(what);}
    /** Waiting time of one refresh. At most one line per minute, and none while all goes well. */
    static void delay(long ms) {
        if(ms>=SLOW_MS){slowest=Math.max(slowest,ms);count++;}
        long now=DashboardScreen.now();if(count==0||now-reported<EVERY_MS)return;
        write("slow "+count+" times, longest "+slowest+" ms");reported=now;slowest=count=0;
    }
    private static void write(String what) {
        final String line=System.currentTimeMillis()+"\t"+what+"\n";
        Storage.WRITER.execute(()->{try{append(FILE,line,CAP);}catch(IOException|RuntimeException error){System.err.println("[DASHBOARD] picture log: "+error);}});
    }
    static void append(Path file,String text,long cap)throws IOException {
        Files.createDirectories(file.getParent());boolean more=Files.isRegularFile(file,LinkOption.NOFOLLOW_LINKS)&&Files.size(file)<cap;
        Files.write(file,text.getBytes(StandardCharsets.UTF_8),StandardOpenOption.CREATE,StandardOpenOption.WRITE,more?StandardOpenOption.APPEND:StandardOpenOption.TRUNCATE_EXISTING);
    }
}
