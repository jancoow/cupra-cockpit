package moi3.dashboard;

import java.io.File;
import java.util.HashMap;
import java.util.Map;

/** Arguments: font file, output directory. */
final class DashboardPreview {
    public static void main(String[] args)throws Exception{
        Prices.saved().change(Prices.KWH,1);Prices.saved().change(Prices.LITRE,1);
        File font=new File(args[0]),out=new File(args[1]);
        Preview.save(new DashboardPage(climate(false),modes(3,-1)),readings(111,4,-39,62,6.4,98,2450),font,new File(out,"race.png"));
        Preview.save(new DashboardPage(climate(true),modes(2,4)),readings(188,6,176,100,19.7,105,6800),font,new File(out,"race-wide.png"));
        // What this car sent on its first drive.
        Map<String,Double> car=new HashMap<String,Double>();car.put("speed.kmh",32d);car.put("rpm",1398d);car.put("soc.pct",28d);car.put("range.electric.km",12d);car.put("range.total.km",102d);
        car.put("volt.12",12.5);car.put("trip.distance.km",.6);car.put("flow.engine",1d);car.put("flow.motor",1d);car.put("accel.lateral.g",0d);car.put("accel.longitudinal.g",.01);
        car.put("throttle.pct",46d);car.put("brake.bar",0d);car.put("trip.electric.kw",14d);car.put("trip.elapsed.ms",1457000d);car.put("range.total.km",412d);car.put("range.petrol.km",376d);car.put("fuel.l",28d);car.put("battery.kwh",8.1);car.put("volt.12",14.6);car.put("trip.used.kwh",.26);car.put("trip.fuel.l",.04);car.put("gear",3d);car.put("climate.kw",2.45);
        Preview.save(new DashboardPage(climate(false),modes(3,-1)),new Readings(car,"17:09"),font,new File(out,"race-car.png"));
        Map<String,Double> braking=new HashMap<String,Double>(car);braking.put("throttle.pct",0d);braking.put("brake.bar",24d);braking.put("trip.electric.kw",-9d);braking.put("rpm",0d);braking.put("flow.engine",0d);
        Preview.save(new DashboardPage(climate(false),modes(3,-1)),new Readings(braking,"17:09"),font,new File(out,"race-brake.png"));
        java.util.Map<String,Double> plug=new java.util.HashMap<String,Double>();plug.put("soc.pct",54d);plug.put("range.electric.km",27d);plug.put("charge.kw",3.4);plug.put("charge.minutes",125d);plug.put("speed.kmh",0d);plug.put("volt.12",14.6);Preview.save(new DashboardPage(climate(false),modes(3,-1)),new Readings(plug,"17:09"),font,new File(out,"race-charging.png"));
        Map<String,Double> alone=new HashMap<String,Double>(car);alone.put("belt.passenger",0d);
        Preview.save(new DashboardPage(air(true),modes(3,-1)),new Readings(alone,"17:09"),font,new File(out,"air-on.png"));
        Preview.save(new DashboardPage(air(false),modes(3,-1)),new Readings(alone,"17:09"),font,new File(out,"air-off.png"));
        DashboardPage map=new DashboardPage(climate(false),modes(3,-1));map.tap(1100,600);Thread.sleep(2600);
        Preview.save(map,readings(111,4,-39,62,6.4,98,2450),font,new File(out,"race-map.png"));
        Preview.save(map,new Readings(car,"17:09"),font,new File(out,"race-map-car.png"));
        DashboardPage chooser=new DashboardPage(climate(false),modes(3,-1));chooser.tap(400,30);
        Preview.save(chooser,new Readings(car,"17:09"),font,new File(out,"race-chooser.png"));
        chooser=new DashboardPage(climate(false),modes(3,4));chooser.tap(400,30);
        Preview.save(chooser,new Readings(car,"17:09"),font,new File(out,"race-chooser-pending.png"));
        Preview.save(new DashboardPage(climate(false),modes(3,1)),new Readings(car,"17:09"),font,new File(out,"race-pending.png"));
        Preview.save(new DashboardPage(climate(false),ModeControl.State.EMPTY),new Readings(car,"17:09"),font,new File(out,"race-no-modes.png"));
        Map<String,Double> electric=new HashMap<String,Double>(car);electric.put("rpm",0d);electric.put("flow.engine",0d);
        Preview.save(new DashboardPage(climate(false),many()),new Readings(electric,"17:09"),font,new File(out,"race-electric.png"));
        chooser=new DashboardPage(climate(false),many());chooser.tap(1100,30);
        Preview.save(chooser,new Readings(electric,"17:09"),font,new File(out,"race-chooser-hybrid.png"));
        MusicControl.State song=new MusicControl.State("Android Auto",new MusicControl.Track("Midnight City","M83",""),false,1,83000,243000,true,true,true);
        java.nio.file.Path set=java.nio.file.Files.createTempDirectory("settings").resolve("settings");Settings on=new Settings(set,Runnable::run);on.open(true);SettingsPage settings=new SettingsPage(on,new Layout(),Prices.saved());Preview.save(settings,Readings.EMPTY,font,new File(out,"settings.png"));settings.tap(SettingsPage.tab(1)[0]+90,50);Preview.save(settings,Readings.EMPTY,font,new File(out,"settings-costs.png"));
        Layout big=new Layout();big.centre=Layout.PHONE;Preview.save(new DashboardPage(climate(false),modes(3,-1),song,big),readings(111,4,-39,62,6.4,98,2450),font,new File(out,"race-phone.png"));big.wide=true;Preview.save(new DashboardPage(climate(false),modes(3,-1),song,big),readings(111,4,-39,62,6.4,98,2450),font,new File(out,"race-large.png"));DashboardPage list=new DashboardPage(climate(false),many(),song,big);list.tap(1495,180);Preview.save(list,readings(111,4,-39,62,6.4,98,2450),font,new File(out,"race-large-list.png"));
        Layout bare=new Layout();bare.left=bare.right=Layout.EMPTY;Preview.save(new DashboardPage(climate(false),modes(3,-1),song,bare),readings(72,4,18,62,6.4,98,2450),font,new File(out,"race-bare.png"));
        Layout one=new Layout();one.left=Layout.MUSIC;one.right=Layout.TRIP;Layout two=new Layout();two.left=Layout.BATTERY;two.right=Layout.MUSIC;
        Preview.save(new DashboardPage(climate(false),modes(3,-1),song,one),readings(111,4,-39,62,6.4,98,2450),font,new File(out,"race-music-trip.png"));
        java.util.Map<String,Double> full=new java.util.HashMap<String,Double>();full.put("soc.pct",100d);full.put("trip.distance.km",1234.5);Layout three=new Layout();three.left=Layout.TRIP;Preview.save(new DashboardPage(climate(false),modes(3,-1),song,three),new Readings(full,"17:09"),font,new File(out,"race-full.png"));
        Preview.save(new DashboardPage(climate(false),modes(3,-1),song,two),new Readings(car,"17:09"),font,new File(out,"race-battery-music.png"));
        Map<String,Double> warm=new HashMap<String,Double>(car);warm.put("oil.c",92d);warm.put("coolant.c",89d);warm.put("gearbox.c",64d);warm.put("outside.c",8d);warm.put("trip.distance.km",30.4);warm.put("trip.used.kwh",5.8);warm.put("trip.fuel.l",.27);Layout parts=new Layout();parts.left=Layout.ENGINE;parts.right=Layout.TRIP;Preview.save(new DashboardPage(climate(false),modes(3,-1),song,parts),new Readings(warm,"17:09"),font,new File(out,"race-engine-trip.png"));
        Map<String,Double> petrol=readings(96,5,0,54,5.2,92,3350).all();petrol.remove("power.kw");petrol.put("flow.engine",1d);petrol.put("trip.electric.kw",9d);petrol.put("throttle.pct",48d);petrol.put("brake.bar",0d);petrol.put("accel.longitudinal.g",.18);petrol.put("accel.lateral.g",.12);
        Preview.save(new DashboardPage(climate(false),modes(2,-1)),new Readings(petrol,"14:32"),font,new File(out,"race-petrol.png"));
        Map<String,Double> done=new HashMap<String,Double>();done.put("trip.distance.km",30.4);done.put("trip.elapsed.ms",1457000d);done.put("trip.used.kwh",5.8);done.put("trip.fuel.l",.27);done.put("soc.pct",42d);done.put("range.electric.km",19d);
        Preview.save(new GoodbyePage(new Readings(done,"17:09"),"Girona",new ChargeControl.State(1,7,30,3,true,1,null,1,-1,true)),Readings.EMPTY,font,new File(out,"goodbye-now.png"));
        Preview.save(new GoodbyePage(new Readings(done,"17:09"),"",new ChargeControl.State(0,-1,-1,-1,false,-1,null,0,-1,false)),Readings.EMPTY,font,new File(out,"goodbye-plug.png"));
        Preview.save(new GoodbyePage(new Readings(done,"17:09"),TripStore.route("Barcelona","Girona"),new ChargeControl.State(1,7,30,3,false,1,"23:00 \u2013 6:00",0,-1,true)),Readings.EMPTY,font,new File(out,"goodbye.png"));Preview.save(new GoodbyePage(Readings.EMPTY),Readings.EMPTY,font,new File(out,"goodbye-empty.png"));
        Preview.save(new DashboardPage(ClimateControl.State.EMPTY),Readings.EMPTY,font,new File(out,"race-empty.png"));
    }
    /** Profiles 1 to 6, of which one cannot be chosen, and two hybrid modes. */
    static ModeControl.State modes(int active,int pending){
        return new ModeControl.State(new ModeControl.Group(options("COMFORT","SPORT","CUPRA","INDIVIDUAL","-OFFROAD","ECO"),active,pending),
            new ModeControl.Group(options("E-MODE","HYBRID"),2,pending==-1?-1:1));
    }
    private static ModeControl.State many(){
        return new ModeControl.State(new ModeControl.Group(options("COMFORT","PERFORMANCE INDIVIDUAL"),2,-1),new ModeControl.Group(options("E-MODE","HYBRID AUTOMATIC","-BATTERY HOLD","BATTERY CHARGE"),1,-1));
    }
    /** Ids count from 1; a leading minus marks a choice that is not possible now. */
    private static java.util.List<ModeControl.Option> options(String... names){
        java.util.List<ModeControl.Option> list=new java.util.ArrayList<ModeControl.Option>();
        for(String name:names)list.add(new ModeControl.Option(list.size()+1,name.startsWith("-")?name.substring(1):name,!name.startsWith("-")));
        return list;
    }
    static ClimateControl.State climate(boolean waiting){
        return new ClimateControl.State(new ClimateControl.Control(waiting?"LO":"21.5",waiting?"":"°C",21.5,0,0,true,waiting),new ClimateControl.Control("20.0","°C",20,0,0,true,false),
            new ClimateControl.Control("Level 2","",2,2,3,true,false),new ClimateControl.Control("Off","",0,0,3,!waiting,false),
            new ClimateControl.Control("On","",1,0,0,true,false),new ClimateControl.Control("Off","",0,0,0,true,false),new ClimateControl.Control("On","",1,0,0,true,false),new ClimateControl.Control("On","",1,0,0,true,false),true);
    }
    /** Heating on the left and cooling on the right, or the climate off. */
    static ClimateControl.State air(boolean on){
        ClimateControl.State s=climate(false);ClimateControl.Control none=new ClimateControl.Control("Off","",0,0,0,true,false);
        return new ClimateControl.State(s.driverTemperature,s.passengerTemperature,on?s.driverSeat:s.passengerSeat,s.passengerSeat,on?s.ac:none,on?s.auto:none,on?s.power:none,on?s.recirculation:none,true,on?ClimateControl.HEATING:0,on?ClimateControl.COOLING:0);
    }
    static Readings readings(double speed,double gear,double kw,double soc,double kwh,double oil,double rpm){
        Map<String,Double> v=new HashMap<String,Double>();
        v.put("speed.kmh",speed);v.put("gear",gear);v.put("power.kw",kw);v.put("soc.pct",soc);v.put("battery.kwh",kwh);v.put("rpm",rpm);
        v.put("climate.kw",1.2);v.put("oil.c",oil);v.put("coolant.c",90d);v.put("gearbox.c",82d);v.put("outside.c",8d);
        v.put("accel.lateral.g",-.2);v.put("accel.longitudinal.g",.48);
        v.put("trip.distance.km",speed>150?1234.5:23.6);v.put("trip.used.kwh",3.12);v.put("trip.fuel.l",.84);v.put("range.electric.km",24d);v.put("range.total.km",410d);v.put("volt.12",14.3);v.put("flow.engine",0d);v.put("flow.motor",1d);
        return new Readings(v,"14:32");
    }
}
