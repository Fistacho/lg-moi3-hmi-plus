package moi3.performance;

/** Resolves the measured RPM with immediate rising transitions and a stable falling margin. */
final class ShiftCue {
    enum Stage { NORMAL, YELLOW, RED }

    private static final long RED_PHASE_NANOS=400_000_000L;
    private ShiftRpmSettings.Calibration calibration;
    private Stage stage=Stage.NORMAL;
    private long redStartedAt;

    Stage update(double rpm,long now){
        return update(rpm,now,ShiftRpmSettings.calibration());
    }

    Stage update(double rpm,long now,ShiftRpmSettings.Calibration current){
        if(current!=calibration){
            calibration=current;
            stage=Stage.NORMAL;
        }
        Stage next=Stage.NORMAL;
        if(Double.isFinite(rpm)&&rpm>=0){
            int margin=current.downwardHysteresisRpm;
            if(reached(rpm,current.redRpm,stage==Stage.RED?margin:0))next=Stage.RED;
            else if(reached(rpm,current.yellowRpm,stage!=Stage.NORMAL?margin:0))next=Stage.YELLOW;
        }
        if(next==Stage.RED&&stage!=Stage.RED)redStartedAt=now;
        stage=next;
        return stage;
    }

    private static boolean reached(double rpm,int threshold,int margin){
        return threshold>=0&&rpm>=Math.max(0,threshold-margin);
    }

    boolean redBright(long now){
        return stage==Stage.RED&&((now-redStartedAt)/RED_PHASE_NANOS)%2==0;
    }
}
