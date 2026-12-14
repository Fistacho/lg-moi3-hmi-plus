package moi3.expert.vehicle;

import com.lge.mib3oi.dsi.base.ServiceManager;
import de.vw.mib.asl.clientapi.ASLClientAPIRegistry;
import de.vw.mib.asl.framework.api.dsiproxy.DSIProxyFactory;
import de.vw.mib.asl.internal.car.abstractclasses.dsiadapter.DSICarAirConditionAdapter;
import moi3.expert.Control;
import org.dsi.ifc.base.DSIListener;
import org.dsi.ifc.caraircondition.*;
import org.dsi.ifc.global.CarViewOption;
import org.osgi.framework.ServiceReference;
import java.lang.reflect.*;
import java.util.*;

/** Reviewed vehicle-preference requests. No reset, calibration, movement or driving actions. */
public final class VehicleControls {
    private static final String SETTINGS="de.vw.mib.asl.clientapi.car.settings.";
    private static final String VIEW="de.vw.mib.asl.clientapi.car.viewoptions.";
    private static final String SOUND="de.vw.mib.asl.clientapi.sound.SoundClientAPI";
    private static final String VIDEO="de.vw.mib.asl.clientapi.carparking.videosettings.CarParkingVideoSettingsAPI";
    private static final String FPA="de.vw.mib.asl.clientapi.car.fpa.CarDrivingModeAPI";
    private static final List<Control> CONTROLS=new ArrayList<Control>();
    private static final Climate CLIMATE=new Climate();
    private static final String[] BOOL={"Off","On"};
    static {
        String mfa=SETTINGS+"mfa.CarSettingsMfaAPI";
        add(bool("mfa.digitalSpeed","Digital speed",mfa,"IsDigitalSpeedOn","setDigitalSpeed"));
        add(bool("mfa.oilTemperature","Oil temperature",mfa,"IsOilTemperatureOn","setOilTemperature"));
        add(bool("mfa.coolantTemperature","Coolant temperature",mfa,"IsCoolantTemperatureOn","setCoolantTemperature"));
        add(bool("mfa.currentConsumption","Current consumption",mfa,"IsCurrentConsumptionOn","setCurrentConsumption"));
        add(bool("mfa.averageConsumption","Average consumption",mfa,"IsAverageConsumptionOn","setAverageConsumption"));
        add(bool("mfa.averageSpeed","Average speed",mfa,"IsAverageSpeedOn","setAverageSpeed"));
        add(bool("mfa.travelTime","Travel time",mfa,"IsTimeOn","setTime"));
        add(bool("mfa.distance","Travel distance",mfa,"IsDistanceOn","setDistance"));
        add(bool("mfa.ecoTips","Eco live tips",mfa,"IsEcoLiveTipsOn","setEcoLiveTips"));
        add(bool("mfa.signAssist","Sign-assist display",mfa,"IsSignAssistOn","setSignAssist"));

        String light=SETTINGS+"light.CarSettingsLightAPI";
        String lightView=VIEW+"light.CarLightViewOptionsAPI";
        add(new AslChoice("lightingasl.comingHome","Coming-home duration",light,"ComingHome","setComingHome",new String[]{"Off","10 s","20 s","30 s","40 s","50 s","60 s"},new int[]{0,10,20,30,40,50,60}).cap(lightView,"ExtLight","ComingHome"));
        add(new AslChoice("lightingasl.leavingHome","Leaving-home duration",light,"LeavingHome","setLeavingHome",new String[]{"Off","10 s","20 s","30 s","40 s","50 s","60 s"},new int[]{0,10,20,30,40,50,60}).cap(lightView,"ExtLight","LeavingHome"));
        add(new AslChoice("lightingasl.switchSensitivity","Automatic light sensitivity",light,"LightMediumResponse","setLightMediumResponse",new String[]{"Early","Medium","Late"},new int[]{0,1,2}).cap(lightView,"ExtLight","SwitchOnSensitivity"));
        add(bool("lightingasl.dayRunning","Daytime running lights",light,"IsDaytimeRunningLightOn","setDaytimeRunningLight").cap(lightView,"ExtLight","DayLight"));
        add(bool("lightingasl.motorwayBlink","Motorway indicator repeat",light,"IsMotorwayBlinkingOn","setMotorwayBlinking").cap(lightView,"ExtLight","MotorwayBlinking"));
        add(new AslChoice("lightingasl.rearAnimation","Rear-light animation",light,"RearLampAnimation","setRearLampAnimation",new String[]{"Static","Linear","Rotating","Crossing"},new int[]{0,1,2,3}).cap(lightView,"ExtLight","AnimationRearLight"));
        add(new AslChoice("lightingasl.turnAnimation","Turn-light animation",light,"TurnLightAnimation","setTurnLightAnimation",new String[]{"Static","Wiping","Rapid","Trailed"},new int[]{0,1,2,3}).cap(lightView,"ExtLight","AnimationTurnLight"));

        String driveView=VIEW+"drivingcharacteristics.CarDrivingCharacteristicsViewOptionsAPI";
        add(new DrivingProfileChoice("drivemode.profile","Current driving profile"));
        add(new AslChoice("drivemode.operation","Hybrid operation mode",FPA,"ActiveOperationMode","setActiveOperationMode",new String[]{"EV","Hybrid","Battery hold","Battery charge","SOC control","Hybrid sport"},new int[]{1,2,3,4,5,6}).cap(driveView,"Charisma","ActiveOperationMode"));
        add(bool("drivemode.hybridSport","Hybrid sport",FPA,"IsCharismaHybridSport","setCharismaHybridSport"));
        add(bool("drivemode.eSound","Electric drive sound",FPA,"IsESoundOn","setESound"));

        add(new AslChoice("lighting.switchSensitivity","Automatic light sensitivity",light,"LightMediumResponse","setLightMediumResponse",new String[]{"Early","Medium","Late"},new int[]{0,1,2}).cap(lightView,"ExtLight","SwitchOnSensitivity"));
        add(bool("lighting.rainLight","Automatic light in rain",light,"IsAutomaticLightRainOn","setAutomaticLightRain").cap(lightView,"ExtLight","AutomaticLight"));
        add(bool("lighting.dynamicBending","Dynamic cornering light",light,"IsDynamicLightBendingOn","setDynamicLightBending").cap(lightView,"ExtLight","AdaptiveLightSystem"));
        add(bool("lighting.motorwayBlink","Motorway indicator repeat",light,"IsMotorwayBlinkingOn","setMotorwayBlinking").cap(lightView,"ExtLight","MotorwayBlinking"));
        add(bool("lighting.dayRunning","Daytime running lights",light,"IsDaytimeRunningLightOn","setDaytimeRunningLight").cap(lightView,"ExtLight","DayLight"));
        add(new SoundRange("audio.subwoofer","Subwoofer level","Subwoofer","SubIsAvailable"));
        add(new SoundRange("audio.surround","Surround level","Surround",null));
        add(new SoundRange("audio.eq1","Equalizer band 1","EQ1","EQ1IsAvailable"));
        add(new SoundRange("audio.eq2","Equalizer band 2","EQ2","EQ2IsAvailable"));
        add(new SoundRange("audio.eq3","Equalizer band 3","EQ3","EQ3IsAvailable"));
        add(new SoundRange("audio.parkingAttenuation","Parking entertainment attenuation","AttenuationParking",null));
        add(new SoundRange("audio.doorAttenuation","Door-open entertainment attenuation","AttenuationOpenDoors",null));
        add(bool("audio.goodbye","Goodbye sound",SOUND,"GoodbyeSoundActivityState","setGoodbyeSoundActivityState"));
        // These are sound feedback preferences, not a claim that the panel has a tactile actuator.
        add(bool("haptics.touchSound","Touchscreen sound feedback",SOUND,"TouchScreenFeedbackState","setTouchScreenFeedbackState"));
        add(bool("haptics.buttonSound","Sensor-button sound feedback",SOUND,"SensorButtonFeedbackState","setSensorButtonFeedbackState"));
        add(bool("haptics.gestureSound","Gesture sound feedback",SOUND,"SpaceGestureFeedbackState","setSpaceGestureFeedbackState"));
        add(new Unavailable("haptics.tactile","Tactile feedback","No verified tactile preference/readback in this build; feedback sound is separate"));
        add(new ClimateChoice("climate.indirect","Indirect ventilation",false));
        add(new ClimateChoice("climate.windowAuto","Automatic front-window heating",true));
        String seats=SETTINGS+"seats.CarSettingsSeatsAPI";
        String seatView=VIEW+"seat.CarSeatViewOptionsAPI";
        add(bool("seats.driverEntry","Driver seat easy entry",seats,"IsEasyEntryExitDriverOn","setEasyEntryExitDriver").cap(seatView,"Seat","SeatEasyEntryFrontLeft"));
        add(bool("seats.passengerEntry","Passenger seat easy entry",seats,"IsEasyEntryExitPassengerOn","setEasyEntryExitPassenger").cap(seatView,"Seat","SeatEasyEntryFrontRight"));
        add(new CameraRange("parking.cameraBrightness","Camera brightness","Brightness"));
        add(new CameraRange("parking.cameraContrast","Camera contrast","Contrast"));
        add(new CameraRange("parking.cameraColor","Camera colour","Color"));
        String mirrors=SETTINGS+"mirrors.CarSettingsMirrorsAPI";
        String comfortView=VIEW+"comfort.CarComfortViewOptionsAPI";
        add(bool("comfort.mirrorFold","Fold mirrors when locking",mirrors,"MirrorFolding","setMirrorFolding").cap(comfortView,"Mirror","MirrorFolding"));
        add(bool("comfort.mirrorLower","Mirror lowering in reverse",mirrors,"MirrorLowering","setMirrorLowering").cap(comfortView,"Mirror","MirrorLowering"));
        add(bool("comfort.mirrorSync","Synchronized mirror adjustment",mirrors,"MirrorSyncAdjust","setMirrorSyncAdjust").cap(comfortView,"Mirror","MirrorSyncAdjust"));
        String wipers=SETTINGS+"wipers.CarSettingsWipersAPI";
        add(bool("comfort.rainSensor","Rain sensor",wipers,"IsRainSensorOn","setRainSensor").cap(comfortView,"Wiper","WiperRainSensorOnOff"));
        add(bool("comfort.rearWiper","Rear wiping in reverse",wipers,"IsRearWipingOn","setRearWiping").cap(comfortView,"Wiper","WiperRearWiping"));
        String doors=SETTINGS+"openclose.CarSettingsOpenCloseAPI";
        add(bool("comfort.autoLock","Automatic locking",doors,"IsAutomaticLockingOn","setAutomaticLocking").cap(comfortView,"DoorLocking","AutoLock"));
        add(bool("comfort.autoUnlock","Automatic unlocking",doors,"IsAutomaticUnlockingOn","setAutomaticUnlocking").cap(comfortView,"DoorLocking","AutoUnlock"));
        add(bool("comfort.rainClosing","Rain closing",doors,"IsRainProtectionSystemOn","setRainProtectionSystem").cap(comfortView,"DoorLocking","RainClosing"));
    }
    private VehicleControls(){}
    public static List<Control> controls(){return Collections.unmodifiableList(CONTROLS);}
    private static void add(Control c){CONTROLS.add(c);}
    private static AslChoice bool(String id,String label,String api,String attribute,String setter){return new AslChoice(id,label,api,attribute,setter,BOOL,null);}
    /** Call when changing expert pages; only the active climate page owns DSI demand. */
    public static void activate(String prefix){CLIMATE.active=prefix!=null&&prefix.startsWith("climate");if(!CLIMATE.active)CLIMATE.close();else CLIMATE.tick();}
    public static void tick(){if(CLIMATE.active)CLIMATE.tick();}
    public static void close(){CLIMATE.active=false;CLIMATE.close();}

