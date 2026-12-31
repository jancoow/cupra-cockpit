package moi3.dashboard;

import com.lge.mib3oi.dsi.base.ServiceManager;
import de.vw.mib.asl.clientapi.ASLClientAPIRegistry;
import de.vw.mib.asl.clientapi.car.fpa.CarDrivingModeAPI;
import de.vw.mib.asl.clientapi.car.fpa.CarDrivingModeAPI.Enumerations.CharismaOperationMode;
import de.vw.mib.asl.clientapi.car.fpa.CarDrivingModeAPI.Enumerations.CharismaProfiles;
import de.vw.mib.asl.clientapi.car.fpa.DrivingProfile;
import de.vw.mib.asl.clientapi.car.hybrid.CarHybridAPI;
import de.vw.mib.asl.clientapi.car.viewoptions.CarFeatureStatesBase.Enumerations.FunctionRestrictionInfo;
import de.vw.mib.asl.clientapi.car.viewoptions.FunctionState;
import de.vw.mib.asl.clientapi.car.viewoptions.drivingcharacteristics.CarDrivingCharacteristicsViewOptionsAPI;
import de.vw.mib.asl.clientapi.car.viewoptions.drivingcharacteristics.FunctionStateCharisma;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.function.LongSupplier;
import org.osgi.framework.ServiceReference;

/** Driving profile and hybrid mode, as the car reports them. Only a tap may change one, by the same request the factory screen uses. */
final class ModeControl {
    /** One choice, for example a profile. name is a short label in capitals such as COMFORT, SPORT, CUPRA, E-MODE or HYBRID. */
    static final class Option {
        final int id;final String name;final boolean selectable;
        Option(int id,String name,boolean selectable){this.id=id;this.name=name;this.selectable=selectable;}
    }
    /** options is empty when the car does not offer the group. active is the confirmed id or -1; pending the requested id or -1. */
    static final class Group {
        static final Group NONE=new Group(Collections.<Option>emptyList(),-1,-1);
        final List<Option> options;final int active,pending;
        Group(List<Option> options,int active,int pending){this.options=options;this.active=active;this.pending=pending;}
    }
    static final class State {
        static final State EMPTY=new State(Group.NONE,Group.NONE);
        final Group profile,hybrid;
        State(Group profile,Group hybrid){this.profile=profile;this.hybrid=hybrid;}
    }

    static final long PENDING_MS=5000,RETRY_MS=5000;

    /** The only access to the car. open and close never write; the two set methods send one factory request. */
    interface Car {
        /** Subscribes whatever is not subscribed yet; true when everything is. */
        boolean open(Listener listener)throws Exception;
        void close();
        void setProfile(int id)throws Exception;
        void setMode(int id)throws Exception;
    }
    /** Null or -1 means the car does not report a valid value. */
    interface Listener {
        void profiles(List<Option> options);
        void activeProfile(int id);
        void modes(List<Option> options);
        void activeMode(int id);
    }

    /** All decisions, without car classes. Callbacks may arrive on any thread, also from within open. */
    static final class Logic {
        private final Car car;private final LongSupplier clock;
        private boolean wanted,complete,tried;private long lastTry,requested;
        private List<Option> profiles,modes;private int profile=-1,mode=-1,pendingProfile=-1,pendingMode=-1;
        /** Callbacks of an earlier subscription are ignored. */
        private Listener current;
        Logic(Car car,LongSupplier clock){this.car=car;this.clock=clock;}

