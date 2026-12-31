package moi3.dashboard;

import com.lge.mib3oi.dsi.base.ServiceManager;
import de.vw.mib.asl.api.smartphoneintegration.ASLSmartphoneIntegrationAPI;
import de.vw.mib.asl.api.smartphoneintegration.media.ASLSmartPhoneIntegrationNowPlayingInformationConstants;
import de.vw.mib.asl.api.smartphoneintegration.media.ASLSmartPhoneIntegrationNowPlayingInformationControlsUpdaterAdapter;
import de.vw.mib.asl.api.smartphoneintegration.media.ASLSmartPhoneIntegrationNowPlayingInformationListenerAdapter;
import de.vw.mib.asl.api.smartphoneintegration.media.ASLSmartPhoneIntegrationTrackData;
import de.vw.mib.asl.baseservice.entertainmentmanager.CurrentEntertainmentContextBaseService;
import de.vw.mib.asl.baseservice.entertainmentmanager.CurrentEntertainmentContextBaseService.Enumerations.EntertainmentContext;
import de.vw.mib.asl.baseservice.media.Capabilities;
import de.vw.mib.asl.baseservice.media.MultimediaBaseService;
import de.vw.mib.asl.baseservice.media.MultimediaBaseService.Enumerations.PlayerState;
import de.vw.mib.asl.baseservice.media.MultimediaBaseService.Enumerations.SourceState;
import de.vw.mib.asl.baseservice.media.TrackInfo;
import de.vw.mib.asl.baseservice.radio.RadioBaseServiceSeatAPI;
import de.vw.mib.asl.baseservice.radio.Station;
import de.vw.mib.asl.clientapi.ASLClientAPIRegistry;
import de.vw.mib.asl.clientapi.media.PlayerAPI;
import de.vw.mib.asl.clientapi.media.SourceInfo;
import de.vw.mib.asl.framework.api.framework.component.ASLComponentAPICallback;
import de.vw.mib.asl.framework.api.framework.component.ASLComponentRegistry;
import java.util.ArrayList;
import java.util.List;
import java.util.function.LongSupplier;
import org.osgi.framework.ServiceReference;

/** What the car plays now, by the routes of the factory's SEAT multimedia tile. Only a tap sends a request, and only once. */
final class MusicControl {
    static final int UNKNOWN=-1,PAUSED=0,PLAYING=1;
    /** Texts are never null; times are milliseconds, or -1 when the car does not report them. */
    static final class State {
        static final State EMPTY=new State("",Track.NONE,false,UNKNOWN,-1,-1,false,false,false);
        final String source;final Track track;final int play;final long elapsed,total;
        /** station: the title is a radio station. previous, toggle and next: the source accepts that button now. */
        final boolean station,previous,toggle,next;
        State(String source,Track track,boolean station,int play,long elapsed,long total,boolean previous,boolean toggle,boolean next) {
            this.source=source;this.track=track;this.station=station;this.play=play;this.elapsed=elapsed;this.total=total;
            this.previous=previous;this.toggle=toggle;this.next=next;
        }
        boolean progress(){return total>0&&elapsed>=0&&elapsed<=total;}
    }
    static final class Track {
        static final Track NONE=new Track("","","");
        final String title,artist,album;
        /** Address of the cover for the factory image loader, or "". */
        final String cover;
        Track(String title,String artist,String album){this(title,artist,album,"");}
        Track(String title,String artist,String album,String cover){this.title=clean(title);this.artist=clean(artist);this.album=clean(album);this.cover=cover==null?"":cover.trim();}
        Track with(String cover){return new Track(title,artist,album,cover);}
        boolean empty(){return title.isEmpty()&&artist.isEmpty()&&album.isEmpty();}
    }
    static final long RETRY_MS=5000,TOGGLE_MS=2000;
    static final int NONE=0,RADIO=1,MEDIA=2,PHONE=3,OTHER=4;

