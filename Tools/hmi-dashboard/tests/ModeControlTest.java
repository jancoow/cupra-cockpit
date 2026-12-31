package moi3.dashboard;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

public final class ModeControlTest {
    private static int checks;
    private static void check(boolean ok,String what){checks++;if(!ok)throw new AssertionError(what);}

    private static final class FakeCar implements ModeControl.Car {
        final List<String> writes=new ArrayList<>();int opens,closes;boolean ready=true,fail;ModeControl.Listener listener;
        @Override public boolean open(ModeControl.Listener target){opens++;listener=target;return ready;}
        @Override public void close(){closes++;}
        @Override public void setProfile(int id){writes.add("P"+id);if(fail)throw new NoSuchMethodError("test");}
        @Override public void setMode(int id){writes.add("M"+id);if(fail)throw new IllegalStateException("test");}
        void report() {
            listener.profiles(Arrays.asList(ModeControl.profileOption(1,true),ModeControl.profileOption(3,true),ModeControl.profileOption(6,false),ModeControl.profileOption(16,true)));
            listener.activeProfile(1);
            ModeControl.Mode on=new ModeControl.Mode(true,true);
            listener.modes(ModeControl.modeOptions(on,on,ModeControl.Mode.ABSENT,ModeControl.Mode.ABSENT));listener.activeMode(1);
        }
    }
    public static void main(String[] args) {
        long[] time={-50};FakeCar car=new FakeCar();ModeControl.Logic logic=new ModeControl.Logic(car,()->time[0]);
        check(logic.snapshot()==ModeControl.State.EMPTY,"empty before start");
        logic.want(false);logic.tapProfile(3);
        check(car.opens==0&&car.closes==0&&car.writes.isEmpty(),"idle without want");
        car.ready=false;logic.want(true);logic.want(true);check(car.opens==1,"no retry at once");
        time[0]+=5000;car.ready=true;logic.want(true);time[0]+=9000;logic.want(true);
        check(car.opens==2,"retry until connected, then stop");
        check(logic.snapshot().profile==ModeControl.Group.NONE,"nothing reported");
        car.listener.profiles(Arrays.asList(ModeControl.profileOption(3,true)));
        check(!logic.snapshot().profile.options.get(0).selectable,"locked without active profile");
        logic.tapProfile(3);car.report();
        ModeControl.State state=logic.snapshot();
        check(car.writes.isEmpty(),"no write on open, retry or report");
        check(state.profile.active==1&&state.profile.pending==-1&&state.profile.options.size()==4&&state.hybrid.options.size()==2,"reported state");
        check(state.profile.options.get(1).name.equals("SPORT")&&state.profile.options.get(2).name.equals("CUPRA"),"names");

        logic.tapProfile(1);logic.tapProfile(6);logic.tapProfile(16);logic.tapProfile(7);logic.tapHybrid(1);logic.tapHybrid(5);
        check(car.writes.isEmpty(),"active, unavailable, confirmed-by-factory and unlisted options are ignored");
        logic.tapProfile(3);logic.tapProfile(3);logic.tapHybrid(2);
        check(car.writes.equals(Arrays.asList("P3")),"one write; others blocked while pending");
        check(logic.snapshot().profile.pending==3&&logic.snapshot().profile.active==1,"active stays confirmed value");
        car.listener.activeProfile(1);check(logic.snapshot().profile.pending==3,"other value does not confirm");
        car.listener.activeProfile(3);state=logic.snapshot();
        check(state.profile.pending==-1&&state.profile.active==3,"confirmed");

        logic.tapHybrid(2);time[0]+=4999;check(logic.snapshot().hybrid.pending==2,"pending before five seconds");
        time[0]+=1;state=logic.snapshot();
        check(state.hybrid.pending==-1&&state.hybrid.active==1,"timeout keeps the car's value");
        check(car.writes.equals(Arrays.asList("P3","M2")),"no retry after timeout");
        car.fail=true;logic.tapHybrid(2);logic.tapProfile(1);car.fail=false;
        check(car.writes.size()==3&&logic.snapshot().hybrid.pending==2,"failed request is not repeated");

        ModeControl.Listener old=car.listener;logic.want(false);logic.want(false);
        check(car.closes==1&&logic.snapshot()==ModeControl.State.EMPTY,"close once and forget");
        old.activeProfile(1);old.profiles(Arrays.asList(ModeControl.profileOption(1,true)));
        check(logic.snapshot()==ModeControl.State.EMPTY,"late callback ignored");
        logic.want(true);car.report();logic.tapProfile(3);
        check(car.opens==3&&car.writes.size()==3,"reopen does not write or drop the pending change");
        time[0]+=5000;logic.tapProfile(3);check(car.writes.size()==4,"tap works again");
        car.listener.profiles(null);car.listener.modes(null);check(logic.snapshot()==ModeControl.State.EMPTY,"invalid lists");

        ModeControl.Mode on=new ModeControl.Mode(true,true),off=new ModeControl.Mode(true,false),none=ModeControl.Mode.ABSENT;
        List<ModeControl.Option> modes=ModeControl.modeOptions(on,on,on,on);
        check(modes.size()==4&&modes.get(2).id==5&&modes.get(3).id==4&&modes.get(3).selectable,"hold and charge when offered");
        check(ModeControl.modeOptions(none,none,none,on).isEmpty(),"charge needs battery control");
        modes=ModeControl.modeOptions(off,on,off,on);
        for(ModeControl.Option option:modes)check(!option.selectable,"restricted "+option.name);
        check(ModeControl.profileOption(15,true)==null&&ModeControl.profileOption(255,true)==null,"unknown profiles left out");
        check(ModeControl.modeId(0)==-1&&ModeControl.modeId(255)==-1&&ModeControl.modeId(1)==1,"mode ids");
        System.out.println("ModeControlTest: "+checks+" checks passed");
    }
}
