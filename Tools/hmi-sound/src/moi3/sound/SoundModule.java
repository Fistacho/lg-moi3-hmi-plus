package moi3.sound;

import moi3.i18n.HmiLanguage;

import de.vw.mib.asl.baseservice.corepower.PowerBaseAPI;
import de.vw.mib.asl.internal.sound.component.SoundComponent;
import de.vw.mib.asl.internal.sound.utils.ServiceHelper;
import de.vw.mib.asl.internal.sound.rsi.WaveplayerRsi;
import de.vw.mib.asl.internal.sound.rsi.resource.*;
import de.vw.mib.rsi.*;
import de.vw.mib.rsi.access.*;

/** OEM preferences and clamp-15 lifecycle playback. No diagnostic coding writes. */
public final class SoundModule {
    private static final Audio audio=new Audio();
    private static final Preferences preferences=new Preferences(new OemPreferences());
    static final Lifecycle lifecycle=new Lifecycle(new Lifecycle.Backend(){
        public boolean enabled(boolean welcome){return SoundModule.enabled(welcome);}
        public void play(boolean welcome,long token){audio.play(welcome,token);}
    });
    private static PowerBaseAPI power;
    private static long retry;
    static volatile boolean recording;
    static volatile int welcomeRequests,goodbyeRequests;
    static volatile String last="Waiting for sound persistence";
    private static final PowerBaseAPI.Listener listener=new PowerBaseAPI.Listener.Adapter(){
        public void updateVehicleStateIgnition(final boolean valid,final int value){
            lifecycle.ignition(valid&&(value==0||value==1),value==0);
        }
    };
    public static void tick(){
        HmiLanguage.tick();
        try{
            if(power==null&&System.currentTimeMillis()>=retry){
                retry=System.currentTimeMillis()+5000;
                PowerBaseAPI candidate=ServiceHelper.getASLClientAPIRegistry().getAPI(PowerBaseAPI.class,0);
                candidate.attributes().subscribe(listener,PowerBaseAPI.Attributes.VehicleStateIgnition);power=candidate;last="Clamp 15 listener ready";
            }
            SoundSettings.tick();
        }catch(Exception failure){last="Sound unavailable: "+failure.getClass().getSimpleName();}
    }
    public static boolean enabled(boolean welcome){
        return preferences.enabled(welcome);
    }
    public static boolean available(){return preferences.available();}
    public static void setEnabled(boolean welcome,boolean value){
        lifecycle.cancel();preferences.set(welcome,value);
        if(!welcome&&SoundComponent.getSoundController()!=null&&SoundComponent.getSoundController().getSoundClientApi()!=null){
            SoundComponent.getSoundController().getSoundClientApi().getUpdater().updateGoodbyeSoundActivityState(value);
        }
        log((welcome?"Welcome":"Goodbye")+" preference readback confirmed: "+value+"; OEM persistence write scheduled");
    }
    static void log(String text){last=text;System.err.println("[lifecycle-sound] "+text);}

    @RsiAccessor
    public interface Connections {
        @SearchForElement(service="audiomanagement",resource="connections",propertySearch={"name=ANN_AMP_TONE_WELCOME"})
        RsiPromise<Connection> welcome();
        @SearchForElement(service="audiomanagement",resource="connections",propertySearch={"name=ANN_AMP_TONE_GOODBYE"})
        RsiPromise<Connection> goodbye();
    }
    private static final class Audio {
        WaveplayerRsi wave;Connections connections;
        volatile boolean busy;
        volatile long busyAt;
        synchronized void play(final boolean welcome,final long token){
            if(recording){if(welcome)welcomeRequests++;else goodbyeRequests++;log("Recorded "+(welcome?"welcome":"goodbye")+" request");return;}
            long now=System.nanoTime();
            if(busy&&now-busyAt<2000000000L){log("Audio request already pending; skipped");return;}
            busy=true;busyAt=now;final long started=now;
            try{
                if(wave==null){RsiProxyFactory factory=ServiceHelper.getServices().getRsiProxyFactory();wave=factory.createRsiAccessProxy(WaveplayerRsi.class);connections=factory.createRsiAccessProxy(Connections.class);}
                wave.getWaveplayerHmi().thenAccept(player->{
                    if(!allowed(token,started,welcome)){finish(started,"Expired sound request");return;}
                    if(player==null||(player.hasFile()&&player.getFile()!=null)){finish(started,"HMI waveplayer busy or missing; skipped");return;}
                    wave.getWavefilesByProperties(new String[]{"type="+(welcome?"welcome":"goodbye")}).thenAccept(files->{
                        if(!allowed(token,started,welcome)){finish(started,"Expired sound request");return;}
                        Wavefile tone=files.stream().filter(f->f.getIsDefault()).findFirst().orElse(null);
                        if(tone==null){finish(started,"Default sound file unavailable");return;}
                        (welcome?connections.welcome():connections.goodbye()).thenAccept(connection->{
                            if(!allowed(token,started,welcome)||connection==null){finish(started,"Sound connection unavailable or request expired");return;}
                            wave.playToneSingle(player.getId(),tone,connection).thenAccept(v->finish(started,"Played "+(welcome?"welcome":"goodbye"))).onError(e->finish(started,"Playback failed: "+e));
                        }).onError(e->finish(started,"Sound connection unavailable: "+e));
                    }).onError(e->finish(started,"Sound file unavailable: "+e));
                }).onError(e->finish(started,"HMI waveplayer unavailable: "+e));
            }catch(Exception failure){finish(started,"Audio backend unavailable: "+failure.getClass().getSimpleName());}
        }
        boolean allowed(long token,long started,boolean welcome){return lifecycle.current(token)&&System.nanoTime()-started<1500000000L&&enabled(welcome);}
        void finish(long started,String message){if(busyAt==started)busy=false;log(message);}
    }
}
