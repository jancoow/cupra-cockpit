package moi3.dashboard;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.concurrent.Executor;

/** Which block is in each side of the dashboard page and what is in its centre. The owner's choice survives a restart. */
final class Layout {
    static final int DRIVE=0,BATTERY=1,TRIP=2,MUSIC=3,EMPTY=4,ENGINE=5,BLOCKS=6;
    /** The order while swiping; the numbers above are what is stored, so they stay the same. */
    static final int[] ORDER={DRIVE,BATTERY,ENGINE,TRIP,MUSIC,EMPTY};
    static final int FIGURES=0,MAPS=1,PHONE=2,CENTRES=3;
    private static Layout saved;
    private final Path file;private final Executor writer;
    int left=DRIVE,right=BATTERY,centre=FIGURES;
    /** The map or Android Auto over almost the whole screen. */
    boolean wide;

    /** Without a file nothing is stored: for previews and tests. */
    Layout(){this(null,null);}
    Layout(Path file,Executor writer){this.file=file;this.writer=writer;read();}
    /** The one that every dashboard page in the car shares. HMI thread. */
    static Layout saved() {
        if(saved==null)saved=new Layout(Storage.TRIPS.resolve("layout"),Storage.WRITER);
        return saved;
    }
    /** Next or previous block, around the end. */
    void side(boolean driver,int step){if(driver)left=next(left,step);else right=next(right,step);write();}
    void centre(int next){if(next==centre||next<0||next>=CENTRES)return;centre=next;write();}
    void reset(){left=DRIVE;right=BATTERY;centre=FIGURES;wide=false;write();}
    void wide(boolean next){if(next!=wide){wide=next;write();}}
    boolean shows(int block){return left==block||right==block;}
    static int place(int block){for(int i=0;i<BLOCKS;i++)if(ORDER[i]==block)return i;return 0;}
    private static int next(int block,int step){return ORDER[turn(place(block),step,BLOCKS)];}
    static int turn(int value,int step,int count){return Math.floorMod(value+step,count);}

    private void read() {
        if(file==null)return;
        try {
            if(!Files.isRegularFile(file,LinkOption.NOFOLLOW_LINKS)||Files.size(file)>64)return;
            String[] parts=new String(Files.readAllBytes(file),StandardCharsets.US_ASCII).trim().split(" ");
            if(parts.length!=4)return;
            int a=Integer.parseInt(parts[0]),b=Integer.parseInt(parts[1]),c=Integer.parseInt(parts[2]),d=Integer.parseInt(parts[3]);
            if(a<0||a>=BLOCKS||b<0||b>=BLOCKS||c<0||c>=CENTRES||d<0||d>1)return;
            left=a;right=b;centre=c;wide=d==1;
        }catch(IOException|RuntimeException error){System.err.println("[DASHBOARD] layout not read: "+error);}
    }
    private void write() {
        if(file==null)return;
        final String text=left+" "+right+" "+centre+" "+(wide?1:0)+"\n";
        writer.execute(()->{
            Path next=file.resolveSibling("layout.new");
            try{Files.createDirectories(file.getParent());Files.write(next,text.getBytes(StandardCharsets.US_ASCII));Files.move(next,file,StandardCopyOption.REPLACE_EXISTING,StandardCopyOption.ATOMIC_MOVE);}
            catch(IOException|RuntimeException error){System.err.println("[DASHBOARD] layout not saved: "+error);}
        });
    }
}