        synchronized void want(boolean visible) {
            if(!visible) {
                if(!wanted)return;
                wanted=false;current=null;complete=tried=false;profiles=modes=null;profile=mode=-1;
                try{car.close();}catch(Exception|LinkageError error){report("close",error);}
                return;
            }
            if(!wanted){wanted=true;current=listener();}
            long now=clock.getAsLong();
            if(complete||tried&&now-lastTry<RETRY_MS)return;
            tried=true;lastTry=now;
            try{complete=car.open(current);}catch(Exception|LinkageError error){report("source",error);}
        }
        synchronized State snapshot() {
            expire();
            Group first=group(profiles,profile,pendingProfile),second=group(modes,mode,pendingMode);
            return first==Group.NONE&&second==Group.NONE?State.EMPTY:new State(first,second);
        }
        synchronized void tapProfile(int id) {
            if(!allowed(profiles,profile,id))return;
            pendingProfile=id;requested=clock.getAsLong();
            // A failed call stays pending as well: it may have reached the car, and it is never repeated.
            try{car.setProfile(id);}catch(Exception|LinkageError error){report("profile request",error);}
        }
        synchronized void tapHybrid(int id) {
            if(!allowed(modes,mode,id))return;
            pendingMode=id;requested=clock.getAsLong();
            try{car.setMode(id);}catch(Exception|LinkageError error){report("mode request",error);}
        }
        private boolean allowed(List<Option> options,int active,int id) {
            expire();
            if(!wanted||options==null||active<0||active==id||pendingProfile>=0||pendingMode>=0)return false;
            for(Option option:options)if(option.id==id)return option.selectable;
            return false;
        }
        private void expire(){if((pendingProfile>=0||pendingMode>=0)&&clock.getAsLong()-requested>=PENDING_MS)pendingProfile=pendingMode=-1;}
        private static Group group(List<Option> options,int active,int pending) {
            if(options==null||options.isEmpty())return Group.NONE;
            if(active>=0)return new Group(options,active,pending);
            List<Option> locked=new ArrayList<>();
            for(Option option:options)locked.add(new Option(option.id,option.name,false));
            return new Group(Collections.unmodifiableList(locked),-1,pending);
        }
        private static List<Option> copy(List<Option> options){return options==null?null:Collections.unmodifiableList(new ArrayList<>(options));}
        private Listener listener() {
            return new Listener() {
                @Override public void profiles(List<Option> options){synchronized(Logic.this){if(current==this)profiles=copy(options);}}
                @Override public void modes(List<Option> options){synchronized(Logic.this){if(current==this)modes=copy(options);}}
                @Override public void activeProfile(int id){synchronized(Logic.this){if(current==this){profile=id;if(id>=0&&id==pendingProfile)pendingProfile=-1;}}}
                @Override public void activeMode(int id){synchronized(Logic.this){if(current==this){mode=id;if(id>=0&&id==pendingMode)pendingMode=-1;}}}
            };
        }
    }

    /** The profiles the SEAT/CUPRA screen knows (its DriveModeMapper); null for any other. */
    static String profileName(int id) {
        switch(id) {
            case CharismaProfiles.COMFORT:return "COMFORT";
            case CharismaProfiles.NORMAL:return "NORMAL";
            case CharismaProfiles.DYNAMIC:return "SPORT";
            case CharismaProfiles.OFFROAD_AUTO:return "OFFROAD";
            case CharismaProfiles.EFFICIENCY:return "ECO";
            case CharismaProfiles.RACE:return "CUPRA";
            case CharismaProfiles.INDIVIDUAL:return "INDIVIDUAL";
            case CharismaProfiles.OFFROAD_EXPERT:return "OFFROAD EXPERT";
            case CharismaProfiles.TORQUEVECTORING:return "DRIFT";
            default:return null;
        }
    }
    /** Null when the car reports no usable mode. */
    static int modeId(int id){return id>=CharismaOperationMode.EVMODE&&id<=CharismaOperationMode.HYBRIDSPORTMODE?id:-1;}
    static Option profileOption(int id,boolean available) {
        String name=profileName(id);
        // The factory asks for confirmation before the drift profile, so it stays with the factory screen.
        return name==null?null:new Option(id,name,available&&id!=CharismaProfiles.TORQUEVECTORING);
    }
    /** What the car says about one mode. */
    static final class Mode {
        static final Mode ABSENT=new Mode(false,false);
        final boolean exists,usable;
        Mode(boolean exists,boolean usable){this.exists=exists;this.usable=exists&&usable;}
    }
    /** The factory sends HYBRID only while E-MODE is available, and hold or charge only while battery control is. */
    static List<Option> modeOptions(Mode electric,Mode hybrid,Mode control,Mode charging) {
        List<Option> options=new ArrayList<>();
        if(electric.exists)options.add(new Option(CharismaOperationMode.EVMODE,"E-MODE",electric.usable));
        if(hybrid.exists)options.add(new Option(CharismaOperationMode.HYBRIDMODE,"HYBRID",hybrid.usable&&electric.usable));
        if(control.exists)options.add(new Option(CharismaOperationMode.SOCCONTROLMODE,"HOLD",control.usable));
        if(control.exists&&charging.exists)options.add(new Option(CharismaOperationMode.CHARGINGMODE,"CHARGE",control.usable&&charging.usable));
        return options;
    }

