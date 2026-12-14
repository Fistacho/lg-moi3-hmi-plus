package moi3.performance;

import de.vw.mib.asl.clientapi.ASLClientAPI;
import de.vw.mib.asl.clientapi.car.devicecoding.eco.CarEcoDeviceCodingAPI;
import de.vw.mib.asl.clientapi.car.shortcutmenu.CarShortcutMenuAPI;
import de.vw.mib.asl.clientapi.car.viewoptions.FunctionState;
import de.vw.mib.asl.clientapi.car.viewoptions.eco.CarEcoViewOptionsAPI;
import de.vw.mib.asl.clientapi.car.viewoptions.eco.FunctionStateEA;

/** Activation requests are confirmed only by valid backend readback. */
final class StartStopControl {
    static final long TIMEOUT_NANOS=5000000000L;
    final CarShortcutMenuAPI shortcut;
    final CarEcoViewOptionsAPI options;
    final CarEcoDeviceCodingAPI coding;
    private boolean valid,enabled,available,pending,desired;
    private long sentAt;
    private int generation;
    private String result;
    private String status="Vehicle data unavailable";

    StartStopControl(CarShortcutMenuAPI shortcut,CarEcoViewOptionsAPI options,CarEcoDeviceCodingAPI coding){
        this.shortcut=shortcut;this.options=options;this.coding=coding;
    }

    boolean valid(){return valid;}
    boolean enabled(){return valid&&enabled;}
    boolean available(){return available&&!pending;}
    boolean pending(){return pending;}
    String status(){return status;}

    void refresh(long now){
        valid=false;available=false;
        try{
            if(!connected(coding)){
                unavailable("Vehicle data unavailable");return;
            }
            CarEcoDeviceCodingAPI.Attributes codes=coding.attributes();
            if(!codes.isIsEACodedValid()){
                unavailable("Vehicle data unavailable");return;
            }
            if(!codes.getIsEACoded()){
                unavailable("Not supported by this vehicle");return;
            }
            if(!connected(options)){
                unavailable("Vehicle data unavailable");return;
            }
            CarEcoViewOptionsAPI.Attributes view=options.attributes();
            if(!view.isEAValid()){
                unavailable("Vehicle data unavailable");return;
            }
            FunctionStateEA ea=view.getEA();
            FunctionState function=ea!=null&&ea.isStartStopSet()?ea.getStartStop():null;
            if(function==null||!function.isIsExistentSet()||!function.getIsExistent()){
                unavailable("Not supported by this vehicle");return;
            }
            if(!connected(shortcut)){
                unavailable("Vehicle data unavailable");return;
            }
            CarShortcutMenuAPI.Attributes activation=shortcut.attributes();
            if(!activation.isStartStopActivationValid()){
                unavailable("Vehicle data unavailable");return;
            }
            enabled=activation.getStartStopActivation();
            valid=true;
            if(!function.isIsAvailableSet()||!function.getIsAvailable()||!function.isRestrictionSet()||function.getRestriction()!=0){
                unavailable("Temporarily unavailable");return;
            }
            available=true;
            if(pending){
                if(enabled==desired){pending=false;result=null;}
                else if(now-sentAt>=TIMEOUT_NANOS){pending=false;result="Change not confirmed";}
            }
            status=pending?"Changing…":result!=null?result:enabled?"On":"Off";
        }catch(RuntimeException failure){unavailable("Vehicle data unavailable");}
    }

    private static boolean connected(ASLClientAPI api){return api!=null&&api.getAPIState()==ASLClientAPI.API_STATE_CONNECTED;}
    private void unavailable(String reason){
        if(pending){pending=false;generation++;result="Change not confirmed";}
        status=reason;
    }

    void toggle(long now){
        refresh(now);
        if(!available())return;
        request(!enabled,now);
    }

    boolean request(boolean activation,long now){
        refresh(now);
        if(!available()||activation==enabled)return false;
        desired=activation;pending=true;sentAt=now;result=null;status="Changing…";
        final int request=++generation;
        try{
            shortcut.requests().requestStartStopActivation(new CarShortcutMenuAPI.Response.Adapter(){
                @Override public void request_finished(int code){
                    if(request!=generation||!pending||code==0)return;
                    pending=false;result="Change rejected";status=result;
                }
            },desired);
        }catch(RuntimeException failure){pending=false;result="Change not confirmed";status=result;}
        return true;
    }

    void close(){generation++;pending=false;available=false;valid=false;result=null;status="Vehicle data unavailable";}
}
