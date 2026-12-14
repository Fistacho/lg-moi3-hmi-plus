package moi3.datamonitor;

import de.vw.mib.asl.clientapi.ASLClientAPIRegistry;
import de.vw.mib.asl.clientapi.navigation.baseservice.*;
import java.util.*;

/** Read-only native navigation attributes; never substitute a saved position for a valid fix. */
final class ScreenNavigation {
    private final SignalBook book;
    private final java.util.function.Supplier<ASLClientAPIRegistry> registry;
    private NavigationBaseServiceAPI api;
    private final Set<String> subscribed=new HashSet<String>();
    private volatile Set<String> wanted=Collections.emptySet();
    private long retry;
    ScreenNavigation(SignalBook book){this(book,()->(ASLClientAPIRegistry)DataMonitor.service(ASLClientAPIRegistry.class.getName()));}
    ScreenNavigation(SignalBook book,java.util.function.Supplier<ASLClientAPIRegistry> registry){this.registry=registry;this.book=book;book.define("heading","Compass heading","NavigationBaseService.CarPosition.heading");book.define("altitude","Altitude","NavigationBaseService.Altitude");}
    private final NavigationBaseServiceAPI.Listener listener=new NavigationBaseServiceAPI.Listener.Adapter(){
        public void updateCarPosition(boolean valid,CarPosition value){
            if(!wanted.contains("heading"))return;
            boolean ok=valid&&value!=null&&value.isHeadingSet()&&value.isValiditySet()&&value.getValidity()==NavigationBaseServiceAPI.Enumerations.LocationValidation.VALID;
            Double heading=value!=null&&value.isHeadingSet()?value.getHeading():null;
            ok=ok&&heading!=null&&Double.isFinite(heading)&&heading>=0&&heading<360;
            book.observe("heading",heading,"degree",ok,true,"Navigation car position valid="+valid,VehicleSources.now());
        }
        public void updateAltitude(boolean valid,PhysicalValue value){
            if(!wanted.contains("altitude"))return;
            Double altitude=null; // Explicit boxing: a mixed double/Double ternary unboxes null and threw NullPointerException on invalid altitude.
            if(value!=null){if(value.isValueDoubleSet())altitude=Double.valueOf(value.getValueDouble());else if(value.isValueSet())altitude=Double.valueOf((double)value.getValue());}
            String unit=value!=null&&value.isUnitSet()?value.getUnit():"?";
            boolean ok=valid&&altitude!=null&&Double.isFinite(altitude)&&("m".equals(unit)||"ft".equals(unit));
            book.observe("altitude",altitude,unit,ok,true,"Navigation altitude valid="+valid,VehicleSources.now());
        }
    };
    void reconcile(Set<String> demand){
        Set<String> next=new HashSet<String>(demand);next.retainAll(Arrays.asList("heading","altitude"));wanted=Collections.unmodifiableSet(next);
        for(String id:new HashSet<String>(subscribed))if(!next.contains(id)){
            try{api.attributes().unsubscribe(listener,attribute(id));subscribed.remove(id);}catch(Exception ignored){}
            book.pause(id);
        }
        if(subscribed.containsAll(next)||VehicleSources.now()<retry)return;retry=VehicleSources.now()+5000;
        try{
            if(api==null){ASLClientAPIRegistry available=registry.get();if(available==null)return;api=available.getAPI(NavigationBaseServiceAPI.class,0);}
            for(String id:next)if(!subscribed.contains(id)){
                book.waiting(id,"Navigation; awaiting valid position");api.attributes().subscribe(listener,attribute(id));subscribed.add(id);
                if(id.equals("heading"))listener.updateCarPosition(api.attributes().isCarPositionValid(),api.attributes().getCarPosition());
                else listener.updateAltitude(api.attributes().isAltitudeValid(),api.attributes().getAltitude());
            }
        }catch(Exception|LinkageError unavailable){for(String id:next)book.note(id,"Navigation unavailable: "+unavailable.getClass().getSimpleName());}
    }
    private static int attribute(String id){return id.equals("heading")?NavigationBaseServiceAPI.Attributes.CarPosition:NavigationBaseServiceAPI.Attributes.Altitude;}
}