    static Object call(Object target,String name,Object... args)throws Exception{
        if(target==null)throw new IllegalStateException("Service not connected");
        for(Method m:target.getClass().getMethods())if(m.getName().equals(name)&&m.getParameterTypes().length==args.length){m.setAccessible(true);return m.invoke(target,args);}
        throw new NoSuchMethodException(name);
    }
    static boolean yes(Object v){return Boolean.TRUE.equals(v);}
    static int integer(Object v){return ((Number)v).intValue();}
    static String message(Throwable error){while(error instanceof InvocationTargetException&&error.getCause()!=null)error=error.getCause();return error.getClass().getSimpleName()+": "+String.valueOf(error.getMessage());}
    static final class Api {
        final String name;Object value;
        Api(String name){this.name=name;}
        Object get()throws Exception{
            if(value!=null)return value;
            ServiceReference ref=ServiceManager.bundleContext.getServiceReference(ASLClientAPIRegistry.class.getName());
            if(ref==null)throw new IllegalStateException("ASL registry unavailable");
            ASLClientAPIRegistry registry=(ASLClientAPIRegistry)ServiceManager.bundleContext.getService(ref);
            value=registry.getAPI((Class)Class.forName(name),0);return value;
        }
        Object attributes()throws Exception{return call(get(),"attributes");}
    }
    static abstract class Base implements Control {
        final String id,label;String detail="Awaiting valid backend data",requestFailure;Object requested;
        Base(String id,String label){this.id=id;this.label=label;}
        public String id(){return id;}
        public String label(){return label;}
        public String status(){available();return detail;}
        void fail(Throwable e){detail=message(e);}
        void readback(Object actual){if(requestFailure!=null){detail=requestFailure;return;}if(requested!=null){if(requested.equals(actual)){detail="Readback confirmed";requested=null;}else detail="Requested "+requested+"; backend still reports "+actual;}else detail="Backend readback: "+actual;}
        void request(final Api api,String setter,Object... values)throws Exception{
            Object requests=call(api.get(),"requests");Method method=null;
            for(Method m:requests.getClass().getMethods())if(m.getName().equals(setter)&&m.getParameterTypes().length==values.length+1){method=m;break;}
            if(method==null)throw new NoSuchMethodException(setter);
            Class<?> response=method.getParameterTypes()[0];
            Object callback=Proxy.newProxyInstance(response.getClassLoader(),new Class<?>[]{response},(proxy,m,args)->{
                if(m.getName().equals("request_finished")&&args!=null&&args.length>0){int result=integer(args[0]);if(result!=0){requestFailure="Request rejected ("+result+")";detail=requestFailure;}}
                if(m.getName().equals("toString"))return "ExpertSettingsResponse";
                if(m.getReturnType()==boolean.class)return false;if(m.getReturnType()==int.class)return 0;return null;
            });
            Object[] args=new Object[values.length+1];args[0]=callback;System.arraycopy(values,0,args,1,values.length);
            requestFailure=null;detail="Request sent; awaiting backend readback";method.setAccessible(true);method.invoke(requests,args);
        }
    }
    static final class AslChoice extends Base {
        final Api api;final String attribute,setter;final String[] choices;final int[] numbers;
        Api capability;String capabilityGroup,capabilityName;
        AslChoice(String id,String label,String api,String attribute,String setter,String[] choices,int[] numbers){super(id,label);this.api=new Api(api);this.attribute=attribute;this.setter=setter;this.choices=choices.clone();this.numbers=numbers==null?null:numbers.clone();}
        AslChoice cap(String api,String group,String property){capability=new Api(api);capabilityGroup=group;capabilityName=property;return this;}
        Object actual()throws Exception{return call(api.attributes(),"get"+attribute);}
        public String[] options(){return choices.clone();}
        public int selected(){try{if(!yes(call(api.attributes(),"is"+attribute+"Valid")))return -1;Object value=actual();if(numbers==null)return yes(value)?1:0;for(int i=0;i<numbers.length;i++)if(integer(value)==numbers[i])return i;}catch(Exception e){fail(e);}return -1;}
        public boolean available(){try{
            if(!yes(call(api.attributes(),"is"+attribute+"Valid"))){detail="No valid backend value";return false;}
            if(capability!=null){Object attrs=capability.attributes();if(!yes(call(attrs,"is"+capabilityGroup+"Valid"))){detail="Capability unavailable";return false;}
                Object group=call(attrs,"get"+capabilityGroup),state=call(group,"get"+capabilityName);
                if(state==null||!yes(call(state,"isIsExistentSet"))||!yes(call(state,"isIsAvailableSet"))||!yes(call(state,"getIsExistent"))||!yes(call(state,"getIsAvailable"))){detail="Unsupported or currently restricted";return false;}}
            readback(actual());return true;
        }catch(Exception e){fail(e);return false;}}
        public void select(int index){if(index<0||index>=choices.length)throw new IllegalArgumentException("Invalid option");if(!available())throw new IllegalStateException(detail);
            Object value=numbers==null?Boolean.valueOf(index==1):Integer.valueOf(numbers[index]);requested=value;try{request(api,setter,value);}catch(Exception e){fail(e);throw new IllegalStateException(detail,e);}}
    }
    static final class DrivingProfileChoice extends Base {
        final Api api=new Api(FPA);int[] ids=new int[0];String[] choices=new String[0];
        DrivingProfileChoice(String id,String label){super(id,label);}
        void load()throws Exception{
            Object attrs=api.attributes();if(!yes(call(attrs,"isDrivingProfilesValid"))||!yes(call(attrs,"isCurrentProfileValid"))){ids=new int[0];choices=new String[0];detail="No valid advertised driving profiles";return;}
            Object list=call(attrs,"getDrivingProfiles");int size=integer(call(list,"size"));List<Integer> found=new ArrayList<Integer>();
            for(int i=0;i<size;i++){Object profile=call(list,"get",i);if(yes(call(profile,"isProfileIdSet"))&&yes(call(profile,"isProfileAvailableSet"))&&yes(call(profile,"getProfileAvailable")))found.add(integer(call(profile,"getProfileId")));}
            ids=new int[found.size()];choices=new String[found.size()];for(int i=0;i<found.size();i++){ids[i]=found.get(i);choices[i]="Profile "+ids[i];}
        }
        public String[] options(){try{load();}catch(Exception e){fail(e);}return choices.clone();}
        public int selected(){try{load();int current=integer(call(api.attributes(),"getCurrentProfile"));for(int i=0;i<ids.length;i++)if(ids[i]==current)return i;}catch(Exception e){fail(e);}return -1;}
        public boolean available(){try{load();if(ids.length==0)return false;readback(integer(call(api.attributes(),"getCurrentProfile")));return true;}catch(Exception e){fail(e);return false;}}
        public void select(int index){if(!available())throw new IllegalStateException(detail);if(index<0||index>=ids.length)throw new IllegalArgumentException("Invalid profile");requested=ids[index];try{request(api,"setCurrentProfile",ids[index]);}catch(Exception e){fail(e);throw new IllegalStateException(detail,e);}}
    }
    static abstract class Range extends Base {
        final Api api;int min,max,step=1,current;
        Range(String id,String label,String api){super(id,label);this.api=new Api(api);}
        abstract boolean load()throws Exception;
        abstract void send(int value)throws Exception;
        boolean checked()throws Exception{if(!load())return false;if(min>max||step<1){detail="Backend range is not suitable for this selector";return false;}long count=((long)max-min)/step+1;if(count<1||count>128){detail="Backend range is not suitable for this selector";return false;}return true;}
        public String[] options(){try{if(!checked())return new String[]{"Unavailable"};String[] result=new String[(max-min)/step+1];for(int i=0;i<result.length;i++)result[i]=Integer.toString(min+i*step);return result;}catch(Exception e){fail(e);return new String[]{"Unavailable"};}}
        public int selected(){try{if(checked()&&current>=min&&current<=max&&(current-min)%step==0)return (current-min)/step;}catch(Exception e){fail(e);}return -1;}
        public boolean available(){try{if(!checked())return false;readback(current);return true;}catch(Exception e){fail(e);return false;}}
        public void select(int index){if(!available())throw new IllegalStateException(detail);if(index<0||index>=(max-min)/step+1)throw new IllegalArgumentException("Invalid option");int value=min+index*step;requested=value;try{send(value);}catch(Exception e){fail(e);throw new IllegalStateException(detail,e);}}
    }
    static final class SoundRange extends Range {
        final String attribute,existence;int type;
        SoundRange(String id,String label,String attribute,String existence){super(id,label,SOUND);this.attribute=attribute;this.existence=existence;}
        boolean load()throws Exception{
            Object attrs=api.attributes();if(!yes(call(attrs,"is"+attribute+"Valid"))){detail="No valid audio parameter";return false;}
            if(existence!=null&&(!yes(call(attrs,"is"+existence+"Valid"))||!yes(call(attrs,"get"+existence)))){detail="Audio feature not installed";return false;}
            Object parameter=call(attrs,"get"+attribute);
            for(String field:new String[]{"Type","Value","ValueMin","ValueMax","Activity"})if(!yes(call(parameter,"is"+field+"Set"))){detail="Incomplete audio parameter";return false;}
            if(!yes(call(parameter,"getActivity"))){detail="Audio parameter currently unavailable";return false;}
            type=integer(call(parameter,"getType"));current=integer(call(parameter,"getValue"));min=integer(call(parameter,"getValueMin"));max=integer(call(parameter,"getValueMax"));step=1;return true;
        }
        void send(int value)throws Exception{request(api,"setSoundparameterValue",type,value);}
    }
    static final class CameraRange extends Range {
        final String property;
        CameraRange(String id,String label,String property){super(id,label,VIDEO);this.property=property;}
        boolean load()throws Exception{
            Object attrs=api.attributes();if(!yes(call(attrs,"isIsVideoSettingsExistValid"))||!yes(call(attrs,"getIsVideoSettingsExist"))){detail="Parking camera settings unavailable";return false;}
            if(!yes(call(attrs,"is"+property+"ConfigValid"))||!yes(call(attrs,"is"+property+"ValueValid"))){detail="No valid camera configuration/value";return false;}
            Object config=call(attrs,"get"+property+"Config");
            for(String field:new String[]{"IsExistent","MinValue","MaxValue","Resolution"})if(!yes(call(config,"is"+field+"Set"))){detail="Incomplete camera range";return false;}
            if(!yes(call(config,"getIsExistent"))){detail="Camera control not installed";return false;}
            if(yes(call(config,"isRestrictionReasonSet"))){String reason=String.valueOf(call(config,"getRestrictionReason"));if(!reason.isEmpty()&&!reason.equals("none")&&!reason.equals("noRestriction")){detail="Restricted: "+reason;return false;}}
            min=integer(call(config,"getMinValue"));max=integer(call(config,"getMaxValue"));step=integer(call(config,"getResolution"));current=integer(call(attrs,"get"+property+"Value"));return true;
        }
        void send(int value)throws Exception{request(api,"set"+property,value);}
    }
    static final class Unavailable extends Base {
        final String reason;
        Unavailable(String id,String label,String reason){super(id,label);this.reason=reason;}
        public String[] options(){return new String[]{"Unavailable"};}
        public int selected(){return -1;}
        public boolean available(){detail=reason;return false;}
        public void select(int index){throw new IllegalStateException(reason);}
    }
    static final class Climate {
        boolean active,subscribed,requestFailed;long retry;
        DSICarAirCondition service;AirconMasterViewOptions options;boolean optionsValid,indirectValid,windowValid,indirect,window;
        String error="Awaiting climate view options";
        final DSICarAirConditionAdapter listener=new DSICarAirConditionAdapter(){
            public void updateAirconIndirectVentilation(boolean value,int valid){if(active){indirect=value;indirectValid=valid==DSIListener.ATTRVALIDFLAG_VALID;}}
            public void updateAirconFrontWindowHeaterAuto(boolean value,int valid){if(active){window=value;windowValid=valid==DSIListener.ATTRVALIDFLAG_VALID;}}
            public void updateAirconViewOptionsMaster(AirconMasterViewOptions value,int valid){if(active){options=value;optionsValid=valid==DSIListener.ATTRVALIDFLAG_VALID;}}
            public void asyncException(int code,String text,int request){error="Climate request failed: "+code+" "+text;requestFailed=true;}
        };
        void tick(){if(!active||subscribed||System.currentTimeMillis()<retry)return;retry=System.currentTimeMillis()+5000;
            try{service=(DSICarAirCondition)DSIProxyFactory.getDSIProxyAPI().getDSIProxy().getService(null,DSICarAirCondition.class);
                service.setNotification(new int[]{DSICarAirCondition.ATTR_AIRCONVIEWOPTIONSMASTER,DSICarAirCondition.ATTR_AIRCONINDIRECTVENTILATION,DSICarAirCondition.ATTR_AIRCONFRONTWINDOWHEATERAUTO},listener);subscribed=true;error="Awaiting climate backend readback";
            }catch(Exception e){error=message(e);}}
        void close(){if(subscribed&&service!=null)try{service.clearNotification(listener);}catch(Exception e){error=message(e);}subscribed=false;service=null;options=null;optionsValid=false;indirectValid=false;windowValid=false;requestFailed=false;retry=0;}
    }
    static final class ClimateChoice extends Base {
        final boolean window;
        ClimateChoice(String id,String label,boolean window){super(id,label);this.window=window;}
        public String[] options(){return BOOL.clone();}
        public int selected(){return (window?CLIMATE.windowValid:CLIMATE.indirectValid)?((window?CLIMATE.window:CLIMATE.indirect)?1:0):-1;}
        public boolean available(){CLIMATE.tick();if(!CLIMATE.active){detail="Open Climate to subscribe";return false;}
            if(!CLIMATE.subscribed||!CLIMATE.optionsValid||CLIMATE.options==null){detail=CLIMATE.error;return false;}
            CarViewOption option=window?CLIMATE.options.airconFrontWindowHeaterAuto:CLIMATE.options.airconIndirectVentilation;
            if(option==null||option.state!=2){detail="Climate function unsupported/restricted";return false;}
            if(!(window?CLIMATE.windowValid:CLIMATE.indirectValid)){detail="Awaiting valid climate value";return false;}
            if(CLIMATE.requestFailed)detail=CLIMATE.error;else readback(window?CLIMATE.window:CLIMATE.indirect);return true;}
        public void select(int index){if(index<0||index>1)throw new IllegalArgumentException("Invalid option");if(!available())throw new IllegalStateException(detail);requested=index==1;detail="Request sent; awaiting climate readback";
            CLIMATE.requestFailed=false;
            try{if(window)CLIMATE.service.setAirconFrontWindowHeaterAuto(index==1);else CLIMATE.service.setAirconIndirectVentilation(index==1);}
            catch(RuntimeException error){CLIMATE.requestFailed=true;CLIMATE.error=message(error);detail=CLIMATE.error;throw new IllegalStateException(detail,error);}}
    }
}
