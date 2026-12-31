package moi3.dashboard;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.concurrent.Executor;

/** Which look and which theme the owner chose. Small file with both keys, read once; an unknown key gives the default. HMI thread. */
final class ThemeChoice {
    private final Path file;private final Executor writer;
    /** Without a file nothing is read or stored: for previews and tests. */
    ThemeChoice(){this(null,null);}
    ThemeChoice(Path file,Executor writer) {
        this.file=file;this.writer=writer;if(file==null)return;
        Look.now=Look.ALL[0];Theme.now=Theme.ALL[0];
        try {
            if(!Files.isRegularFile(file,LinkOption.NOFOLLOW_LINKS)||Files.size(file)>64)return;
            String[] keys=new String(Files.readAllBytes(file),StandardCharsets.US_ASCII).trim().split(" ");
            // Before there were looks the file had one word, and two themes had another name.
            if(keys.length==1)keys=keys[0].equals("modern")?new String[]{"modern","graphite"}:new String[]{"sport",keys[0].equals("sport")?"red":keys[0]};
            if(keys.length!=2)return;
            for(Look look:Look.ALL)if(look.key.equals(keys[0]))Look.now=look;
            for(Theme theme:Theme.ALL)if(theme.key.equals(keys[1]))Theme.now=theme;
        }catch(IOException|RuntimeException error){System.err.println("[DASHBOARD] theme not read: "+error);}
    }
    private static ThemeChoice saved;
    static ThemeChoice saved(){if(saved==null)saved=new ThemeChoice(Storage.TRIPS.resolve("theme"),Storage.WRITER);return saved;}
    /** Next or previous one, around the end. Shows with the next frame; the file follows on its own thread. */
    void theme(int by){Theme.now=turn(Theme.ALL,Theme.now,by);write();}
    void look(int by){Look.now=turn(Look.ALL,Look.now,by);write();}
    private static <T> T turn(T[] all,T now,int by){return all[Math.floorMod(java.util.Arrays.asList(all).indexOf(now)+by,all.length)];}
    private void write() {
        if(file==null)return;
        final String text=Look.now.key+" "+Theme.now.key+"\n";
        writer.execute(()->{
            Path next=file.resolveSibling("theme.new");
            try{Files.createDirectories(file.getParent());Files.write(next,text.getBytes(StandardCharsets.US_ASCII));Files.move(next,file,StandardCopyOption.REPLACE_EXISTING,StandardCopyOption.ATOMIC_MOVE);}
            catch(IOException|RuntimeException error){System.err.println("[DASHBOARD] theme not saved: "+error);}
        });
    }
}
