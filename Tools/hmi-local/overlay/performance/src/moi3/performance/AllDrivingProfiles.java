package moi3.performance;

import java.lang.ref.WeakReference;
import java.lang.reflect.Field;
import java.nio.file.*;
import org.dsi.ifc.cardrivingcharacteristics.*;
import org.dsi.ifc.global.CarViewOption;

/** Opt-in HMI capability override. Requests and active-profile feedback remain vehicle-owned. */
public final class AllDrivingProfiles {
    private static volatile StartStopPreference preference;
    private static WeakReference<DSICarDrivingCharacteristicsListener> receiver=new WeakReference<DSICarDrivingCharacteristicsListener>(null);
    private static CharismaViewOptions original;
    private static int validity;
    private static Boolean applied;
    private static int requested;
    private static long requestedAt;
    private static String result;
    private AllDrivingProfiles(){}

    static Path file(){
        String explicit=System.getProperty("moi3.allprofiles.settings.file","");
        if(!explicit.isEmpty())return Paths.get(explicit);
        return Boolean.getBoolean("moi3.oncar")?Paths.get("/vw/moi3-hmi-trial/all-driving-profiles.properties"):
            Paths.get(System.getProperty("moi3.local.root","")+"/tmp/all-driving-profiles.properties");
    }
    static boolean enabled(){return preference!=null&&preference.loaded()&&preference.enabled();}
    static boolean available(){return preference!=null&&preference.loaded()&&!preference.saving();}
    static synchronized String status(){
        if(preference==null||!preference.loaded())return "Loading driving profiles…";
        if(preference.saving())return "Saving driving profiles…";
        if(preference.failure()!=null)return preference.failure();
        if(!enabled())return "Off";
        if(result!=null)return result;
        if(requested!=0)return "Waiting for vehicle to confirm profile "+requested+"…";
        if(!usable(original,validity))return "Waiting for available vehicle profile service";
        return "On";
    }
    static synchronized void toggle(){
        if(!available())return;
        preference.save(!enabled());requested=0;result=null;
    }
    static void tick(){
        DSICarDrivingCharacteristicsListener listener=null;CharismaViewOptions source=null;int valid=0;
        synchronized(AllDrivingProfiles.class){
            if(preference==null)preference=new StartStopPreference(file());
            if(!preference.loaded()||preference.saving())return;
            boolean on=enabled();
            if(!on){requested=0;result=null;}
            else if(requested!=0&&System.nanoTime()-requestedAt>=5000000000L){
                result="Vehicle did not confirm profile "+requested;requested=0;
            }
            if(applied==null||applied.booleanValue()!=on){
                listener=receiver.get();source=original;valid=validity;
            }
        }
        // Replay the original local capability callback, never a vehicle setter.
        if(listener!=null&&source!=null)listener.updateCharismaViewOptions(source,valid);
    }
    public static synchronized CharismaViewOptions options(DSICarDrivingCharacteristicsListener listener,CharismaViewOptions source,int valid){
        DrivingProfileBackend.factoryOptions(source,valid);
        receiver=new WeakReference<DSICarDrivingCharacteristicsListener>(listener);original=source;validity=valid;
        boolean on=enabled();applied=Boolean.valueOf(on);
        return effective(source,valid,on);
    }
    static CharismaViewOptions effective(CharismaViewOptions source,int valid,boolean on){
        if(!on||!usable(source,valid))return source;
        try{
            CharismaViewOptions copy=copy(source);
            copy.configuration=copy(source.configuration);
            copy.configuration.profilesAvailable=copy(source.configuration.profilesAvailable);
            for(Field field:CharismaProfiles.class.getFields())
                if(field.getType()==boolean.class)field.setBoolean(copy.configuration.profilesAvailable,true);
            for(Field field:CharismaViewOptions.class.getFields())if(field.getType()==CarViewOption.class&&field.getName().startsWith("profile")){
                CarViewOption state=(CarViewOption)field.get(source);
                // Keep explicit restrictions, ignition/service gates and the original raw DSI object intact.
                if(state==null||state.reason==0)field.set(copy,new CarViewOption(2,0));
            }
            return copy;
        }catch(ReflectiveOperationException failure){
            System.err.println("[ALL DRIVING PROFILES] Capability override unavailable: "+failure);return source;
        }
    }
    private static boolean usable(CharismaViewOptions source,int valid){
        return valid==1&&source!=null&&source.configuration!=null&&source.configuration.profilesAvailable!=null
            &&source.configuration.screensAvailable!=null&&(source.configuration.screensAvailable.profile||source.configuration.screensAvailable.profiledcc)
            &&allowed(source.activeProfile)&&allowed(source.charismaList);
    }
    private static boolean allowed(CarViewOption value){return value!=null&&value.state==2&&value.reason==0;}
    @SuppressWarnings("unchecked")
    private static <T> T copy(T source)throws ReflectiveOperationException{
        T target=(T)source.getClass().getConstructor().newInstance();
        for(Field field:source.getClass().getFields())if(!java.lang.reflect.Modifier.isStatic(field.getModifiers()))field.set(target,field.get(source));
        return target;
    }
    /** Observe the factory request; returning from its setter is never treated as success. */
    public static synchronized void request(int profile){
        if(!enabled()||profile<1||profile>19)return;
        requested=profile;requestedAt=System.nanoTime();result=null;
    }
    /** Only an independent, valid matching DSI update confirms the requested profile. */
    public static synchronized void active(int profile,int valid){
        DrivingProfileBackend.factoryActive(profile,valid);
        if(enabled()&&valid==1&&requested==profile){
            requested=0;result=null;
            System.err.println("[ALL DRIVING PROFILES] Vehicle confirmed profile "+profile);
        }
    }
}
