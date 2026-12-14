package moi3.expert.navigation;

import com.lge.mib3oi.dsi.base.ServiceManager;
import de.vw.mib.appadapter.nav2.lib.rsi.facade.rsiaccessors.maprenderer.RSIMapRendererLevel1;
import de.vw.mib.appadapter.nav2.lib.rsi.facade.rsiaccessors.maprenderer.RSIMapRendererRuntime;
import de.vw.mib.appadapter.nav2.lib.rsi.resource.maprenderer.Renderer;
import de.vw.mib.rsi.RsiPromise;
import de.vw.mib.rsi.RsiProxyFactory;
import moi3.expert.Control;
import org.osgi.framework.ServiceReference;
import java.util.*;

/** Nav2 renderer settings. Reads and writes the same RSI resource as the factory navigation app. */
public final class NavigationControls {
    private static final String[] FIELDS={"id","name","uri","fontSizes","routeColor","layers","cameraTransition","tiltMode","orientationMode"};
    private static final List<Control> CONTROLS;
    private static final Map<String,Setting> SETTINGS=new LinkedHashMap<String,Setting>();
    private static volatile Renderer renderer;
    private static volatile String connection="Navigation renderer has not been read";
    private static RSIMapRendererLevel1 reader;
    private static RSIMapRendererRuntime writer;
    private static volatile boolean active,inFlight;
    private static volatile int generation;
    private static volatile long lastPoll;

    static {
        List<Control> rows=new ArrayList<Control>();
        add(rows,"routeColor","Route colour",new String[]{"Default","Alternative 1","Alternative 2"},new String[]{"default","alternative1","alternative2"});
        add(rows,"fontSizes","Map text size",new String[]{"Smaller","Default","Larger"},new String[]{"smaller","default","larger"});
        add(rows,"traffic","Traffic presentation",new String[]{"Traffic layer off","Traffic layer on"},new String[]{"off","on"});
        add(rows,"cameraTransition","Map transitions",new String[]{"Animated","Direct"},new String[]{"animation","direct"});
        add(rows,"tiltMode","Map tilt",new String[]{"Top-down","Bird's-eye"},new String[]{"topview","birdview"});
        add(rows,"orientationMode","Map orientation",new String[]{"North up","Driving direction"},new String[]{"north","drive"});
        rows.add(new Unavailable("terrain","Terrain elevation","Native DTM themes exist; no Nav2 terrain toggle; map elevation data remains unverified"));
        rows.add(new Unavailable("weather","Weather visualization","Nav2 exposes no weather layer in this firmware; weather data/backend required"));
        rows.add(new Unavailable("cities","3D city models","Native city renderer/themes exist; check map data, tilt/zoom and flag 857 restrictions; no city selector"));
        CONTROLS=Collections.unmodifiableList(rows);
    }

    private NavigationControls(){}
    private static void add(List<Control> rows,String key,String label,String[] labels,String[] values){Setting setting=new Setting(key,label,labels,values);SETTINGS.put(key,setting);rows.add(setting);}

    /** Opening the screen starts bounded reads; no subscription survives leaving it. */
    public static List<Control> controls(){active=true;tick();return CONTROLS;}

    public static void tick(){
        if(!active)return;
        for(Setting setting:SETTINGS.values())setting.expire();
        if(inFlight)return;
        long now=System.currentTimeMillis();if(now-lastPoll<2000)return;lastPoll=now;
        final int token=generation;
        try {
            if(reader==null||writer==null){
                if(ServiceManager.bundleContext==null){connection="RSI service registry is not ready";return;}
                ServiceReference reference=ServiceManager.bundleContext.getServiceReference(RsiProxyFactory.class.getName());
                if(reference==null){connection="Navigation RSI proxy service is unavailable";return;}
                RsiProxyFactory factory=(RsiProxyFactory)ServiceManager.bundleContext.getService(reference);
                if(factory==null){connection="Navigation RSI proxy service is unavailable";return;}
                reader=factory.createRsiAccessProxy(RSIMapRendererLevel1.class);
                writer=factory.createRsiAccessProxy(RSIMapRendererRuntime.class);
            }
            inFlight=true;
            reader.rsiGetRenderer(new String[]{"name=mainunit"},FIELDS,0).thenAccept(value->{
                if(token!=generation||!active)return;
                renderer=value;connection=value==null?"Main-unit navigation renderer was not returned":"Renderer readback received";
                inFlight=false;
                for(Setting setting:SETTINGS.values())setting.readback();
            }).onError(error->{if(token==generation&&active){renderer=null;connection="Navigation renderer unavailable: "+message(error);inFlight=false;}});
        }catch(Throwable error){renderer=null;connection="Navigation RSI unavailable: "+message(error);inFlight=false;reader=null;writer=null;}
    }

