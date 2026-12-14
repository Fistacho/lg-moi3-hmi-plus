package moi3.datamonitor;
import com.lge.mib3oi.dsi.base.ServiceManager;
import de.vw.mib.asl.clientapi.ASLClientAPIRegistry;
import de.vw.mib.asl.clientapi.car.viewoptions.FunctionState;
import de.vw.mib.asl.clientapi.car.viewoptions.comfort.CarComfortViewOptionsAPI;
import de.vw.mib.asl.clientapi.car.viewoptions.comfort.FunctionStateRDK;
import java.util.*;
import org.dsi.ifc.base.DSIListener;
import org.dsi.ifc.carcomfort.*;
import org.dsi.ifc.global.CarConstants;
import org.osgi.framework.ServiceReference;
import de.vw.mib.asl.framework.api.dsiproxy.*;

/** Observe the factory RDK display callback while wheel temperatures are requested. */
final class TyreTemperatures {
    private static final int UNKNOWN=-1;
    private volatile long epoch;
    private volatile int temperatureState=UNKNOWN;
    private final SignalBook book;private DSIProxy proxy;private DSIProxyInterceptor listener;private volatile Set<String> wanted=Collections.emptySet();private long retry;
    TyreTemperatures(SignalBook book){this.book=book;}
    void reconcile(Set<String> demand){
        Set<String> next=new HashSet<String>(demand);next.retainAll(Arrays.asList("tfl","tfr","trl","trr"));
        for(String id:wanted)if(!next.contains(id))book.pause(id);if(next.isEmpty()&&!wanted.isEmpty())epoch++;wanted=next;
        if(next.isEmpty()){temperatureState=UNKNOWN;if(listener!=null)try{proxy.removeListenerInterceptor(DSICarComfortListener.class,listener);listener=null;}catch(Exception ignored){}return;}
        if(listener!=null&&temperatureState!=UNKNOWN)return;
        long now=VehicleSources.now();if(now<retry)return;retry=now+5000;
        if(temperatureState==UNKNOWN) {
            int cached=cachedTemperatureState();
            if(temperatureState==UNKNOWN&&cached!=UNKNOWN)updateTemperatureState(cached);
        }
        if(listener!=null)return;
        final long generation=epoch;
        try{proxy=DSIProxyFactory.getDSIProxyAPI().getDSIProxy();listener=new DSIProxyInterceptor(){
            public boolean before(String name,int instance,int method,Object[] args){return true;}
            public void after(String name,int instance,int method,Object[] args){
                if(generation!=epoch||instance!=0||args==null||args.length==0||wanted.isEmpty())return;
                boolean valid=Integer.valueOf(DSIListener.ATTRVALIDFLAG_VALID).equals(args[args.length-1]);
                for(Object arg:args) {
                    if(arg instanceof RDKViewOptions)acceptOptions((RDKViewOptions)arg,valid);
                    else if(arg instanceof RDKTireDisplayData)accept((RDKTireDisplayData)arg,valid);
                }
            }
        };proxy.addListenerInterceptor(DSICarComfortListener.class,listener);}catch(Exception|LinkageError unavailable){listener=null;}
    }

    private static int cachedTemperatureState() {
        try {
            ServiceReference ref=ServiceManager.bundleContext.getServiceReference(ASLClientAPIRegistry.class.getName());
            if(ref==null)return UNKNOWN;
            try {
                ASLClientAPIRegistry registry=(ASLClientAPIRegistry)ServiceManager.bundleContext.getService(ref);
                CarComfortViewOptionsAPI.Attributes attributes=registry.getAPI(CarComfortViewOptionsAPI.class,0).attributes();
                if(!attributes.isRDKValid())return UNKNOWN;
                FunctionStateRDK rdk=attributes.getRDK();
                FunctionState option=rdk==null?null:rdk.getActualTemperature();
                if(option==null)return UNKNOWN;
                if(option.isIsExistentSet()&&!option.getIsExistent())return CarConstants.VIEWOPTIONSTATE_NOT_EXISTING;
                if(!option.isIsAvailableSet())return UNKNOWN;
                return option.getIsAvailable()?CarConstants.VIEWOPTIONSTATE_NORMAL_OPERATION:CarConstants.VIEWOPTIONSTATE_NOT_ACCESSIBLE;
            } finally {
                ServiceManager.bundleContext.ungetService(ref);
            }
        } catch(Exception|LinkageError unavailable){return UNKNOWN;}
    }

    void acceptOptions(RDKViewOptions options,boolean valid) {
        updateTemperatureState(valid&&options.actualTemperature!=null?options.actualTemperature.state:UNKNOWN);
    }

    private void updateTemperatureState(int state) {
        if(state==temperatureState)return;
        temperatureState=state;
        if(state!=CarConstants.VIEWOPTIONSTATE_NORMAL_OPERATION)accept(null,false);
    }

    void accept(RDKTireDisplayData data,boolean valid){
        RDKWheelTemperatures t=data==null?null:data.wheelTemperatures;int[] values=t==null?new int[4]:new int[]{t.frontLeft,t.frontRight,t.rearLeft,t.rearRight};
        String unit=t==null?"?":"enum:"+t.temperatureUnit;String[] ids={"tfl","tfr","trl","trr"};
        RDKWheelStates states=data==null?null:data.wheelStates;int[] wheelStates=states==null?new int[]{1,1,1,1}:new int[]{states.frontLeft,states.frontRight,states.rearLeft,states.rearRight};
        int state=temperatureState;
        // The pressure payload can be valid while the temperature container still has its defaults.
        boolean defaultBlock=t!=null&&t.temperatureUnit==0&&t.frontLeft==0&&t.frontRight==0&&t.rearLeft==0&&t.rearRight==0&&t.spareWheel==0;
        boolean ready=valid&&t!=null&&(t.temperatureUnit==0||t.temperatureUnit==1)&&
            (state==CarConstants.VIEWOPTIONSTATE_NORMAL_OPERATION||state==UNKNOWN&&!defaultBlock);
        boolean supported=state!=CarConstants.VIEWOPTIONSTATE_NOT_EXISTING;
        for(int i=0;i<4;i++)if(wanted.contains(ids[i])) {
            boolean wheelValid=wheelStates[i]!=DSICarComfort.RDKWHEELSTATE_NOT_DISPLAYED&&wheelStates[i]!=DSICarComfort.RDKWHEELSTATE_UNKNOWN;
            String flags="RDKTireDisplay temperature view option="+state+"; wheel state="+wheelStates[i];
            long now=VehicleSources.now();
            if(ready&&wheelValid&&values[i]!=0x8000)
                book.observeSubscription(ids[i],values[i],unit,true,flags,now);
            else
                book.observe(ids[i],t==null?null:values[i],unit,false,supported,flags,now);
        }
    }
}