    /** The only access to the car. open and close never send a request; every other method sends exactly one. */
    interface Car {
        /** Subscribes whatever is not subscribed yet; true when everything is. */
        boolean open(Listener listener)throws Exception;
        void close();
        /** route is RADIO, MEDIA or PHONE. */
        void skip(int route,boolean forward)throws Exception;
        /** route is MEDIA or PHONE. */
        void play(int route,boolean play)throws Exception;
    }
    /** Values the car does not report validly arrive as null, -1 or false. */
    interface Listener {
        void context(int context);
        void media(Track track);
        void mediaSource(String name);
        void mediaState(int state);
        void mediaPlay(int play);
        void mediaButtons(boolean previous,boolean toggle,boolean next);
        void mediaElapsed(long millis);
        void mediaTotal(long millis);
        void station(String name,boolean podcast);
        void phone(PhoneState state);
    }
    /** Android Auto, CarPlay and MirrorLink share one factory feed. */
    static final class PhoneState {
        static final PhoneState NONE=new PhoneState(Track.NONE,UNKNOWN,-1,-1,false,false);
        final Track track;final int play;final long elapsed,total;final boolean toggle,controls;
        PhoneState(Track track,int play,long elapsed,long total,boolean toggle,boolean controls){this.track=track;this.play=play;this.elapsed=elapsed;this.total=total;this.toggle=toggle;this.controls=controls;}
    }

    /** All decisions, without car calls. Callbacks may arrive on any thread, also from within open. */
    static final class Logic {
        private final Car car;private final LongSupplier clock;
        private boolean wanted,complete,tried;private long lastTry,toggled;
        /** The play state that a tap is waiting to see changed, or UNKNOWN. */
        private int waiting=UNKNOWN;
        private int context,mediaState,mediaPlay;private long elapsed,total;
        private Track media;private String mediaSource,station;private boolean podcast,previous,toggle,next;private PhoneState phone;
        /** Callbacks of an earlier subscription are ignored. */
        private Listener current;
        Logic(Car car,LongSupplier clock){this.car=car;this.clock=clock;forget();}

        private void forget() {
            context=mediaState=-1;mediaPlay=waiting=UNKNOWN;elapsed=total=-1;media=Track.NONE;mediaSource=station="";
            podcast=previous=toggle=next=false;phone=PhoneState.NONE;
        }
        synchronized void want(boolean visible) {
            if(!visible) {
                if(!wanted)return;
                wanted=false;current=null;complete=tried=false;forget();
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
            if(!wanted)return State.EMPTY;
            switch(route(context)) {
                case RADIO:
                    // What next and previous do during a podcast is not known, so they stay off.
                    boolean skip=!podcast&&!station.isEmpty();
                    return new State("Radio",new Track(station,"",""),true,UNKNOWN,-1,-1,skip,false,skip);
                case MEDIA:
                    if(mediaState>=0&&mediaState!=SourceState.OK&&mediaState!=SourceState.LOADING_TITLE)
                        return new State(name(mediaSource,"Media"),Track.NONE,false,UNKNOWN,-1,-1,false,false,false);
                    return new State(name(mediaSource,"Media"),media,false,mediaPlay,elapsed,total,previous,toggle&&mediaPlay>=0&&!waiting(),next);
                case PHONE:
                    boolean known=phone.controls&&(!phone.track.empty()||phone.play>=0);
                    return new State(sourceName(context),phone.track,false,phone.play,phone.elapsed,phone.total,known,known&&phone.toggle&&phone.play>=0&&!waiting(),known);
                case OTHER:return new State(sourceName(context),Track.NONE,false,UNKNOWN,-1,-1,false,false,false);
                default:return new State("",Track.NONE,false,UNKNOWN,-1,-1,false,false,false);
            }
        }
        synchronized void tapSkip(boolean forward) {
            State state=snapshot();if(!(forward?state.next:state.previous))return;
            try{car.skip(route(context),forward);}catch(Exception|LinkageError error){report("skip request",error);}
        }
        synchronized void tapPlay() {
            State state=snapshot();if(!state.toggle)return;
            // The phone only knows a toggle, so a second tap waits until the car reports the first one.
            waiting=state.play;toggled=clock.getAsLong();
            try{car.play(route(context),state.play!=PLAYING);}catch(Exception|LinkageError error){report("play request",error);}
        }
        private boolean waiting(){return waiting!=UNKNOWN&&clock.getAsLong()-toggled<TOGGLE_MS;}
        private void played(int route,int play){if(route==route(context)&&play!=waiting)waiting=UNKNOWN;}
        private Listener listener() {
            return new Listener() {
                @Override public void context(int value){synchronized(Logic.this){if(current==this){if(context!=value)waiting=UNKNOWN;context=value;}}}
                @Override public void media(Track track){synchronized(Logic.this){if(current==this)media=track==null?Track.NONE:track;}}
                @Override public void mediaSource(String name){synchronized(Logic.this){if(current==this)mediaSource=clean(name);}}
                @Override public void mediaState(int state){synchronized(Logic.this){if(current==this)mediaState=state;}}
                @Override public void mediaPlay(int play){synchronized(Logic.this){if(current==this){mediaPlay=play;played(MEDIA,play);}}}
                @Override public void mediaButtons(boolean back,boolean pause,boolean forward){synchronized(Logic.this){if(current==this){previous=back;toggle=pause;next=forward;}}}
                @Override public void mediaElapsed(long millis){synchronized(Logic.this){if(current==this)elapsed=millis;}}
                @Override public void mediaTotal(long millis){synchronized(Logic.this){if(current==this)total=millis;}}
                @Override public void station(String name,boolean isPodcast){synchronized(Logic.this){if(current==this){station=clean(name);podcast=isPodcast;}}}
                @Override public void phone(PhoneState state){synchronized(Logic.this){if(current==this){phone=state==null?PhoneState.NONE:state;played(PHONE,phone.play);}}}
            };
        }
    }

