package moi3.dashboard;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;

/**
 * Reads CAN values that the factory's car interface (carifservice) has already received and decoded. It opens /proc/PID/mem read-only
 * and copies about 3 KB once per second on its own daemon thread. Nothing is written, stopped, attached to or sent, and no message is
 * taken away from a factory program. It runs only while something asks for it, see need().
 *
 * The addresses belong to exactly one build. Before each use it compares the build ids in memory, and in every sample the class
 * pointers, factors and offsets that the factory code itself stores next to each value. A difference stops the reader until a restart.
 */
public final class CanReader {
    /** One decoded value. sure is false when the meaning of the bits is not proven yet; such a value must not be shown as a fact. */
    public static final class Value {
        public final String id,name,unit;public final double value;public final int raw;public final boolean sure;
        /** Time since carifservice last received anything from the car's bus processor. */
        public final long ageMs;
        Value(Field f,int raw,long ageMs){id=f.id;name=f.name;unit=f.unit;this.raw=raw;value=Math.round((raw*(double)f.factor+f.offset)*1000)/1000.0;sure=f.sure;this.ageMs=ageMs;}
    }

    // Firmware 1988, carifservice I2.521.2. Every number below comes from these two files.
    static final String EXE="/lge/app_ro/carif/carifservice",LIB="/libCarSSW_CarFunctionsAdapter.so";
    static final String EXE_ID="2bab9e11650b8f9975951f0efe963fd47802c5d0",LIB_ID="2bc7e106cbb3eb9d1423290d5d424f79082d873d";
    static final int EXE_NOTE=0x2b0,LIB_NOTE=0x1c8;
    /** The number of packets of the bus processor so far, static in carifservice. */
    static final int COUNT=0x1b685d0;
    /** g_pCarFunctionsAdapter in the library; that object holds a pointer to the cache of CAN signals at +8. */
    static final int ADAPTER=0x326c68,ADAPTER_CLASS=0x30ed88,CACHE_SIZE=0xbe0;

