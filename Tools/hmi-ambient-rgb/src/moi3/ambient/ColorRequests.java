package moi3.ambient;

import com.lge.mib3oi.dsi.base.ServiceManager;
import de.vw.mib.asl.clientapi.ASLClientAPI;
import de.vw.mib.asl.clientapi.ASLClientAPIRegistry;
import de.vw.mib.asl.clientapi.car.ambiencelight.*;
import org.osgi.framework.ServiceReference;

/** Production RGB requests. Never changes brightness, mode, or skin state. */
final class ColorRequests {
    static CarAmbienceLightAPI api(){
        ServiceReference ref=ServiceManager.bundleContext.getServiceReference(ASLClientAPIRegistry.class.getName());
        if(ref==null)return null;
        try{ASLClientAPIRegistry registry=(ASLClientAPIRegistry)ServiceManager.bundleContext.getService(ref);return registry==null?null:registry.getAPI(CarAmbienceLightAPI.class,0);}
        finally{ServiceManager.bundleContext.ungetService(ref);}
    }
    static boolean available(CarAmbienceLightAPI api,boolean contour){
        if(api==null||api.getAPIState()!=1)return false;
        CarAmbienceLightAPI.Attributes a=api.attributes();
        if(!(contour?a.isContourColorFunctionStateValid():a.isAmbienceColorFunctionStateValid()))return false;
        FunctionState state=contour?a.getContourColorFunctionState():a.getAmbienceColorFunctionState();
        return state!=null&&state.getExist()&&state.getAvailable();
    }
    static int read(CarAmbienceLightAPI api,boolean contour){
        if(api==null||api.getAPIState()!=1)return -1;
        CarAmbienceLightAPI.Attributes a=api.attributes();
        if(!(contour?a.isRGBColorListContourValid()&&a.isRGBColorListContourIndexValid():a.isRGBColorListValid()&&a.isRGBColorListIndexValid()))return -1;
        ASLClientAPI.IntList list=contour?a.getRGBColorListContour():a.getRGBColorList();
        int at=contour?a.getRGBColorListContourIndex():a.getRGBColorListIndex();
        return list!=null&&at>=0&&at<list.size()?list.get(at)&0xffffff:-1;
    }
    static void send(CarAmbienceLightAPI api,boolean contour,int rgb){
        if(rgb<0||rgb>0xffffff)throw new IllegalArgumentException("Invalid RGB");
        if(!available(api,contour))throw new IllegalStateException("Color unavailable");
        CarAmbienceLightAPI.Response response=new CarAmbienceLightAPI.Response.Adapter(){public void request_finished(int result){System.out.println("[ambient-custom] API result="+result);}};
        if(contour)api.requests().setIntLightContourColor(response,rgb);else api.requests().setAmbienceLightColor(response,rgb);
    }
    static int channel(int rgb,int channel,int value){
        if(channel<0||channel>2||value<0||value>255)throw new IllegalArgumentException("Invalid channel");
        int shift=16-channel*8;return (rgb&~(255<<shift))|(value<<shift);
    }
}