    /** The grouping of the factory tile (GeneralService.sendCurrentAudio). */
    static int route(int context) {
        switch(context) {
            case EntertainmentContext.TUNER:return RADIO;
            case EntertainmentContext.MEDIA:return MEDIA;
            case EntertainmentContext.CARPLAY:case EntertainmentContext.ANDROIDAUTO:case EntertainmentContext.MIRRORLINK:return PHONE;
            default:return sourceName(context).isEmpty()?NONE:OTHER;
        }
    }
    static String sourceName(int context) {
        switch(context) {
            case EntertainmentContext.TUNER:return "Radio";
            case EntertainmentContext.MEDIA:return "Media";
            case EntertainmentContext.TV_TUNER:return "TV";
            case EntertainmentContext.CARPLAY:return "CarPlay";
            case EntertainmentContext.ANDROIDAUTO:return "Android Auto";
            case EntertainmentContext.MIRRORLINK:return "MirrorLink";
            case EntertainmentContext.CARLIFE:return "CarLife";
            case EntertainmentContext.BROWSER:case EntertainmentContext.WAP_NODE:return "App";
            default:return "";
        }
    }
    private static String name(String reported,String otherwise){return reported.isEmpty()?otherwise:reported;}
    static String clean(String text){return text==null?"":text.replaceAll("[\\s\\p{Z}\\p{C}]+"," ").trim();}

    private static final class FactoryCar implements Car {
        private final Phone phone=new Phone();
        /** One entry for each subscribed attribute, so that close also undoes a partial subscription. */
        private final List<Runnable> undo=new ArrayList<>();
        private CurrentEntertainmentContextBaseService general;private MultimediaBaseService media;private PlayerAPI player;
        private RadioBaseServiceSeatAPI radio;

