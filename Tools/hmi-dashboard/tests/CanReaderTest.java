package moi3.dashboard;

import java.io.RandomAccessFile;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.file.*;
import java.util.*;

/** Invented memory images in a sparse file that takes the place of /proc/PID/mem. No recorded car data. */
public final class CanReaderTest {
    private static final long EXE=0x10000000L,LIB=0x20000000L,HEAP=0x30000000L,CACHE=HEAP+0x1000;
    private static Path proc,out,process;private static RandomAccessFile mem;private static int packets=10;
    public static void main(String[] args)throws Exception {
        Path root=Files.createTempDirectory("can-reader-test");
        try{run(root);}finally{if(mem!=null)mem.close();try(java.util.stream.Stream<Path> all=Files.walk(root)){all.sorted(Comparator.reverseOrder()).forEach(p->p.toFile().delete());}}
        System.out.println("CanReaderTest passed");
    }
    private static void run(Path root)throws Exception {
        proc=Files.createDirectories(root.resolve("proc"));out=root.resolve("observations");
        CanReader r=new CanReader(proc);r.step(0);yes("no process",r.line().contains("not found")&&r.sampled(0).isEmpty());
        image();
        r.step(1000);yes("waits before a new try",r.line().contains("not found"));
        r.step(40000);yes("one sample proves nothing: "+r.line(),r.line().contains("waiting for data")&&r.sampled(40000).isEmpty());
        tick();r.step(41000);yes("running: "+r.line(),r.line().equals("running, 2 of 7 messages valid, climate message valid"));
        Map<String,CanReader.Value> v=map(r.sampled(41000));
        yes("requested",v.get("CAN|I-CAN|0x1A55552B|KL_Leistung_Klima_Anf").value==1500);
        yes("fields",v.get("CAN|I-CAN|0x1A55552B|bit40").value==1200&&v.get("CAN|I-CAN|0x1A55552B|bit50").value==850);
        yes("temperature",v.get("CAN|I-CAN|0x1A55552B|KL_Temp_Kundenwunsch").value==21.5);
        yes("kW",Math.abs(v.get("MCU|I-CAN|0x147|MO_Anzeige_Leistung").value-60)<.01&&v.get("MCU|I-CAN|0x147|MO_Anzeige_Leistung").sure);
        yes("message without data",!v.containsKey("MCU|I-CAN|0x107|MO_Anzeigedrehz"));
        yes("no guess",CanReader.climateWatts(r.sampled(41000),0)==null);
        yes("settled",CanReader.climateWatts(r.sampled(41000),40)==1200&&CanReader.climateWatts(r.sampled(41000),50)==850);
        put8(CACHE+0x748,24);tick();r.step(42000);yes("both agree",CanReader.climateWatts(r.sampled(42000),0)==1200);
        put8(CACHE+0x748,255);tick();r.step(43000);yes("error code is no value",!map(r.sampled(43000)).containsKey("CAN|I-CAN|0x1A55552B|bit50")&&CanReader.climateWatts(r.sampled(43000),0)==null);
        put8(CACHE+0x748,24);

        // Gateway flags hide values that the gateway itself calls old.
        put8(CACHE+0x398,1);put16(CACHE+0x3a4,110);put8(CACHE+0x3d4,1);tick();r.step(44000);yes("old brake pressure",!map(r.sampled(44000)).containsKey("MCU|I-CAN|0x3EA|ESP_Bremsdruck"));
        put8(CACHE+0x3d4,0);tick();r.step(45000);yes("brake pressure",Math.abs(map(r.sampled(45000)).get("MCU|I-CAN|0x3EA|ESP_Bremsdruck").value-3)<.01);

        // A bus at rest makes everything old; so does a reader that stopped.
        r.step(49000);yes("short pause",map(r.sampled(49000)).values().iterator().next().ageMs==4000);
        r.step(51000);yes("bus at rest: "+r.line(),r.sampled(51000).isEmpty()&&r.line().contains("sends nothing"));
        tick();r.step(52000);yes("awake",!r.sampled(52000).isEmpty());yes("no fresh sample",r.sampled(58000).isEmpty());


        put8(CACHE+0x6b8,0);tick();r.step(70000);yes("timeout of the climate message",CanReader.climateWatts(r.sampled(70000),0)==null&&r.line().endsWith("not received"));
        put64(CACHE+0x6b0,LIB+0x30eb00L+8);tick();r.step(71000);yes("layout: "+r.line(),r.line().contains("unexpected layout")&&r.sampled(71000).isEmpty());
        image();r.step(200000);yes("stays off",r.line().contains("unexpected layout"));

        putFloat(CACHE+0x748-8,25);r=new CanReader(proc);r.step(0);yes("scale: "+r.line(),r.line().contains("unexpected scale"));
        image();put8(EXE+0x2b0+20,0);r=new CanReader(proc);r.step(0);yes("build: "+r.line(),r.line().contains("other build of the carifservice"));
        image();put8(LIB+0x1c8+35,0);r=new CanReader(proc);r.step(0);yes("library: "+r.line(),r.line().contains("other build of the car library"));
        image();put64(LIB+CanReader.ADAPTER,0);r=new CanReader(proc);r.step(0);yes("starting: "+r.line(),r.line().contains("starting")&&r.sampled(0).isEmpty());
        image();put64(HEAP+8,0x1234567);r=new CanReader(proc);r.step(0);yes("pointer: "+r.line(),r.line().contains("pointer"));
        image();mem.setLength(CACHE+100);r=new CanReader(proc);r.step(0);yes("process gone: "+r.line(),r.line().startsWith("waiting"));
        Files.write(process.resolve("maps"),new byte[0]);r=new CanReader(proc);
        for(int i=0;i<10;i++)r.step(i*40000L);yes("gives up: "+r.line(),r.line().startsWith("stopped: no access"));
        yes("off outside the car",CanReader.values().isEmpty()&&CanReader.climateWatts()==null&&"off".equals(CanReader.state()));
    }
    private static int record(byte[] b,int at,boolean little,int type,int id,int status,String hex) {
        int n=hex.length()/2;ByteBuffer x=ByteBuffer.wrap(b).order(ByteOrder.BIG_ENDIAN);x.putInt(at,0xFFFFFFFE);if(little)x.order(ByteOrder.LITTLE_ENDIAN);
        x.putInt(at+4,12+n);x.putShort(at+8,(short)type);x.putShort(at+10,(short)0);
        if(type==1){b[at+12]=(byte)id;b[at+13]=(byte)(id>>8);}else x.putInt(at+12,id);
        b[at+17]=(byte)status;for(int i=0;i<n;i++)b[at+20+i]=(byte)Integer.parseInt(hex.substring(2*i,2*i+2),16);
        return at+20+n;
    }
    private static void image()throws Exception {
        if(process==null) {
            process=Files.createDirectories(proc.resolve("321"));Files.createDirectories(proc.resolve("322"));Files.write(proc.resolve("322/comm"),"java\n".getBytes());
            Files.write(process.resolve("comm"),"carifservice\n".getBytes());mem=new RandomAccessFile(process.resolve("mem").toFile(),"rw");
        }
        Files.write(process.resolve("maps"),("10000000-11adc000 r-xp 00000000 b3:01 1 /lge/app_ro/carif/carifservice\n11aec000-11b67000 rw-p 01adc000 b3:01 1 /lge/app_ro/carif/carifservice\n"
            +"20000000-202ed000 r-xp 00000000 b3:01 2 /lge/app_ro/lib64/libCarSSW_CarFunctionsAdapter.so\n30000000-30100000 rw-p 00000000 00:00 0 [heap]\n").getBytes());
        mem.setLength(0);mem.setLength(CACHE+0x2000);
        note(EXE+0x2b0,CanReader.EXE_ID);note(LIB+0x1c8,CanReader.LIB_ID);tick();
        put64(LIB+CanReader.ADAPTER,HEAP);put64(HEAP,LIB+CanReader.ADAPTER_CLASS);put64(HEAP+8,CACHE);
        for(CanReader.Message m:CanReader.MESSAGES)put64(CACHE+m.at,LIB+m.type);
        for(CanReader.Field f:CanReader.FIELDS){putFloat(CACHE+f.at-8,f.factor);putFloat(CACHE+f.at-4,f.offset);}
        put8(CACHE+0x6b8,1);put8(CACHE+0x6e8,30);put8(CACHE+0x730,24);put8(CACHE+0x748,17);put8(CACHE+0x718,1);put8(CACHE+0x754,13);
        put8(CACHE+0x7d0,1);put16(CACHE+0x7e8,100);
    }
    private static void note(long at,String id)throws Exception {
        ByteBuffer b=ByteBuffer.allocate(36).order(ByteOrder.LITTLE_ENDIAN);b.putInt(4).putInt(20).putInt(3).put("GNU\0".getBytes());
        for(int i=0;i<20;i++)b.put((byte)Integer.parseInt(id.substring(2*i,2*i+2),16));put(at,b.array());
    }
    private static void tick()throws Exception{put(EXE+CanReader.COUNT,ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putInt(++packets).array());}
    private static void put(long at,byte[] b)throws Exception{mem.seek(at);mem.write(b);}
    private static void put8(long at,int v)throws Exception{put(at,new byte[]{(byte)v});}
    private static void put16(long at,int v)throws Exception{put(at,new byte[]{(byte)v,(byte)(v>>8)});}
    private static void put64(long at,long v)throws Exception{put(at,ByteBuffer.allocate(8).order(ByteOrder.LITTLE_ENDIAN).putLong(v).array());}
    private static void putFloat(long at,float v)throws Exception{put(at,ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putFloat(v).array());}
    private static Map<String,CanReader.Value> map(List<CanReader.Value> values){Map<String,CanReader.Value> out=new LinkedHashMap<String,CanReader.Value>();for(CanReader.Value v:values)out.put(v.id,v);return out;}
    private static void yes(String what,boolean ok){if(!ok)throw new AssertionError(what);}
}
