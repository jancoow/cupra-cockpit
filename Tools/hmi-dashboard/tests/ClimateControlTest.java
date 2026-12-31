package moi3.dashboard;

import java.nio.file.*;
import java.util.*;

/** State logic against a fake car. Plain main; throws on the first failed check. */
public final class ClimateControlTest {
    private static final class Fake implements ClimateControl.Car {
        final List<String> writes=new ArrayList<String>();ClimateControl.Listener listener;int opens,closes;
        public void open(ClimateControl.Listener next){listener=next;opens++;}
        public void subscribe(int slot,String id){}
        public void close(){closes++;}
        public void setTemperature(String id,double value){writes.add(id+"="+value);}
        public void setSeatLevel(String id,double level){writes.add(id+"=on "+level);}
        public void setSeatOff(String id){writes.add(id+"=off");}
        public void setSwitch(String id,boolean on){writes.add(id+"="+(on?"on":"off"));}
    }
    private static final String[] IDS={"tl","tr","sl","sr","ac","au"};
    private static long now;private static int checks;private static Path root,trips,observations;
    private static Deque<Runnable> queue;private static Fake car;private static ClimateControl control;

    public static void main(String[] args)throws Exception {
        root=Files.createTempDirectory("climate-test");trips=Files.createDirectories(root.resolve("trips"));observations=root.resolve("observations");
        try{viewOnly();taps();sides();restrictions();ambiguity();lifecycle();log();}
        finally{try(java.util.stream.Stream<Path> all=Files.walk(root)){for(Path p:(Iterable<Path>)all.sorted(Comparator.reverseOrder())::iterator)Files.delete(p);}}
        start(true,ClimateControl.SIDE_LEFT);run();
        car.listener.found(ClimateControl.POWER,"power");run();
        car.listener.readback(ClimateControl.POWER,"power",new ClimateControl.Reading(Double.NaN,Double.NaN,Double.NaN,Double.NaN,"on",null,null));
        int before=car.writes.size();control.power();run();
        check(car.writes.size()==before+1&&car.writes.get(before).contains("power"),"off writes once");
        check(control.state().power.value==1&&control.state().power.pending,"still shown as on until the car confirms");
        car.listener.readback(ClimateControl.POWER,"power",new ClimateControl.Reading(Double.NaN,Double.NaN,Double.NaN,Double.NaN,"off",null,null));
        check(control.state().power.value==0&&!control.state().power.pending,"off after the car confirms");
        car.listener.found(ClimateControl.RECIRCULATION,"round");run();check(!control.state().recirculation.available,"recirculation unknown before a readback");
        car.listener.readback(ClimateControl.RECIRCULATION,"round",new ClimateControl.Reading(Double.NaN,Double.NaN,Double.NaN,Double.NaN,"off",null,null));
        before=car.writes.size();control.recirculation();run();check(car.writes.size()==before+1&&car.writes.get(before).equals("round=on"),"recirculation writes once");
        car.listener.readback(ClimateControl.RECIRCULATION,"round",new ClimateControl.Reading(Double.NaN,Double.NaN,Double.NaN,Double.NaN,"on",null,null));
        check(control.state().recirculation.value==1&&!control.state().recirculation.pending,"recirculation after the car confirms");
        check(control.state().driverAir==0,"air unknown");
        car.listener.found(ClimateControl.LEFT_AIR,"al");car.listener.found(ClimateControl.ROW_AIR,"aw");run();
        car.listener.readback(ClimateControl.LEFT_AIR,"al",air("heating",null));car.listener.readback(ClimateControl.ROW_AIR,"aw",air("cooling",null));
        check(control.state().driverAir==ClimateControl.HEATING&&control.state().passengerAir==ClimateControl.COOLING,"own side first, else the row");
        car.listener.readback(ClimateControl.LEFT_AIR,"al",air("off",null));check(control.state().driverAir==0,"neither");
        car.listener.readback(ClimateControl.LEFT_AIR,"al",air("heating","KL15"));car.listener.readback(ClimateControl.ROW_AIR,"aw",air("unknown",null));check(control.state().driverAir==0,"restricted");
        System.out.println("ClimateControlTest: "+checks+" checks passed");
    }
    private static ClimateControl.Reading air(String state,String restriction){return new ClimateControl.Reading(Double.NaN,Double.NaN,Double.NaN,Double.NaN,state,null,restriction);}
    private static void viewOnly()throws Exception {
        start(false,1);
        check(!control.state().writable,"view only with the file");check("21.0".equals(control.state().driverTemperature.text),"values are still shown");
        all();check(car.writes.isEmpty(),"view only never writes");
        allow(true);now+=4999;control.tick();check(!control.state().writable,"file is not checked again within 5 s");
        now+=1;control.tick();check(control.state().writable,"removal seen after 5 s");check(car.writes.isEmpty(),"enabling writes nothing");
        allow(false);control.temperature(true,true);run();check(car.writes.isEmpty(),"file is checked again before a write");
        check(!control.state().writable&&!control.state().driverTemperature.pending,"and the page returns to view only");
    }
    private static void taps()throws Exception {
        start(true,1);check(car.writes.isEmpty(),"start writes nothing");
        control.temperature(true,true);run();expect("tl=21.5");
        check("21.0".equals(control.state().driverTemperature.text)&&control.state().driverTemperature.pending,"readback is shown while pending");
        control.temperature(true,true);control.temperature(true,false);run();check(car.writes.size()==1,"further taps are ignored while pending");
        control.temperature(false,false);run();expect("tr=20.5");
        temperature(0,21,null);check(control.state().driverTemperature.pending,"an unchanged readback is not the answer");
        temperature(0,21.5,null);check(!control.state().driverTemperature.pending&&"21.5".equals(control.state().driverTemperature.text),"changed readback ends pending");
        int count=car.writes.size();now+=2999;control.tick();run();check(control.state().passengerTemperature.pending,"pending until 3 s");
        now+=1;control.tick();run();check(!control.state().passengerTemperature.pending&&car.writes.size()==count,"time-out without a retry");
        temperature(0,29.5,null);control.temperature(true,true);run();check(car.writes.size()==count,"nothing above the maximum");
        temperature(0,16,null);control.temperature(true,false);run();check(car.writes.size()==count,"nothing below the minimum");
        temperature(0,16,"low");check("LO".equals(control.state().driverTemperature.text),"LO");control.temperature(true,false);run();check(car.writes.size()==count,"LO has no lower step");
        control.temperature(true,true);run();expect("tl=16.0");
        control.seat(true);run();expect("sl=on 3.0");seat(2,3,"on");control.seat(true);run();expect("sl=on 2.0");seat(2,2,"on");
        check(control.state().driverSeat.level==2&&control.state().driverSeat.levels==3,"seat level and count");
        control.seat(true);run();expect("sl=on 1.0");seat(2,1,"on");control.seat(true);run();expect("sl=off");
        seat(2,1,null);check(!control.state().driverSeat.available,"seat without on or off is unavailable");
        seat(3,1,"off");check(control.state().passengerSeat.levels==3,"free seat");count=car.writes.size();control.seat(false);run();now+=3000;run();
        check(control.state().passengerSeat.levels==0&&control.state().passengerSeat.available&&car.writes.size()==count+1,"the car did nothing: no levels, but it can be tried again");
        seat(3,1,"off");check(control.state().passengerSeat.levels==0,"the same answer changes nothing");control.seat(false);run();seat(3,3,"on");check(control.state().passengerSeat.levels==3&&control.state().passengerSeat.level==3,"heats again");
        control.ac();run();expect("ac=off");control.auto();run();expect("au=on");
        temperature(1,20,null);count=car.writes.size();control.temperature(false,true);now+=3000;run();check(car.writes.size()==count,"a tap that waited too long is dropped");
    }
    private static void sides()throws Exception {
        start(true,2);temperature(1,24,null);check("24.0".equals(control.state().driverTemperature.text),"right-hand drive");
        control.temperature(true,true);run();expect("tr=24.5");
        start(true,0);check(!control.state().driverTemperature.available&&!control.state().passengerSeat.available&&control.state().ac.available,"unknown driver side");
        control.temperature(true,true);control.seat(false);run();check(car.writes.isEmpty(),"unknown side never writes");
    }
    private static void restrictions()throws Exception {
        start(true,1);
        car.listener.readback(4,"ac",new ClimateControl.Reading(Double.NaN,Double.NaN,Double.NaN,Double.NaN,"on",null,"KL15"));
        check(!control.state().ac.available&&"On".equals(control.state().ac.text),"restricted but still shown");control.ac();run();check(car.writes.isEmpty(),"restricted never writes");
        car.listener.readback(0,"tl",new ClimateControl.Reading(21,16,Double.NaN,.5,null,"celsius",null));check(!control.state().driverTemperature.available,"range is required");
        car.listener.readback(0,"tl",new ClimateControl.Reading(21,16,29.5,Double.NaN,null,"celsius",null));check(!control.state().driverTemperature.available,"resolution is required");
        car.listener.lost(3,"sr");check("--".equals(control.state().passengerSeat.text),"lost control is unknown");
        control.temperature(false,true);car.listener.readback(1,"tr",new ClimateControl.Reading(21,16,29.5,.5,null,"celsius","ERROR"));run();
        check(car.writes.isEmpty(),"restriction before the write cancels it");
    }
    private static void ambiguity()throws Exception {
        start(true,1);car.listener.found(0,"other");check(!control.state().driverTemperature.available,"two ids for one control");
        car.listener.found(5,"ac");check(!control.state().ac.available&&!control.state().auto.available,"one id for two controls");
        control.temperature(true,true);control.ac();control.auto();run();check(car.writes.isEmpty(),"ambiguous never writes");
    }
    private static void lifecycle()throws Exception {
        start(true,1);ClimateControl.Listener old=car.listener;
        control.temperature(true,true);control.wanted(false);run();check(car.writes.isEmpty(),"closing drops a waiting tap");
        check(car.closes>0&&"--".equals(control.state().driverTemperature.text),"close forgets values");all();check(car.writes.isEmpty(),"closed never writes");
        control.wanted(true);run();old.readback(0,"tl",new ClimateControl.Reading(25,16,29.5,.5,null,"celsius",null));
        check("--".equals(control.state().driverTemperature.text),"callbacks of an old connection are ignored");
        int opens=car.opens;now+=10000;control.tick();run();check(car.opens==opens+1&&car.writes.isEmpty(),"reconnect writes nothing");
        discover(1);check(car.writes.isEmpty()&&control.state().driverTemperature.available,"available again without a write");
    }
    private static void log()throws Exception {
        Path file=observations.resolve("observations-climate.tsv");Files.deleteIfExists(file);
        start(false,1);now+=4000;control.tick();List<String> lines=Files.readAllLines(file);
        check(lines.size()==ClimateControl.SLOTS+1&&lines.get(1).contains("\ttl\tfalse\t16.0\t29.5\t0.5\tcelsius\t"),"one line per control");
        for(String line:lines)check(line.split("\t",-1).length==12,"column count");
        now+=5000;control.tick();check(Files.readAllLines(file).size()==ClimateControl.SLOTS+1,"once per start");
        Files.write(file,new byte[(int)ClimateControl.LOG_MAX_BYTES]);start(false,1);now+=4000;control.tick();check(Files.size(file)<2048,"size cap");
    }
    private static void start(boolean writable,int side)throws Exception {
        allow(writable);queue=new ArrayDeque<Runnable>();car=new Fake();final Deque<Runnable> own=queue;
        control=new ClimateControl(car,own::add,()->now,trips,observations);control.wanted(true);run();discover(side);
    }
    private static void discover(int side) {
        car.listener.driverSide(side);for(int i=0;i<IDS.length;i++)car.listener.found(i,IDS[i]);run();
        temperature(0,21,null);temperature(1,21,null);seat(2,1,"off");seat(3,1,"off");
        for(int i=4;i<6;i++)car.listener.readback(i,IDS[i],new ClimateControl.Reading(Double.NaN,Double.NaN,Double.NaN,Double.NaN,i==4?"on":"off",null,null));
    }
    private static void temperature(int slot,double value,String state){car.listener.readback(slot,IDS[slot],new ClimateControl.Reading(value,16,29.5,.5,state,"celsius",null));}
    private static void seat(int slot,double value,String state){car.listener.readback(slot,IDS[slot],new ClimateControl.Reading(value,1,3,1,state,null,null));}
    private static void all(){for(boolean b:new boolean[]{true,false}){control.temperature(b,true);control.temperature(b,false);control.seat(b);}control.ac();control.auto();run();}
    private static void allow(boolean value)throws Exception{Path file=trips.resolve("CLIMATE_READ_ONLY");if(!value)Files.write(file,new byte[0]);else Files.deleteIfExists(file);}
    private static void run(){while(!queue.isEmpty())queue.remove().run();}
    private static void expect(String write){check(!car.writes.isEmpty()&&write.equals(car.writes.get(car.writes.size()-1)),write+" in "+car.writes);}
    private static void check(boolean ok,String what){checks++;if(!ok)throw new AssertionError(what);}
}