        @Override public boolean open(Listener target) {
            boolean phoneReady=phone.open(target);
            ASLClientAPIRegistry registry=service(ASLClientAPIRegistry.class);
            if(registry==null)return false;
            if(general==null) {
                CurrentEntertainmentContextBaseService api=(CurrentEntertainmentContextBaseService)registry.getAPI(CurrentEntertainmentContextBaseService.class,0);
                if(api!=null) {
                    general=api;CurrentEntertainmentContextBaseService.Listener listener=general(target);int id=CurrentEntertainmentContextBaseService.Attributes.CurrentEntertainmentContext;
                    undo.add(()->api.attributes().unsubscribe(listener,id));api.attributes().subscribe(listener,id);
                }
            }
            if(media==null) {
                MultimediaBaseService api=(MultimediaBaseService)registry.getAPI(MultimediaBaseService.class,0);
                if(api!=null) {
                    media=api;MultimediaBaseService.Listener listener=media(target);
                    for(int id:new int[]{MultimediaBaseService.Attributes.CurrentSourceState,MultimediaBaseService.Attributes.TrackInfo,MultimediaBaseService.Attributes.Capabilities,MultimediaBaseService.Attributes.PlayerState}) {
                        undo.add(()->api.attributes().unsubscribe(listener,id));api.attributes().subscribe(listener,id);
                    }
                }
            }
            if(player==null) {
                PlayerAPI api=(PlayerAPI)registry.getAPI(PlayerAPI.class,0);
                if(api!=null) {
                    player=api;PlayerAPI.Listener listener=player(target);
                    for(int id:new int[]{PlayerAPI.Attributes.CurrentSource,PlayerAPI.Attributes.CurrentTrackInfo,PlayerAPI.Attributes.ElapsedTime}) {
                        undo.add(()->api.attributes().unsubscribe(listener,id));api.attributes().subscribe(listener,id);
                    }
                }
            }
            if(radio==null) {
                RadioBaseServiceSeatAPI api=(RadioBaseServiceSeatAPI)registry.getAPI(RadioBaseServiceSeatAPI.class,0);
                if(api!=null) {
                    radio=api;RadioBaseServiceSeatAPI.Listener listener=radio(target);int id=RadioBaseServiceSeatAPI.Attributes.ActiveRadioStation;
                    undo.add(()->api.attributes().unsubscribe(listener,id));api.attributes().subscribe(listener,id);
                }
            }
            return phoneReady&&general!=null&&media!=null&&player!=null&&radio!=null;
        }
        @Override public void close() {
            phone.close();
            for(Runnable step:undo)try{step.run();}catch(Exception|LinkageError error){report("unsubscribe",error);}
            undo.clear();general=null;media=null;player=null;radio=null;
        }
        /** As TunerClientApiCommunicator, MediaClientApiCommunicator and PlayingInfoClientAPICommunicator of the factory tile. */
        @Override public void skip(int route,boolean forward) {
            if(route==PHONE){phone.skip(forward);return;}
            if(route==RADIO) {
                RadioBaseServiceSeatAPI.Requests requests=radio.requests();RadioBaseServiceSeatAPI.Response response=new RadioBaseServiceSeatAPI.Response.Adapter();
                if(forward)requests.activateNextStation(response);else requests.activatePreviousStation(response);
            }else{
                MultimediaBaseService.Requests requests=media.requests();MultimediaBaseService.Response response=new MultimediaBaseService.Response.Adapter();
                if(forward)requests.skipForward(response);else requests.skipBackward(response);
            }
        }
        @Override public void play(int route,boolean play) {
            if(route==PHONE)phone.toggle();
            else media.requests().setPlayerState(new MultimediaBaseService.Response.Adapter(),play?PlayerState.PLAYING:PlayerState.PAUSE);
        }
        private static CurrentEntertainmentContextBaseService.Listener general(Listener target) {
            return new CurrentEntertainmentContextBaseService.Listener.Adapter() {
                @Override public void updateCurrentEntertainmentContext(boolean valid,int context){target.context(valid?context:-1);}
            };
        }
        private static MultimediaBaseService.Listener media(Listener target) {
            return new MultimediaBaseService.Listener.Adapter() {
                @Override public void updateCurrentSourceState(boolean valid,int state){target.mediaState(valid?state:-1);}
                @Override public void updatePlayerState(boolean valid,int state){target.mediaPlay(!valid?UNKNOWN:state==PlayerState.PLAYING?PLAYING:state==PlayerState.PAUSE?PAUSED:UNKNOWN);}
                @Override public void updateTrackInfo(boolean valid,TrackInfo info) {
                    Track track=null;
                    try {
                        if(valid&&info!=null)track=new Track(info.isTitleSet()?info.getTitle():"",info.isArtistSet()?info.getArtist():"",info.isAlbumSet()?info.getAlbum():"",info.isCoverSet()&&info.getCover()!=null?info.getCover().getUrl():"");
                    }catch(Exception|LinkageError error){report("track",error);}
                    target.media(track);
                }
                @Override public void updateCapabilities(boolean valid,Capabilities can) {
                    boolean previous=false,toggle=false,next=false;
                    try {
                        if(valid&&can!=null) {
                            previous=can.isSkipBackwardSet()&&can.getSkipBackward();toggle=can.isPlayPauseSet()&&can.getPlayPause();next=can.isSkipForwardSet()&&can.getSkipForward();
                        }
                    }catch(Exception|LinkageError error){report("buttons",error);}
                    target.mediaButtons(previous,toggle,next);
                }
            };
        }
        private static PlayerAPI.Listener player(Listener target) {
            return new PlayerAPI.Listener.Adapter() {
                @Override public void updateElapsedTime(boolean valid,int millis){target.mediaElapsed(valid?millis:-1);}
                @Override public void updateCurrentTrackInfo(boolean valid,de.vw.mib.asl.clientapi.media.TrackInfo info) {
                    long total=-1;
                    try{if(valid&&info!=null&&info.isTotalTimeSet())total=info.getTotalTime();}catch(Exception|LinkageError error){report("track time",error);}
                    target.mediaTotal(total);
                }
                @Override public void updateCurrentSource(boolean valid,SourceInfo info) {
                    String name="";
                    try{if(valid&&info!=null&&info.isNameSet())name=info.getName();}catch(Exception|LinkageError error){report("source name",error);}
                    target.mediaSource(name);
                }
            };
        }
        private static RadioBaseServiceSeatAPI.Listener radio(Listener target) {
            return new RadioBaseServiceSeatAPI.Listener.Adapter() {
                @Override public void updateActiveRadioStation(boolean valid,Station station) {
                    String name="";boolean podcast=false;
                    try {
                        if(valid&&station!=null) {
                            podcast=station.isIsPodcastSet()&&station.getIsPodcast();
                            if(station.isNameSet())name=clean(station.getName());
                            if(name.isEmpty()&&station.isFrequencySet())name=station.getFrequency();
                        }
                    }catch(Exception|LinkageError error){report("station",error);}
                    target.station(name,podcast);
                }
            };
        }
    }