    private static final class FactoryCar implements Car {
        /** Factory value of BMAClientAPICommunicator for "no target level". */
        private static final int NO_LEVEL=255;
        private CarDrivingModeAPI driving;private CarDrivingCharacteristicsViewOptionsAPI view;private CarHybridAPI hybrid;
        private CarDrivingModeAPI.Listener drivingListener;private CarDrivingCharacteristicsViewOptionsAPI.Listener viewListener;

        @Override public boolean open(Listener listener) {
            ServiceReference reference=ServiceManager.bundleContext.getServiceReference(ASLClientAPIRegistry.class.getName());
            if(reference==null)return false;
            ASLClientAPIRegistry registry=(ASLClientAPIRegistry)ServiceManager.bundleContext.getService(reference);
            if(registry==null)return false;
            if(driving==null) {
                CarDrivingModeAPI api=(CarDrivingModeAPI)registry.getAPI(CarDrivingModeAPI.class,0);
                if(api!=null) {
                    // Set before subscribing, so that close also undoes a partial subscription.
                    driving=api;drivingListener=driving(listener);
                    api.attributes().subscribe(drivingListener,CarDrivingModeAPI.Attributes.CurrentProfile);
                    api.attributes().subscribe(drivingListener,CarDrivingModeAPI.Attributes.DrivingProfiles);
                    api.attributes().subscribe(drivingListener,CarDrivingModeAPI.Attributes.ActiveOperationMode);
                }
            }
            if(view==null) {
                CarDrivingCharacteristicsViewOptionsAPI api=(CarDrivingCharacteristicsViewOptionsAPI)registry.getAPI(CarDrivingCharacteristicsViewOptionsAPI.class,0);
                if(api!=null) {
                    view=api;viewListener=view(listener);
                    api.attributes().subscribe(viewListener,CarDrivingCharacteristicsViewOptionsAPI.Attributes.Charisma);
                }
            }
            if(hybrid==null)hybrid=(CarHybridAPI)registry.getAPI(CarHybridAPI.class,0);
            return driving!=null&&view!=null&&hybrid!=null;
        }
        @Override public void close() {
            CarDrivingModeAPI first=driving;CarDrivingCharacteristicsViewOptionsAPI second=view;
            driving=null;view=null;hybrid=null;
            if(first!=null)for(int attribute:new int[]{CarDrivingModeAPI.Attributes.CurrentProfile,CarDrivingModeAPI.Attributes.DrivingProfiles,CarDrivingModeAPI.Attributes.ActiveOperationMode})
                try{first.attributes().unsubscribe(drivingListener,attribute);}catch(Exception|LinkageError error){report("unsubscribe",error);}
            if(second!=null)try{second.attributes().unsubscribe(viewListener,CarDrivingCharacteristicsViewOptionsAPI.Attributes.Charisma);}
                catch(Exception|LinkageError error){report("unsubscribe",error);}
            drivingListener=null;viewListener=null;
        }
        /** As DriveModeApiCommunicator.setActiveDriveMode of the factory profile screen. */
        @Override public void setProfile(int id){driving.requests().setCurrentProfile(new CarDrivingModeAPI.Response.Adapter(),id);}
        /** As BMAClientAPICommunicator of the factory hybrid screen: hold and charge first set the battery trend. */
        @Override public void setMode(int id) {
            CarDrivingModeAPI.Requests requests=driving.requests();
            if(id==CharismaOperationMode.SOCCONTROLMODE)trend(CarHybridAPI.Enumerations.TrendSelection.HOLD);
            else if(id==CharismaOperationMode.CHARGINGMODE)trend(CarHybridAPI.Enumerations.TrendSelection.INCREASE);
            requests.setActiveOperationMode(new CarDrivingModeAPI.Response.Adapter(),id);
        }
        private void trend(int trend) {
            if(hybrid==null)throw new IllegalStateException("battery control is not connected");
            hybrid.requests().setHybridChargeTrend(new CarHybridAPI.Response.Adapter(),NO_LEVEL,trend);
        }
        private static CarDrivingModeAPI.Listener driving(Listener target) {
            return new CarDrivingModeAPI.Listener.Adapter() {
                @Override public void updateCurrentProfile(boolean valid,int id){target.activeProfile(valid&&profileName(id)!=null?id:-1);}
                @Override public void updateActiveOperationMode(boolean valid,int id){target.activeMode(valid?modeId(id):-1);}
                @Override public void updateDrivingProfiles(boolean valid,DrivingProfile.List list) {
                    List<Option> options=null;
                    try {
                        if(valid&&list!=null) {
                            List<Option> found=new ArrayList<>();
                            for(int i=0;i<list.size();i++) {
                                DrivingProfile item=(DrivingProfile)list.get(i);
                                if(item==null||!item.isProfileIdSet())continue;
                                // A profile with sub-profiles opens a further choice in the factory screen, so it is only shown here.
                                boolean further=item.isHasSubprofilesSet()&&item.getHasSubprofiles();
                                Option option=profileOption(item.getProfileId(),!further&&item.isProfileAvailableSet()&&item.getProfileAvailable());
                                if(option!=null)found.add(option);
                            }
                            options=found;
                        }
                    }catch(Exception|LinkageError error){report("profile list",error);}
                    target.profiles(options);
                }
            };
        }
        private static CarDrivingCharacteristicsViewOptionsAPI.Listener view(Listener target) {
            return new CarDrivingCharacteristicsViewOptionsAPI.Listener.Adapter() {
                @Override public void updateCharisma(boolean valid,FunctionStateCharisma value) {
                    List<Option> options=null;
                    try {
                        if(valid&&value!=null)options=modeOptions(mode(value.getEvMode()),mode(value.getHybridMode()),mode(value.getSocControlMode()),mode(value.getChargingMode()));
                    }catch(Exception|LinkageError error){report("mode list",error);}
                    target.modes(options);
                }
            };
        }
        /** The hybrid screen offers a mode when it is available and its restriction is NORMAL. */
        private static Mode mode(FunctionState state) {
            if(state==null||!state.isIsExistentSet()||!state.getIsExistent())return Mode.ABSENT;
            return new Mode(true,state.isIsAvailableSet()&&state.getIsAvailable()&&state.isRestrictionSet()&&state.getRestriction()==FunctionRestrictionInfo.NORMAL);
        }
    }

    private static final Logic logic=new Logic(new FactoryCar(),()->System.nanoTime()/1000000);
    private ModeControl(){}
    private static void report(String what,Throwable error){System.err.println("[MODE CONTROL] "+what+" failed: "+error);}
    /** Call on every tick on the HMI thread: true while the page is shown. Repeated calls are free. */
    static void want(boolean visible){logic.want(visible);}
    static State snapshot(){return logic.snapshot();}
    static void tapProfile(int id){logic.tapProfile(id);}
    static void tapHybrid(int id){logic.tapHybrid(id);}
}