    /** A message in the cache: class pointer at "at", then one byte that is 1 while the factory considers the message valid. */
    static final class Message {
        final int can,at,type;
        Message(int can,int at,int type){this.can=can;this.at=at;this.type=type+0x10;}
    }
    /** A signal in the cache: float factor, float offset, raw value. */
    static final class Field {
        final Message message;final String id,name,unit;final int at,size,min,max,guard;final float factor,offset;final boolean sure;
        Field(Message m,String layer,String signal,String name,String unit,int at,int size,double factor,double offset,int min,int max,int guard,boolean sure) {
            message=m;id=layer+"|I-CAN|0x"+Integer.toHexString(m.can).toUpperCase(Locale.ROOT)+"|"+signal;this.name=name;this.unit=unit;this.at=at;this.size=size;
            this.factor=(float)factor;this.offset=(float)offset;this.min=min;this.max=max;this.guard=guard;this.sure=sure;
        }
    }
    private static final Message CLIMATE=new Message(0x1A55552B,0x6b0,0x30eaf0),OUTPUT=new Message(0x147,0x7c8,0x30eb70),ENGINE=new Message(0x107,0x640,0x30eab0),
        GATEWAY=new Message(0x3EA,0x390,0x30e930),ELECTRIC=new Message(0x187,0x830,0x30ebb0),SUPPLY=new Message(0x663,0xc8,0x30e830),DRIVER=new Message(0x3BE,0x758,0x30eb10);
    static final Message[] MESSAGES={CLIMATE,OUTPUT,ENGINE,GATEWAY,ELECTRIC,SUPPLY,DRIVER};
    /** 254 and 255 mean initializing and error in the climate message. */
    private static final int POWER_MAX=253;
    static final Field[] FIELDS={
        new Field(CLIMATE,"CAN","KL_Leistung_Klima_Anf","Climate power requested","W",0x6e8,1,50,0,0,POWER_MAX,0,false),
        new Field(CLIMATE,"CAN","bit40","Climate power, bits 40 to 47","W",0x730,1,50,0,0,POWER_MAX,0,false),
        new Field(CLIMATE,"CAN","bit50","Climate power used","W",0x748,1,50,0,0,POWER_MAX,0,true),
        new Field(CLIMATE,"CAN","Kl_Klima_Aktiv","High-voltage climate active","code",0x718,1,1,0,0,1,0,false),
        new Field(CLIMATE,"CAN","bit28","Climate code, bits 28 to 31","code",0x700,1,1,0,0,15,0,false),
        new Field(CLIMATE,"MCU","KL_Texte","Climate capacity warning","code",0x6c4,1,1,0,0,3,0,true),
        new Field(CLIMATE,"CAN","KL_Temp_Kundenwunsch","Set temperature, driver","C",0x754,1,.5,15,0,61,0,false),
        new Field(OUTPUT,"MCU","MO_Anzeige_Leistung","Displayed drive power","kW",0x7e8,2,.6,0,0,0x7fd,0,true),
        new Field(OUTPUT,"MCU","MO_Anzeige_Drehmoment","Displayed drive torque","Nm",0x7dc,2,1,0,0,0x7fd,0,true),
        new Field(ENGINE,"MCU","MO_Anzeigedrehz","Engine speed","rpm",0x678,2,3,0,0,4093,0,true),
        new Field(ENGINE,"MCU","MO_Ladedruck","Boost pressure","bar",0x684,2,.01,0,1,510,0,true),
        new Field(GATEWAY,"MCU","ESP_Bremsdruck","Brake pressure","bar",0x3a4,2,.3,-30,0,1021,0x3d4,true),
        new Field(GATEWAY,"MCU","MO_Fahrpedalrohwert_01","Accelerator pedal","%",0x3bc,1,.4,0,0,250,0x3ec,true),
        new Field(GATEWAY,"MCU","GE_Sumpftemperatur","Gearbox oil temperature","C",0x3c8,1,1,-58,0,253,0x3e0,true),
        new Field(ELECTRIC,"MCU","EV_Rekuperationsstufe","Recuperation level","code",0x844,1,1,0,0,5,0,true),
        new Field(SUPPLY,"MCU","BEM_UBDM","12 V supply","V",0xdc,1,.05,5,1,254,0,true),
        new Field(DRIVER,"MCU","MO_Fahrer_bremst","Driver brakes","code",0x76c,1,1,0,0,1,0x778,true),
    };
    /**
     * KL_IstLeistung (actual power) is one of two fields: 40 or 50, the first bit in the message. The firmware has no names for them.
     * Settled by two drives: bit 50 went from 0 to 2950 W with the heating, bit 40 stood still at 200 W. 0 would mean: only while both agree.
     */
    static final int ACTUAL_POWER_BIT=50;

    private static final long PERIOD_MS=1000,NEED_MS=6000,FROZEN_MS=5000,RETRY_MS=30000;
    private static final int MAX_FAILURES=10;
    // One reader per HMI process.

    private static final boolean CAR=Boolean.getBoolean("moi3.oncar");
    private static volatile CanReader shared;private static Thread thread;private static volatile long wanted=Long.MIN_VALUE/2;
    /** Keeps the reader running for the next six seconds. Cheap; call it once per second from a visible page or while recording a trip. */
    public static void need() {
        if(!CAR)return;
        wanted=now();
        synchronized(CanReader.class) {
            if(shared==null)shared=new CanReader(Paths.get("/proc"));
            if(thread!=null||shared.dead)return;
            thread=new Thread(CanReader::run,"can-reader");thread.setDaemon(true);thread.setPriority(Thread.MIN_PRIORITY);thread.start();
        }
    }
    /** The last sample, empty when there is none that can be trusted. Never blocks. */
    public static List<Value> values(){CanReader r=current();return r==null?Collections.<Value>emptyList():r.sampled(now());}
    /** Actual power of cooling, heating and thermal management in watts, or null. */
    public static Double climateWatts(){return climateWatts(values());}
    /** One line for the owner. */
    public static String state(){CanReader r=current();return r==null?"off":r.state;}
    private static CanReader current(){return shared;}
    private static long now(){return System.nanoTime()/1000000;}
    private static void run() {
        CanReader r=current();
        try {
            while(true) {
                long start=now();
                if(r.idle(start)) {
                    // Closing touches files, so it stays outside the lock that the HMI thread takes in need().
                    r.close();r.retry=Long.MIN_VALUE/2;
                    synchronized(CanReader.class){if(r.idle(now())){thread=null;return;}}
                }
                r.step(now());
                Thread.sleep(Math.max(1,start+PERIOD_MS-now()));
            }
        }catch(InterruptedException|RuntimeException|Error error) {
            r.close();r.dead=true;r.state="stopped: "+error;
            synchronized(CanReader.class){thread=null;}
        }
    }
    private boolean idle(long now){return dead||now-wanted>NEED_MS;}

