package moi3.dashboard;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;

/** The owner's setting "open when the car starts", with the number of starts that did not go well. Small file, read once. */
final class Settings {
    private final Path file;private final java.util.concurrent.Executor writer;private boolean open;private int failed;
    Settings(Path file,java.util.concurrent.Executor writer) {
        this.file=file;this.writer=writer;
        try {
            if(!Files.isRegularFile(file,LinkOption.NOFOLLOW_LINKS)||Files.size(file)>64)return;
            String[] p=new String(Files.readAllBytes(file),StandardCharsets.US_ASCII).trim().split(" ");
            if(p.length==2&&p[0].matches("[01]")&&p[1].matches("[0-9]")){open="1".equals(p[0]);failed=Integer.parseInt(p[1]);}
        }catch(IOException|RuntimeException error){System.err.println("[DASHBOARD] settings not read: "+error);}
    }
    private static Settings saved;
    static Settings saved() {
        if(saved==null)saved=new Settings(Storage.TRIPS.resolve("settings"),Storage.WRITER);
        return saved;
    }
    boolean open(){return open;}
    int failed(){return failed;}
    void open(boolean on){write(on,0);}
    void failed(int count){if(count!=failed)write(open,Math.min(9,count));}
    /** Takes effect at once; the file follows on its own thread. */
    private void write(boolean nextOpen,int nextFailed) {
        open=nextOpen;failed=nextFailed;
        writer.execute(()->store(nextOpen,nextFailed));
    }
    private void store(boolean nextOpen,int nextFailed) {
        Path next=file.resolveSibling("settings.new");
        try {
            Files.createDirectories(file.getParent());Files.write(next,((nextOpen?1:0)+" "+nextFailed+"\n").getBytes(StandardCharsets.US_ASCII));
            Files.move(next,file,StandardCopyOption.REPLACE_EXISTING,StandardCopyOption.ATOMIC_MOVE);
        }catch(IOException|RuntimeException error){System.err.println("[DASHBOARD] settings not saved: "+error);}
    }
}
