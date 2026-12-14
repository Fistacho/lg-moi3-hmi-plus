package moi3.performance;

import de.vw.mib.animation.easing.EasingParams;
import de.vw.mib.widgets.Instruments;
import de.vw.mib.widgets.params.InstrumentsParams;
import java.util.HashMap;

/** Factory needle/G-meter entrance animation, requested the first time a dial becomes visible. */
final class EntranceInstruments {
    private static final int POINTER_PHASE_MS=600;
    private long started=-1;
    private int originalPointer;
    static void configure(InstrumentsParams params){
        params.performEnterAnimation=false; // Hidden masters and cached view activation must not consume it.
        params.easings=new HashMap<String,EasingParams>();
        for(String key:new String[]{"POINTER_ENTER_PHASE_1","POINTER_ENTER_PHASE_2"})
            params.easings.put(key,new EasingParams(EasingParams.EASING_KIND_INOUT,EasingParams.EASING_CLASS_SINE,POINTER_PHASE_MS));
        for(String key:new String[]{"G_METER_ENTER_PHASE_1","G_METER_ENTER_PHASE_2","G_METER_ENTER_PHASE_3"})
            params.easings.put(key,new EasingParams(EasingParams.EASING_KIND_INOUT,EasingParams.EASING_CLASS_SINE,300));
    }
    static double sweep(long elapsedNanos){
        double phase=elapsedNanos/(POINTER_PHASE_MS*1_000_000.0);
        return phase<0||phase>=2?0:(1-Math.cos(Math.PI*phase))/2;
    }
    static boolean sweeping(long elapsedNanos){
        return elapsedNanos>=0&&elapsedNanos<2L*POINTER_PHASE_MS*1_000_000;
    }
    void firstShown(Instruments dial){
        started=System.nanoTime();originalPointer=dial.get_pointerIdx();dial.set_performEnterAnimation(true);dial.set_pointerIdx(0);dial.startEnterAnimation();
    }
    boolean settleEntrance(Instruments dial){
        if(!dial.is_performEnterAnimation())return false;
        // Disabled animations and interrupted entrances must never prevent real values from resuming.
        if(!dial.isEnterAnimationFinished()&&System.nanoTime()-started<4000000000L)return false;
        cancel(dial);return true;
    }
    void cancel(Instruments dial){
        if(dial.is_performEnterAnimation()){dial.set_performEnterAnimation(false);dial.set_pointerIdx(originalPointer);}
    }
}
