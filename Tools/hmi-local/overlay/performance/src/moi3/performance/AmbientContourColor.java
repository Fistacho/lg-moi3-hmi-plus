package moi3.performance;

import com.lge.mib3oi.dsi.base.ServiceManager;
import de.vw.mib.asl.car.persistence.Car;
import de.vw.mib.asl.car.persistence.CarPersistenceServiceImpl;
import de.vw.mib.asl.clientapi.ASLClientAPI;
import de.vw.mib.asl.clientapi.ASLClientAPIRegistry;
import de.vw.mib.asl.clientapi.car.ambiencelight.CarAmbienceLightAPI;
import de.vw.mib.asl.clientapi.car.ambiencelight.CarAmbienceLightAPI.Enumerations.AmbienceLightModes;
import de.vw.mib.asl.clientapi.car.ambiencelight.CarAmbienceLightAPI.Enumerations.IlluminationProfileNumber;
import de.vw.mib.asl.clientapi.car.ambiencelight.FunctionState;
import de.vw.mib.asl.framework.api.dsiproxy.DSIProxy;
import de.vw.mib.asl.framework.api.dsiproxy.DSIProxyFactory;
import de.vw.mib.asl.framework.api.dsiproxy.DSIServiceStateListener;
import de.vw.mib.asl.internal.car.light.transformer.IntLightRGBColorTransformer;
import de.vw.mib.configuration.SkinInformationService;
import org.dsi.ifc.carlight.DSICarLight;
import org.dsi.ifc.carlight.DSICarLightListener;
import org.dsi.ifc.carlight.IntLightRGBValues;
import org.osgi.framework.BundleContext;
import org.osgi.framework.ServiceReference;

import java.util.concurrent.TimeUnit;

/** Observes the contour RGB reported by the lighting ECU while the Ambient pointer is selected. */
final class AmbientContourColor implements DSICarLightListener, DSIServiceStateListener {
    private static final int ATTRIBUTE = DSICarLight.ATTR_INTLIGHTCONTOURLIGHTCOLOR;
    private static AmbientContourColor binding;
    private static long retryAt = Long.MIN_VALUE;
    private static boolean receivedLiveColor;
    private static boolean receivedInteriorColor;

    private final DSIProxy proxy;
    private final DSICarLight service;
    private volatile boolean active = true;
    private volatile int rgb = -1;

    AmbientContourColor(DSIProxy proxy, DSICarLight service) {
        this.proxy = proxy;
        this.service = service;
    }

    static int read(){
        if(binding!=null&&!binding.active){
            binding.close();
            binding=null;
        }
        long now=System.nanoTime();
        if(binding==null&&now>=retryAt){
            retryAt=now+TimeUnit.SECONDS.toNanos(5);
            try{
                DSIProxy proxy=DSIProxyFactory.getDSIProxyAPI().getDSIProxy();
                DSICarLight service=(DSICarLight)proxy.getService(null,DSICarLight.class);
                if(service!=null){
                    binding=new AmbientContourColor(proxy,service);
                    binding.open();
                }
            }catch(RuntimeException|LinkageError unavailable){
                if(binding!=null){binding.close();binding=null;}
            }
        }
        int live=binding==null||!binding.active?-1:binding.rgb;
        if(live>=0)receivedLiveColor=true;
        return readFactoryColor(live);
    }

    static void stop(){
        if(binding!=null){binding.close();binding=null;}
        receivedLiveColor=false;
        receivedInteriorColor=false;
        retryAt=Long.MIN_VALUE;
    }

    void open(){
        proxy.addServiceStateListener(DSICarLight.class,0,this);
        proxy.addResponseListener(null,DSICarLightListener.class,this);
        service.setNotification(ATTRIBUTE,this);
    }

    @Override public void updateIntLightContourLightColor(IntLightRGBValues value,int validity){
        if(active&&validity==ATTRVALIDFLAG_VALID&&value!=null){
            rgb=IntLightRGBColorTransformer.transform(value);
        }
    }

    @Override public void registered(String serviceName,int instance){}

    @Override public void unregistered(String serviceName,int instance){
        if(instance==0&&DSICarLight.class.getName().equals(serviceName))active=false;
    }

    void close(){
        active=false;
        try{service.clearNotification(ATTRIBUTE,this);}catch(RuntimeException|LinkageError unavailable){}
        try{proxy.removeResponseListener(null,DSICarLightListener.class,this);}catch(RuntimeException|LinkageError unavailable){}
        try{proxy.removeServiceStateListener(DSICarLight.class,0,this);}catch(RuntimeException|LinkageError unavailable){}
    }

    private static int readFactoryColor(int live){
        int fallback=receivedInteriorColor?-1:live;
        BundleContext context=ServiceManager.bundleContext;
        if(context==null)return fallback;
        try{
            ServiceReference ref=context.getServiceReference(ASLClientAPIRegistry.class.getName());
            if(ref==null)return fallback;
            ASLClientAPIRegistry registry=(ASLClientAPIRegistry)context.getService(ref);
            if(registry==null)return fallback;
            try{
                CarAmbienceLightAPI api=registry.getAPI(CarAmbienceLightAPI.class,ASLClientAPIRegistry.DEFAULT_INSTANCE);
                if(api==null||api.getAPIState()!=ASLClientAPI.API_STATE_CONNECTED)return fallback;
                CarAmbienceLightAPI.Attributes attributes=api.attributes();
                if(usesFactoryInteriorColor(attributes)){
                    // The factory can update the interior LED color through RSI or general vehicle
                    // states without publishing a fresh individual contour color.
                    SkinInformationService skin=de.vw.mib.widgets.internal.ServiceManager.skinInformationService;
                    if(skin!=null){
                        int interior=skin.getAmbientInteriorColor();
                        // The skin's display tint can be disabled independently of the interior LEDs.
                        if(interior<=0xffffff&&(interior>0||interior==0&&skin.isAmbientColorEnabled())){
                            receivedInteriorColor=true;
                            return interior;
                        }
                    }
                    if(receivedInteriorColor)return -1;
                }else{
                    receivedInteriorColor=false;
                }
                if(!receivedLiveColor&&attributes.isRGBColorListContourIndexValid())return storedContour(attributes);
                return live;
            }finally{
                context.ungetService(ref);
            }
        }catch(RuntimeException unavailable){
            return fallback;
        }
    }

    private static boolean usesFactoryInteriorColor(CarAmbienceLightAPI.Attributes attributes){
        // The factory groups drive-profile lighting and named themes in profiles 2–7.
        // For a named theme it can leave the last mode flag from a previous selection.
        if(attributes.isActiveIlluminationProfileValid()){
            int profile=attributes.getActiveIlluminationProfile();
            if(profile!=IlluminationProfileNumber.ILLUMINATIONPROFILE_NOT_EXISTING){
                return profile>=IlluminationProfileNumber.ILLUMINATIONPROFILE2&&
                    profile<=IlluminationProfileNumber.ILLUMINATIONPROFILE7;
            }
        }
        return attributes.isAmbienceLightModeValid()&&attributes.getAmbienceLightMode()==AmbienceLightModes.AUTO;
    }

    private static int storedContour(CarAmbienceLightAPI.Attributes attributes){
        if(attributes.isContourColorFunctionStateValid()){
            FunctionState state=attributes.getContourColorFunctionState();
            if(state==null||!state.getExist())return -1;
        }
        Car car=CarPersistenceServiceImpl.getInstance().loadCar();
        int rgb=car==null?-1:car.getContourColor();
        return rgb>=0&&rgb<=0xffffff?rgb:-1;
    }
}