    public static void close(){active=false;generation++;inFlight=false;renderer=null;reader=null;writer=null;lastPoll=0;connection="Open navigation controls to read the renderer";for(Setting setting:SETTINGS.values()){setting.pending=null;setting.result="";}}

    private static String message(Throwable failure){String text=failure.getMessage();return text==null?failure.getClass().getSimpleName():text;}
    private static String current(Renderer value,String key){
        if(value==null)return null;
        if(key.equals("routeColor"))return value.getRouteColorOpt().orElse(null);
        if(key.equals("fontSizes"))return value.getFontSizesOpt().orElse(null);
        if(key.equals("cameraTransition"))return value.getCameraTransitionOpt().orElse(null);
        if(key.equals("tiltMode"))return value.getTiltModeOpt().orElse(null);
        if(key.equals("orientationMode"))return value.getOrientationModeOpt().orElse(null);
        if(key.equals("traffic"))return value.getLayersOpt().map(layers->layers.contains("traffic")?"on":"off").orElse(null);
        return null;
    }

    private static final class Setting implements Control {
        final String key,label;final String[] labels,values;
        volatile String pending,result="";
        volatile long pendingAt;
        Setting(String key,String label,String[] labels,String[] values){this.key=key;this.label=label;this.labels=labels;this.values=values;}
        public String id(){return "navigation."+key;}
        public String label(){return label;}
        public String[] options(){return labels.clone();}
        public int selected(){String value=current(renderer,key);for(int i=0;i<values.length;i++)if(values[i].equals(value))return i;return -1;}
        public boolean available(){
            Renderer value=renderer;
            if(!active||value==null||writer==null||value.getId()==null||current(value,key)==null)return false;
            return !(key.equals("tiltMode")||key.equals("orientationMode"))||(value.getTiltModeOpt().isPresent()&&value.getOrientationModeOpt().isPresent());
        }
        public String status(){
            if(renderer==null)return connection;
            if(!available())return "Renderer does not report this property";
            if(!result.isEmpty())return result;
            int index=selected();return index<0?"Renderer reports: "+current(renderer,key):"Readback: "+labels[index];
        }
        void readback(){
            if(pending!=null&&pending.equals(current(renderer,key))){pending=null;result="Confirmed by renderer readback";}
        }
        void expire(){if(pending!=null&&System.currentTimeMillis()-pendingAt>30000){pending=null;result="Request was not confirmed by renderer readback";}}
        public void select(int index){
            if(index<0||index>=values.length)throw new IllegalArgumentException("Invalid navigation option");
            if(!available())throw new IllegalStateException(status());
            if(pending!=null)throw new IllegalStateException("Previous request is awaiting renderer readback");
            final int token=generation;final Renderer value=renderer;final String choice=values[index];
            try {
                RsiPromise<Void> request;
                if(key.equals("routeColor"))request=writer.rsiSetRouteColor(value.getId(),choice);
                else if(key.equals("fontSizes"))request=writer.rsiSetFontSizes(value.getId(),choice);
                else if(key.equals("cameraTransition"))request=writer.rsiSetCameraTransition(value.getId(),choice);
                else if(key.equals("traffic")){
                    List<String> layers=new ArrayList<String>(value.getLayers());layers.removeAll(Collections.singleton("traffic"));if(choice.equals("on"))layers.add("traffic");
                    request=writer.rsiSetLayersToRenderer(value.getId(),layers);
                }else if(key.equals("tiltMode"))request=writer.rsiSetTiltAndOrientationModeToCamera(value.getId(),choice,value.getOrientationMode());
                else request=writer.rsiSetTiltAndOrientationModeToCamera(value.getId(),value.getTiltMode(),choice);
                pending=choice;pendingAt=System.currentTimeMillis();result="Request submitted; awaiting renderer response";
                request.thenAccept(ignored->{if(token==generation&&active){result="Request accepted; awaiting readback";lastPoll=0;}})
                    .onError(error->{if(token==generation&&active){pending=null;result="Request rejected: "+message(error);}});
            }catch(Throwable error){pending=null;result="Request failed: "+message(error);throw new IllegalStateException(result,error);}
        }
    }

    private static final class Unavailable implements Control {
        final String id,label,reason;
        Unavailable(String id,String label,String reason){this.id=id;this.label=label;this.reason=reason;}
        public String id(){return "navigation."+id;}
        public String label(){return label;}
        public String[] options(){return new String[]{"Unavailable in this Nav2 interface"};}
        public int selected(){return -1;}
        public boolean available(){return false;}
        public String status(){return reason;}
        public void select(int index){throw new IllegalStateException(reason);}
    }
}
