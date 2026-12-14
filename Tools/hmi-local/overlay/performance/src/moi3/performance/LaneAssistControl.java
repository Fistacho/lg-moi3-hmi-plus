package moi3.performance;

import de.vw.mib.asl.clientapi.ASLClientAPI;
import de.vw.mib.asl.clientapi.carfas.laneassist.CarFASLaneAssistAPI;
import de.vw.mib.asl.clientapi.car.viewoptions.FunctionState;
import de.vw.mib.asl.clientapi.car.viewoptions.driverassistance.CarDriverAssistanceViewOptionsAPI;
import de.vw.mib.asl.clientapi.car.viewoptions.driverassistance.FunctionStateLDWHCA;

/** Native lane assist requests, guarded by original availability and restrictions. */
final class LaneAssistControl implements LaneAssistMemory.Vehicle {
    private final CarFASLaneAssistAPI lane;
    private final CarDriverAssistanceViewOptionsAPI options;
    private volatile long failures;
    private boolean available;
    private int generation;

    LaneAssistControl(CarFASLaneAssistAPI lane,CarDriverAssistanceViewOptionsAPI options){
        this.lane=lane;this.options=options;
    }
    public int read(){
        available=false;
        if(lane==null||options==null||lane.getAPIState()!=ASLClientAPI.API_STATE_CONNECTED||
                options.getAPIState()!=ASLClientAPI.API_STATE_CONNECTED)return -1;
        if(!lane.attributes().isIsSystemOnValid()||!options.attributes().isLDWHCAValid())return -1;
        FunctionStateLDWHCA states=options.attributes().getLDWHCA();
        FunctionState function=states!=null&&states.isLdwhcaSystemOnOffSet()?states.getLdwhcaSystemOnOff():null;
        available=function!=null&&function.isIsExistentSet()&&function.getIsExistent()&&
                function.isIsAvailableSet()&&function.getIsAvailable()&&function.isRestrictionSet()&&function.getRestriction()==0;
        return lane.attributes().getIsSystemOn()?1:0;
    }
    public boolean available(){return available;}
    public long failures(){return failures;}
    public void request(boolean active){
        if(read()<0||!available)throw new IllegalStateException("Lane assist unavailable");
        final int request=++generation;
        lane.requests().setSystem(new CarFASLaneAssistAPI.Response.Adapter(){
            @Override public void request_finished(int code){if(code!=0&&request==generation)failures++;}
        },active);
    }
}