    /**
     * Playback on the phone. The factory has no way to remove such a listener, so this one is registered once, at the first use,
     * and only remembers the latest values while the page is closed. The factory calls it on its own thread.
     */
    private static final class Phone extends ASLSmartPhoneIntegrationNowPlayingInformationListenerAdapter implements ASLComponentAPICallback {
        private boolean requested;private ASLSmartPhoneIntegrationNowPlayingInformationControlsUpdaterAdapter controls;
        private Track track=Track.NONE;private String cover="";private int play=UNKNOWN;private long elapsed=-1,total=-1;private boolean supported;
        private Listener target;

        synchronized boolean open(Listener listener) {
            target=listener;
            if(!requested) {
                ASLComponentRegistry registry=service(ASLComponentRegistry.class);
                if(registry==null)return false;
                requested=true;registry.requestAPI(ASLSmartphoneIntegrationAPI.class,this);
            }
            send();return true;
        }
        synchronized void close(){target=null;}
        /** The factory sends a press and a release for one tap. */
        void skip(boolean forward) {
            ASLSmartPhoneIntegrationNowPlayingInformationControlsUpdaterAdapter keys=controls();
            if(forward){keys.next();keys.next_released();}else{keys.prev();keys.prev_released();}
        }
        void toggle(){controls().playPause();}
        private synchronized ASLSmartPhoneIntegrationNowPlayingInformationControlsUpdaterAdapter controls() {
            if(controls==null)throw new IllegalStateException("phone keys are not connected");
            return controls;
        }
        /** The lock is not held while the page is told, because the page asks for this object under its own lock. */
        private void send() {
            Listener listener;PhoneState state;
            synchronized(this){listener=target;state=new PhoneState(track.empty()?track:track.with(cover),play,elapsed,total,supported,controls!=null);}
            if(listener!=null)listener.phone(state);
        }
        @Override public void registered(Class type,Object api) {
            try {
                ASLSmartphoneIntegrationAPI phone=(ASLSmartphoneIntegrationAPI)api;
                ASLSmartPhoneIntegrationNowPlayingInformationControlsUpdaterAdapter keys=phone.getNowPlayingInformationControlsAdapter();
                synchronized(this){controls=keys;}
                phone.registerNowPlayingProvider(this);send();
            }catch(Exception|LinkageError error){report("phone",error);}
        }
        // Both times are milliseconds: the factory's instrument cluster adapter converts them from that unit.
        @Override public void getTimePosition(long millis){synchronized(this){elapsed=millis;}send();}
        @Override public void getPlayingState(int state){synchronized(this){play=phonePlay(state);}send();}
        @Override public void isPlayPauseSupported(boolean value){synchronized(this){supported=value;}send();}
        @Override public void isTrackDataAvailable(boolean available){if(available)return;synchronized(this){track=Track.NONE;cover="";total=-1;}send();}
        @Override public void getCoverArt(org.dsi.ifc.global.ResourceLocator picture){getCoverArt(picture,true);}
        @Override public void getCoverArt(org.dsi.ifc.global.ResourceLocator picture,boolean valid) {
            String next=valid&&picture!=null&&picture.getUrl()!=null?picture.getUrl():"";
            synchronized(this){cover=next;}send();
        }
        @Override public void getGenericTrackData(ASLSmartPhoneIntegrationTrackData data) {
            Track next=Track.NONE;long duration=-1;
            try{if(data!=null){next=new Track(data.getTitle(),data.getArtist(),data.getAlbum());duration=data.getDuration();}}
            catch(Exception|LinkageError error){report("phone track",error);}
            synchronized(this){track=next;total=duration;}
            send();
        }
    }
    /** The factory tile shows stopped as paused and seeking as playing. */
    static int phonePlay(int state) {
        switch(state) {
            case ASLSmartPhoneIntegrationNowPlayingInformationConstants.PLAYBACKSTATE_STOPPED:
            case ASLSmartPhoneIntegrationNowPlayingInformationConstants.PLAYBACKSTATE_PAUSED:return PAUSED;
            case ASLSmartPhoneIntegrationNowPlayingInformationConstants.PLAYBACKSTATE_PLAYING:
            case ASLSmartPhoneIntegrationNowPlayingInformationConstants.PLAYBACKSTATE_SEEKFORWARD:
            case ASLSmartPhoneIntegrationNowPlayingInformationConstants.PLAYBACKSTATE_SEEKBACKWARD:return PLAYING;
            default:return UNKNOWN;
        }
    }
    private static <T> T service(Class<T> type) {
        ServiceReference reference=ServiceManager.bundleContext.getServiceReference(type.getName());
        return reference==null?null:type.cast(ServiceManager.bundleContext.getService(reference));
    }

    private static final Logic logic=new Logic(new FactoryCar(),()->System.nanoTime()/1000000);
    private MusicControl(){}
    /** Only the kind of error: its message could contain a title. */
    private static void report(String what,Throwable error){System.err.println("[MUSIC] "+what+" failed: "+error.getClass().getName());}
    /** Call on every tick on the HMI thread: true while the page is shown. Repeated calls are free. */
    static void want(boolean visible){logic.want(visible);}
    static State snapshot(){return logic.snapshot();}
    static void tapSkip(boolean forward){logic.tapSkip(forward);}
    static void tapPlay(){logic.tapPlay();}
}