    // The reader itself. Only its thread changes it.

    private final Path proc;
    private volatile String state="starting";private volatile List<Value> last=Collections.emptyList();private volatile long lastAt;
    private RandomAccessFile memory;private long exe,lib,retry=Long.MIN_VALUE/2;private int failures;private volatile boolean dead;
    private int count=-1;private long alive;private boolean moving;
    CanReader(Path proc){this.proc=proc;}

    /** One sample. Everything that is not exactly as expected ends in an empty list and a reason in the state line. */
    void step(long now) {
        if(dead)return;
        try {
            if(memory==null){if(now-retry<RETRY_MS)return;retry=now;attach();}
            sample(now);
        }catch(Different error){close();dead=true;state="stopped, "+error.getMessage();}
        catch(IOException|SecurityException error) {
            close();String reason=String.valueOf(error.getMessage());
            if(++failures>=MAX_FAILURES)dead=true;
            state=(dead?"stopped: ":"waiting: ")+(reason.length()>120?reason.substring(0,120):reason);
        }
    }
    String line(){return state;}
    List<Value> sampled(long now){return now-lastAt>FROZEN_MS?Collections.<Value>emptyList():last;}
    private static final class Different extends IOException {private static final long serialVersionUID=1;Different(String text){super(text);}}

    private void attach()throws IOException {
        Path found=null;
        try(DirectoryStream<Path> all=Files.newDirectoryStream(proc,"[0-9]*")) {
            for(Path p:all) {
                String name;try{name=new String(Files.readAllBytes(p.resolve("comm")),StandardCharsets.ISO_8859_1).trim();}catch(IOException gone){continue;}
                if("carifservice".equals(name)){if(found!=null)throw new IOException("more than one carifservice");found=p;}
            }
        }catch(DirectoryIteratorException error){throw error.getCause();}
        if(found==null)throw new IOException("carifservice not found");
        long program=0,library=0;
        try(BufferedReader in=new BufferedReader(new InputStreamReader(Files.newInputStream(found.resolve("maps")),StandardCharsets.ISO_8859_1))) {
            String line;
            while((line=in.readLine())!=null) {
                String[] c=line.trim().split("\\s+",6);
                if(c.length<6||!"r-xp".equals(c[1])||!c[2].matches("0+"))continue;
                long start=Long.parseLong(c[0].substring(0,c[0].indexOf('-')),16);
                if(c[5].equals(EXE))program=start;else if(c[5].endsWith(LIB))library=start;
            }
        }catch(RuntimeException odd){throw new IOException("unreadable memory map");}
        if(program==0||library==0)throw new IOException("no access to the memory map, or the car library is not loaded yet");
        exe=program;lib=library;memory=new RandomAccessFile(found.resolve("mem").toFile(),"r");
        build(exe+EXE_NOTE,EXE_ID,"carifservice");build(lib+LIB_NOTE,LIB_ID,"car library");
        count=-1;moving=false;state="attached, waiting for data";
    }
    private void build(long at,String expected,String what)throws IOException {
        byte[] note=read(at,36);StringBuilder id=new StringBuilder();
        for(int i=16;i<36;i++)id.append(String.format("%02x",note[i]&255));
        if(u32(note,0)!=4||u32(note,4)!=20||u32(note,8)!=3||!expected.contentEquals(id))throw new Different("other build of the "+what);
    }
    private void sample(long now)throws IOException {
        int packets=u32(read(exe+COUNT,4),0);
        long adapter=pointer(lib+ADAPTER);
        if(adapter==0){publish(Collections.<Value>emptyList(),now,"attached, the car interface is starting");return;}
        byte[] head=read(adapter,16);long cache=u64(head,8);
        if(u64(head,0)!=lib+ADAPTER_CLASS)throw new Different("unexpected layout (adapter)");
        if(cache==0){publish(Collections.<Value>emptyList(),now,"attached, the car interface is starting");return;}
        heap(cache);
        byte[] data=read(cache,CACHE_SIZE);
        for(Message m:MESSAGES)if(u64(data,m.at)!=lib+m.type)throw new Different("unexpected layout (message "+Integer.toHexString(m.can)+")");
        for(Field f:FIELDS)if(f32(data,f.at-8)!=f.factor||f32(data,f.at-4)!=f.offset)throw new Different("unexpected scale ("+f.id+")");
        failures=0;
        // A counter that stands still means that the bus sleeps or the factory program hangs: the values are then old.
        if(count!=-1&&packets!=count){alive=now;moving=true;}
        count=packets;
        if(!moving||now-alive>FROZEN_MS){publish(Collections.<Value>emptyList(),now,moving?"running, the car sends nothing":"attached, waiting for data");return;}
        int valid=0;for(Message m:MESSAGES)if(data[m.at+8]==1)valid++;
        List<Value> out=decode(data,now-alive);
        publish(out,now,"running, "+valid+" of "+MESSAGES.length+" messages valid, climate message "+(data[CLIMATE.at+8]==1?"valid":"not received"));
    }
    private void publish(List<Value> values,long now,String text){last=Collections.unmodifiableList(values);lastAt=now;state=text;}
    static List<Value> decode(byte[] data,long age) {
        List<Value> out=new ArrayList<Value>();
        for(Field f:FIELDS) {
            if(data[f.message.at+8]!=1||f.guard!=0&&data[f.guard]!=0)continue;
            int raw=f.size==1?data[f.at]&255:data[f.at]&255|(data[f.at+1]&255)<<8;
            if(raw>=f.min&&raw<=f.max)out.add(new Value(f,raw,age));
        }
        return out;
    }
    static Double climateWatts(List<Value> values){return climateWatts(values,ACTUAL_POWER_BIT);}
    static Double climateWatts(List<Value> values,int bit) {
        Value a=null,b=null;
        for(Value v:values){if(v.id.endsWith("|bit40"))a=v;else if(v.id.endsWith("|bit50"))b=v;}
        if(bit!=0){Value v=bit==40?a:bit==50?b:null;return v==null?null:(Double)v.value;}
        return a!=null&&b!=null&&a.raw==b.raw?(Double)a.value:null;
    }

    // Memory, read only.

    void close(){last=Collections.emptyList();if(memory!=null)try{memory.close();}catch(IOException ignored){}memory=null;if(!dead)state="off";}
    private byte[] read(long at,int length)throws IOException {
        byte[] out=new byte[length];int done=0;memory.seek(at);
        while(done<length){int n=memory.read(out,done,length-done);if(n<=0)throw new IOException("carifservice is gone");done+=n;}
        return out;
    }
    private long pointer(long at)throws IOException{long p=u64(read(at,8),0);if(p!=0)heap(p);return p;}
    private static void heap(long p)throws Different{if(p<0x10000||p>>>48!=0||(p&7)!=0)throw new Different("unexpected layout (pointer)");}
    private static int u16(byte[] b,int i){return b[i]&255|(b[i+1]&255)<<8;}
    private static int u32(byte[] b,int i){return u16(b,i)|u16(b,i+2)<<16;}
    private static long u64(byte[] b,int i){return u32(b,i)&0xffffffffL|(long)u32(b,i+4)<<32;}
    private static float f32(byte[] b,int i){return Float.intBitsToFloat(u32(b,i));}

}
