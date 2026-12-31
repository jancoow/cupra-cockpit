package moi3.dashboard;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.concurrent.Executor;

/** The owner's own prices in cents, 0 when not set, and what a trip costs with them. Small file, read once. HMI thread. */
final class Prices {
    static final int KWH=0,LITRE=1,MAX=500;
    /** Where the first tap starts, so that nobody has to count up from zero. */
    private static final int[] START={30,200};
    private final Path file;private final Executor writer;private final int[] cents=new int[2];
    /** Without a file nothing is stored: for previews and tests. */
    Prices(){this(null,null);}
    Prices(Path file,Executor writer) {
        this.file=file;this.writer=writer;if(file==null)return;
        try {
            if(!Files.isRegularFile(file,LinkOption.NOFOLLOW_LINKS)||Files.size(file)>64)return;
            String[] p=new String(Files.readAllBytes(file),StandardCharsets.US_ASCII).trim().split(" ");
            if(p.length!=2)return;
            int kwh=Integer.parseInt(p[0]),litre=Integer.parseInt(p[1]);
            if(kwh>=0&&kwh<=MAX&&litre>=0&&litre<=MAX){cents[KWH]=kwh;cents[LITRE]=litre;}
        }catch(IOException|RuntimeException error){System.err.println("[DASHBOARD] prices not read: "+error);}
    }
    private static Prices saved;
    static Prices saved(){if(saved==null)saved=new Prices(Storage.TRIPS.resolve("prices"),Storage.WRITER);return saved;}
    int cents(int kind){return cents[kind];}
    boolean set(){return cents[KWH]>0||cents[LITRE]>0;}
    void change(int kind,int by) {
        cents[kind]=cents[kind]==0?by>0?START[kind]:0:Math.max(0,Math.min(MAX,cents[kind]+by));
        if(file==null)return;
        final String text=cents[KWH]+" "+cents[LITRE]+"\n";
        writer.execute(()->{
            Path next=file.resolveSibling("prices.new");
            try{Files.createDirectories(file.getParent());Files.write(next,text.getBytes(StandardCharsets.US_ASCII));Files.move(next,file,StandardCopyOption.REPLACE_EXISTING,StandardCopyOption.ATOMIC_MOVE);}
            catch(IOException|RuntimeException error){System.err.println("[DASHBOARD] prices not saved: "+error);}
        });
    }
    /** Euros, or NaN when a price is missing for something that was used, or when the car gave no reading: never too low without saying so. */
    double cost(double kwh,double litres) {
        if(!set())return Double.NaN;
        double electric=part(kwh,cents[KWH]),petrol=part(litres,cents[LITRE]);return electric+petrol;
    }
    private static double part(double amount,int cents){return Double.isNaN(amount)?Double.NaN:amount<.005?0:cents==0?Double.NaN:amount*cents/100;}
    static String euros(double value){return Double.isNaN(value)?"-":"€"+String.format(java.util.Locale.ROOT,"%.2f",value);}
}
