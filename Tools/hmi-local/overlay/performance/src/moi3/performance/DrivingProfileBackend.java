package moi3.performance;

import de.vw.mib.asl.framework.api.dsiproxy.*;
import org.dsi.ifc.base.DSIListener;
import org.dsi.ifc.cardrivingcharacteristics.*;
import org.dsi.ifc.generalvehiclestates.*;
import org.dsi.ifc.global.CarViewOption;
import org.dsi.ifc.powermanagement.*;

/** Original DSI validity is authoritative; the supplier ASL profile bridge discards it. */
final class DrivingProfileBackend implements DrivingProfileMemory.Vehicle {
    private static volatile ProfileFeedback factoryProfile=new ProfileFeedback(0,false,0);
    private static volatile CharismaViewOptions factoryViewOptions;
    private static final class ProfileFeedback {
        final int id;
        final boolean valid;
        final long sequence;
        ProfileFeedback(int id,boolean valid,long sequence){this.id=id;this.valid=valid;this.sequence=sequence;}
    }
    // Called by the existing factory listener hooks, before any UI capability override.
    static synchronized void factoryActive(int id,int valid){
        factoryProfile=new ProfileFeedback(id,valid==DSIListener.ATTRVALIDFLAG_VALID,factoryProfile.sequence+1);
    }
    static int activeFactoryProfile(){
        ProfileFeedback feedback=factoryProfile;
        return feedback.valid?feedback.id:DSICarDrivingCharacteristics.CHARISMAPROFILES_NOPROFILE_INIT;
    }
    static void factoryOptions(CharismaViewOptions options,int valid){
        factoryViewOptions=valid==DSIListener.ATTRVALIDFLAG_VALID?options:null;
    }
    private final boolean useFactoryFeedback;
    private final DSICarDrivingCharacteristics driving;
    private final DSIPowerManagement power;
    private final DSIGeneralVehicleStates general;
    private boolean ignitionValid,ignition,standstillValid,standstill,profileValid,optionsValid;
    private int profile;
    private long sequence,failures;
    private CharismaViewOptions options;
    private final DSICarDrivingCharacteristicsListener drivingListener=new DSICarDrivingCharacteristicsListener(){
        public void updateCharismaActiveProfile(int value,int valid){synchronized(DrivingProfileBackend.this){profile=value;profileValid=valid==DSIListener.ATTRVALIDFLAG_VALID;sequence++;}}
        public void updateCharismaViewOptions(CharismaViewOptions value,int valid){synchronized(DrivingProfileBackend.this){options=value;optionsValid=valid==DSIListener.ATTRVALIDFLAG_VALID&&value!=null;}}
        public void asyncException(int code,String message,int request){synchronized(DrivingProfileBackend.this){failures++;profileValid=false;}}
    };
    private final DSIPowerManagementListener powerListener=new DSIPowerManagementListener(){
        public void updateClampSignal(ClampSignal value,int valid){synchronized(DrivingProfileBackend.this){ignitionValid=valid==DSIListener.ATTRVALIDFLAG_VALID&&value!=null;ignition=value!=null&&value.clamp15;}}
        public void asyncException(int code,String message,int request){synchronized(DrivingProfileBackend.this){ignitionValid=false;}}
    };
    private final DSIGeneralVehicleStatesListener generalListener=new DSIGeneralVehicleStatesListener(){
        public void updateVehicleStandstill(boolean value,int valid){synchronized(DrivingProfileBackend.this){standstill=value;standstillValid=valid==DSIListener.ATTRVALIDFLAG_VALID;}}
        public void asyncException(int code,String message,int request){synchronized(DrivingProfileBackend.this){standstillValid=false;}}
    };
    DrivingProfileBackend(){this(DSIProxyFactory.getDSIProxyAPI().getDSIProxy());}
    private DrivingProfileBackend(DSIProxy proxy){
        this((DSICarDrivingCharacteristics)proxy.getService(null,DSICarDrivingCharacteristics.class),
             (DSIPowerManagement)proxy.getService(null,DSIPowerManagement.class),
             (DSIGeneralVehicleStates)proxy.getService(null,DSIGeneralVehicleStates.class),true);
    }
    DrivingProfileBackend(DSICarDrivingCharacteristics driving,DSIPowerManagement power,DSIGeneralVehicleStates general){
        this(driving,power,general,false);
    }
    DrivingProfileBackend(DSICarDrivingCharacteristics driving,DSIPowerManagement power,DSIGeneralVehicleStates general,boolean useFactoryFeedback){
        this.driving=driving;this.power=power;this.general=general;
        this.useFactoryFeedback=useFactoryFeedback;
        try{
            if(!useFactoryFeedback)driving.setNotification(new int[]{DSICarDrivingCharacteristics.ATTR_CHARISMAVIEWOPTIONS,DSICarDrivingCharacteristics.ATTR_CHARISMAACTIVEPROFILE},drivingListener);
            power.setNotification(DSIPowerManagement.ATTR_CLAMPSIGNAL,powerListener);
            general.setNotification(DSIGeneralVehicleStates.ATTR_VEHICLESTANDSTILL,generalListener);
        }catch(RuntimeException failure){close();throw failure;}
    }
    private void close(){
        if(!useFactoryFeedback)try{driving.clearNotification(drivingListener);}catch(RuntimeException ignored){}
        try{power.clearNotification(powerListener);}catch(RuntimeException ignored){}
        try{general.clearNotification(generalListener);}catch(RuntimeException ignored){}
    }
    public synchronized DrivingProfileMemory.State read(){
        ProfileFeedback feedback=useFactoryFeedback?factoryProfile:new ProfileFeedback(profile,profileValid,sequence);
        CharismaViewOptions options=useFactoryFeedback?factoryViewOptions:this.options;
        boolean optionsValid=useFactoryFeedback?options!=null:this.optionsValid;
        int existing=0,available=0;
        if(optionsValid&&options.configuration!=null&&options.configuration.profilesAvailable!=null){
            CharismaProfiles p=options.configuration.profilesAvailable;
            boolean[] advertised={false,p.comfort,p.autonormal,p.dynamic,p.offroadallroad,p.efficiency,p.racesport,p.individual,
                p.range,p.lift,p.offroadlevel2,p.offroadlevel3,p.offroadlevel4,p.offroadlevel5,p.offroadlevel6,p.hybridsport,p.torqueVectoring,p.racetrack,p.adaptive,p.traction};
            CarViewOption[] states={null,options.profileComfort,options.profileAutoNormal,options.profileDynamic,options.profileOffroadAllroad,
                options.profileEfficiency,options.profileRaceSport,options.profileIndividual,options.profileRange,options.profileLift,
                options.profileOffroadLevel2,options.profileOffroadLevel3,options.profileOffroadLevel4,options.profileOffroadLevel5,
                options.profileOffroadLevel6,options.profileHybridSport,options.profileTorqueVectoring,options.profileRacetrack,options.profileAdaptive,options.profileTraction};
            for(int id=1;id<advertised.length;id++)if(advertised[id]){
                existing|=1<<id;if(allowed(options.activeProfile)&&allowed(options.charismaList)&&allowed(states[id]))available|=1<<id;
            }
        }
        return new DrivingProfileMemory.State(ignitionValid,ignition,standstillValid,standstill,feedback.valid,feedback.id,optionsValid,existing,available,feedback.sequence,failures);
    }
    private static boolean allowed(CarViewOption option){return option!=null&&option.state==2&&option.reason==0;}
    public void request(int value){
        DrivingProfileMemory.State state=read();
        if(!state.ignitionValid||!state.ignition||!state.standstillValid||!state.standstill||!state.current()||!state.allowed(value))throw new IllegalStateException("Driving profile is not currently available");
        driving.setCharismaActiveProfile(value);
    }
}
