package moi3.dashboard;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

public final class MusicControlTest {
    private static int checks;
    private static void check(boolean ok,String what){checks++;if(!ok)throw new AssertionError(what);}

    private static final class FakeCar implements MusicControl.Car {
        final List<String> sent=new ArrayList<>();int opens,closes;boolean ready=true,fail;MusicControl.Listener listener;
        @Override public boolean open(MusicControl.Listener target){opens++;listener=target;return ready;}
        @Override public void close(){closes++;if(fail)throw new IllegalStateException("test");}
        @Override public void skip(int route,boolean forward){send((forward?"next":"previous")+route);}
        @Override public void play(int route,boolean play){send((play?"play":"pause")+route);}
        private void send(String what){sent.add(what);if(fail)throw new NoSuchMethodError("test");}
        /** The requests since the last call. */
        String take(){String all=String.join(",",sent);sent.clear();return all;}
    }
    private static MusicControl.PhoneState phone(int play,boolean toggle,boolean controls) {
        return new MusicControl.PhoneState(new MusicControl.Track(" Song\n","Artist",null),play,61000,200000,toggle,controls);
    }
    private static void tapAll(MusicControl.Logic logic){logic.tapSkip(false);logic.tapPlay();logic.tapSkip(true);}

    public static void main(String[] args) {
        long[] time={-50};FakeCar car=new FakeCar();MusicControl.Logic logic=new MusicControl.Logic(car,()->time[0]);
        check(logic.snapshot()==MusicControl.State.EMPTY,"empty before start");
        logic.want(false);tapAll(logic);check(car.opens==0&&car.closes==0&&car.sent.isEmpty(),"idle without want");
        car.ready=false;logic.want(true);logic.want(true);check(car.opens==1,"no retry at once");
        time[0]+=5000;car.ready=true;logic.want(true);time[0]+=9000;logic.want(true);check(car.opens==2,"one retry, then complete");
        tapAll(logic);check(car.sent.isEmpty()&&logic.snapshot().source.isEmpty(),"nothing reported, nothing sent");

        MusicControl.Listener in=car.listener;
        in.context(8);check(logic.snapshot().source.equals("Android Auto"),"source name");tapAll(logic);check(car.sent.isEmpty(),"no phone data yet");
        in.phone(phone(MusicControl.PLAYING,true,false));logic.tapSkip(true);check(car.sent.isEmpty(),"no phone keys yet");
        in.phone(phone(MusicControl.PLAYING,true,true));MusicControl.State s=logic.snapshot();
        check(s.track.title.equals("Song")&&s.track.album.isEmpty()&&s.progress()&&s.play==MusicControl.PLAYING,"phone track");
        logic.tapPlay();logic.tapPlay();check(car.take().equals("pause3")&&!logic.snapshot().toggle,"second tap waits");
        in.phone(phone(MusicControl.PLAYING,true,true));logic.tapPlay();check(car.sent.isEmpty(),"old state still waits");
        in.phone(phone(MusicControl.PAUSED,true,true));logic.tapPlay();check(car.take().equals("play3"),"play after report");
        time[0]+=2000;check(car.sent.isEmpty(),"never repeated");logic.tapPlay();check(car.take().equals("play3"),"new tap after the wait");
        logic.tapSkip(true);logic.tapSkip(false);check(car.take().equals("next3,previous3"),"phone skip");
        in.phone(phone(MusicControl.PAUSED,false,true));time[0]+=2000;logic.tapPlay();check(car.sent.isEmpty(),"no play and pause support");

        in.context(2);in.media(new MusicControl.Track("Other","",""));check(logic.snapshot().source.equals("Media"),"generic media name");
        in.mediaSource("My phone");in.mediaTotal(1000);in.mediaElapsed(2000);s=logic.snapshot();
        check(s.source.equals("My phone")&&s.track.title.equals("Other")&&!s.progress(),"impossible progress is hidden");
        logic.tapSkip(true);check(car.sent.isEmpty(),"capabilities decide");
        in.mediaButtons(false,true,true);tapAll(logic);check(car.take().equals("next2"),"play state unknown");
        in.mediaPlay(MusicControl.PAUSED);logic.tapPlay();check(car.take().equals("play2"),"media play");
        in.mediaState(19);s=logic.snapshot();check(s.track.empty()&&!s.next&&!s.toggle,"source without media");
        in.mediaState(0);check(logic.snapshot().next,"source back");

        in.context(1);tapAll(logic);check(car.sent.isEmpty(),"no station yet");
        in.station("Radio 1",false);s=logic.snapshot();check(s.station&&s.track.title.equals("Radio 1")&&!s.toggle&&s.play<0,"station");
        tapAll(logic);check(car.take().equals("previous1,next1"),"station buttons");
        in.station("Talk",true);tapAll(logic);check(car.sent.isEmpty(),"podcast buttons stay off");

        in.context(13);s=logic.snapshot();check(s.source.equals("App")&&!s.next&&s.track.empty(),"limited source");tapAll(logic);check(car.sent.isEmpty(),"limited source buttons");
        in.context(-1);check(logic.snapshot().source.isEmpty(),"no source");


        in.context(1);in.station("Radio 1",false);car.fail=true;logic.tapSkip(true);check(car.take().equals("next1"),"failure is contained");logic.want(true);check(car.sent.isEmpty(),"failure is not repeated");
        logic.want(false);logic.want(false);check(car.closes==1&&logic.snapshot()==MusicControl.State.EMPTY,"closed once");
        in.context(8);in.phone(phone(1,true,true));tapAll(logic);check(car.sent.isEmpty()&&logic.snapshot()==MusicControl.State.EMPTY,"late values ignored");
        car.fail=false;logic.want(true);in.context(8);check(logic.snapshot().source.isEmpty()&&car.listener!=in,"old subscription ignored after reopen");

        for(int state:Arrays.asList(1,3,4))check(MusicControl.phonePlay(state)==MusicControl.PLAYING,"phone playing");
        check(MusicControl.phonePlay(0)==MusicControl.PAUSED&&MusicControl.phonePlay(2)==MusicControl.PAUSED&&MusicControl.phonePlay(-1)==MusicControl.UNKNOWN,"phone paused");
        check(SongText.time(61999).equals("1:01")&&SongText.time(3725000).equals("1:02:05"),"time");
        check(SongText.heavyCut("Short",1400,68).equals("Short")&&SongText.heavyCut(new String(new char[90]).replace("\0","W"),1400,68).length()<20,"title cut");
        check(car.sent.isEmpty(),"no request on its own");
        System.out.println("MusicControlTest: "+checks+" checks passed");
    }
}
