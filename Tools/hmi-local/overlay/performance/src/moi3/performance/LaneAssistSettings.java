package moi3.performance;

import com.lge.mib3oi.dsi.base.ServiceManager;
import de.vw.mib.asl.clientapi.ASLClientAPIRegistry;
import de.vw.mib.asl.clientapi.carfas.laneassist.CarFASLaneAssistAPI;
import de.vw.mib.asl.clientapi.car.viewoptions.driverassistance.CarDriverAssistanceViewOptionsAPI;
import org.osgi.framework.ServiceReference;

/** Process lifecycle independent of settings page visibility. */
final class LaneAssistSettings {
    private static LaneAssistMemory memory;
    private static long lastConnect;
    static LaneAssistMemory state(){return memory;}
    static void tick(long now,DrivingProfileMemory.State state,boolean protectedWindow,boolean profileBusy){
        if(memory==null)memory=new LaneAssistMemory(new LaneAssistPreference(LaneAssistPreference.file()));
        if(memory.vehicle==null&&(lastConnect==0||now-lastConnect>=1000000000L)){
            lastConnect=now;
            try{memory.vehicle=connect();}catch(RuntimeException unavailable){}
        }
        memory.tick(now,state!=null&&state.ignitionValid,state!=null&&state.ignition,protectedWindow,profileBusy);
    }
    private static LaneAssistControl connect(){
        if(ServiceManager.bundleContext==null)return null;
        ServiceReference ref=ServiceManager.bundleContext.getServiceReference(ASLClientAPIRegistry.class.getName());
        if(ref==null)return null;
        try{
            ASLClientAPIRegistry registry=(ASLClientAPIRegistry)ServiceManager.bundleContext.getService(ref);
            return registry==null?null:new LaneAssistControl(registry.getAPI(CarFASLaneAssistAPI.class,0),registry.getAPI(CarDriverAssistanceViewOptionsAPI.class,0));
        }finally{ServiceManager.bundleContext.ungetService(ref);}
    }
}
