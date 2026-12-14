package moi3.expert.cockpit;

import de.vw.mib.asl.framework.api.dsiproxy.DSIProxy;
import de.vw.mib.asl.framework.api.dsiproxy.DSIProxyFactory;
import moi3.expert.Control;
import org.dsi.ifc.carkombi.*;
import org.dsi.ifc.global.CarArrayListUpdateInfo;
import org.dsi.ifc.global.CarViewOption;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.*;

/** Reviewed DSICarKombi presentation controls. No coding, licensing or reset writes.
 * Subscriptions exist only while this page is open. Requests never change cached readback.
 */
public final class CockpitControls {
    private static final Session SESSION=new Session();
    private CockpitControls(){}
    public static List<Control> controls(){SESSION.open=true;tick();return SESSION.rows;}
    public static void tick(){SESSION.tick();}
    public static void close(){SESSION.close();}

    private static final class Session implements DSICarKombiListener {
        final Map<String,Object> values=new ConcurrentHashMap<String,Object>();
        final Map<String,String> messages=new ConcurrentHashMap<String,String>();
        final List<Control> rows=new ArrayList<Control>();
        volatile HUDViewOptions hud;volatile DCViewOptions dc;
        volatile DSICarKombi service;DSIProxy proxy;
        volatile boolean open;long retry;volatile String connection="Awaiting cockpit service";
        final int[] attributes={DSICarKombi.ATTR_HUDVIEWOPTIONS,DSICarKombi.ATTR_DCVIEWOPTIONS,
            DSICarKombi.ATTR_HUDHEIGHTADJUSTMENT,DSICarKombi.ATTR_HUDBRIGHTNESS,DSICarKombi.ATTR_HUDROTATIONADJUSTMENT,
            DSICarKombi.ATTR_HUDCOLOUR,DSICarKombi.ATTR_HUDCONTENT,DSICarKombi.ATTR_HUDSYSTEMONOFF,
            DSICarKombi.ATTR_HUDPRESETS,DSICarKombi.ATTR_HUDCOLLECTIVETOPICS,DSICarKombi.ATTR_HUDAUTOSKINSWITCH,
            DSICarKombi.ATTR_DCBRIGHTNESS,DSICarKombi.ATTR_DCVOLUME,DSICarKombi.ATTR_DCDISPLAYVIEWCONFIGURATION,
            DSICarKombi.ATTR_DCACTIVEDISPLAYPRESET,DSICarKombi.ATTR_DCDISPLAYPRESETSLISTUPDATEINFO,
            DSICarKombi.ATTR_DCDISPLAY1SETUP,DSICarKombi.ATTR_DCDISPLAY2SETUP,DSICarKombi.ATTR_DCDISPLAY3SETUP,
            DSICarKombi.ATTR_DCDISPLAY1MAINSELECTION,DSICarKombi.ATTR_DCDISPLAY2MAINSELECTION,DSICarKombi.ATTR_DCDISPLAY3MAINSELECTION,
            DSICarKombi.ATTR_DCADDITIONALINSTRUMENTSETUP,DSICarKombi.ATTR_DCADDITIONALINSTRUMENT2SETUP,
            DSICarKombi.ATTR_DCLEDCONFIGURATION};
        Session(){
            bool("hud.on","HUD enabled","hud","systemOnOff","hudOn",null,()->number("hudOn"),v->service.setHUDSystemOnOff(v!=0));
            relative("hud.brightness","HUD brightness","hud","brightness","hudBrightness",true,v->service.setHUDBrightness((byte)v));
            relative("hud.height","HUD height","hud","heightAdjustment","hudHeight",true,v->service.setHUDHeightAdjustment((byte)v));
            relative("hud.rotation","HUD rotation","hud","rotationAdjustment","hudRotation",false,v->service.setHUDRotationAdjustment(v));
            choice("hud.colour","HUD colour","hud","colour","hudColour",()->new String[]{"Default","Alternative"},()->new int[]{0,1},
                ()->((int[])values.get("hudColour"))[1],v->{int[] c=(int[])values.get("hudColour");service.setHUDColour(c[0],v);},
                v->config(v==0?"colourDefault":"colourAlternative"));
            choice("hud.colourDesign","HUD day/night design","hud","colour","hudColour",()->new String[]{"Automatic","Day","Night"},()->new int[]{0,1,2},
                ()->((int[])values.get("hudColour"))[0],v->{int[] c=(int[])values.get("hudColour");service.setHUDColour(v,c[1]);},
                v->config(new String[]{"colourDesignAuto","colourDesignDay","colourDesignNight"}[v]));
            bool("hud.autoSkin","HUD automatic skin","hud","autoSkinSwitch","hudAutoSkin",null,()->number("hudAutoSkin"),v->service.setHUDAutoSkinSwitch(v!=0));
            String[] presetLabels={"None","Assistance","Navigation","Sport chrono","Offroad","PHEV","Individual"};
            String[] presetFlags={"presetNone","presetAssistance","presetNavigation","presetSportChrono","presetOffroad","presetPHEV","presetIndividual"};
            choice("hud.preset","HUD preset","hud","presets","hudPresets",()->presetLabels.clone(),()->new int[]{0,1,2,3,4,5,6},
                ()->((int[])values.get("hudPresets"))[0],v->{int[] p=(int[])values.get("hudPresets");service.setHUDPresets(v,p[1]);},v->config(presetFlags[v]));
            String[][] content={{"speed","Speed"},{"warning","Warnings"},{"roadsign","Road signs"},{"rgi","Route guidance"},{"navInfo","Navigation information"},
                {"infoList","Information list"},{"telephone","Telephone"},{"efficiencyAssist","Efficiency assistance"},{"sds","Speech information"}};
            for(String[] item:content){final String field=item[0];bool("hud.content."+field,"HUD: "+item[1],"hud","content","hudContent",()->config(field),
                ()->bit(values.get("hudContent"),field),v->{HUDContent copy=copy((HUDContent)values.get("hudContent"));set(copy,field,v!=0);service.setHUDContent(copy);});}
            String[][] topics={{"acc","ACC","collectiveTopicsACC"},{"roadsign","Road signs","collectiveTopicsRSD"},{"rgi","Route guidance","collectiveTopicsRGI"},
                {"efficiencyAssist","Efficiency","collectiveTopicsEfficiencyAssist"}};
            for(String[] item:topics){final String field=item[0];choice("hud.overlay."+field,item[1]+" overlay destination","hud",item[2],"hudTopics",
                ()->new String[]{"Hidden","HUD","Virtual cockpit","HUD and cockpit"},()->new int[]{0,1,2,3},()->integer(values.get("hudTopics"),field),
                v->{HUDCollectiveTopics copy=copy((HUDCollectiveTopics)values.get("hudTopics"));set(copy,field,v);service.setHUDCollectiveTopics(copy);},v->true);}
            relative("dc.brightness","Cockpit brightness","dc","brightness","dcBrightness",false,v->service.setDCBrightness(v));
            relative("dc.volume","Cockpit sound volume","dc","volume","dcVolume",false,v->{if(dc.configuration==null||v<0||v>dc.configuration.maxVolume)throw new IllegalArgumentException("Outside reported cockpit volume range");service.setDCVolume(v);});
            choice("dc.layout","Cockpit display layout","dc","displayViewConfiguration","dcLayout",()->new String[]{"Normal","Large","View 1","View 2","View 3","View 4","View 5","View 6","View 7","View 8","View 9","View 10"},
                ()->new int[]{1,2,3,4,5,6,7,8,9,10,11,12},()->((DCDisplayViewConfiguration)values.get("dcLayout")).activeDisplayView,
                v->service.setDCDisplayViewConfiguration(new DCDisplayViewConfiguration(v)),v->true);
            bool("dc.led","Cockpit LEDs","dc","ledConfiguration","dcLed",null,()->number("dcLed"),v->service.setDCLEDConfiguration(v!=0));
            String[][] instruments={{"instrumentOnOff","Additional instrument"},{"light","Instrument light"},{"time","Instrument clock"}};
            for(String[] item:instruments){final String field=item[0];bool("dc.instrument."+field,item[1],"dc","additionalInstrumentSetup","dcInstrument",null,
                ()->bit(values.get("dcInstrument"),field),v->{DCAdditionalInstrument copy=copy((DCAdditionalInstrument)values.get("dcInstrument"));set(copy,field,v!=0);service.setDCAdditionalInstrumentSetup(copy);});}
            String[][] instruments2={{"instrumentOnOff","Second instrument"},{"digitalClock","Digital clock overlay"},{"analogClock","Analogue clock overlay"},{"compass","Compass overlay"},{"navigation","Navigation overlay"}};
            for(String[] item:instruments2){final String field=item[0];bool("dc.instrument2."+field,item[1],"dc","additionalInstrument2Setup","dcInstrument2",null,
                ()->bit(values.get("dcInstrument2"),field),v->{DCAdditionalInstrument2 copy=copy((DCAdditionalInstrument2)values.get("dcInstrument2"));set(copy,field,v!=0);service.setDCAdditionalInstrument2Setup(copy);});}
            for(int display=1;display<=3;display++){final int d=display;final String current="dcMain"+d,supported="dcSupported"+d;
                choice("dc.main"+d,"Display "+d+" content","dc","display"+d+"MainSelection",current,
                    ()->mainNames(supported),()->mainValues(supported),()->mainSelected(current),v->{DCMainItems selection=new DCMainItems();set(selection,MAIN_FIELDS[v],true);
                        if(d==1)service.setDCDisplay1MainSelection(selection);else if(d==2)service.setDCDisplay2MainSelection(selection);else service.setDCDisplay3MainSelection(selection);},v->true);
            }
            choice("dc.preset","Cockpit active preset","dc","activeDisplayPreset","dcPreset",this::presetNames,this::presetIds,()->number("dcPreset"),
                v->service.setDCActiveDisplayPreset(v),v->true);
        }
        void tick(){if(!open||service!=null||System.currentTimeMillis()<retry)return;retry=System.currentTimeMillis()+5000;
            try{proxy=DSIProxyFactory.getDSIProxyAPI().getDSIProxy();DSICarKombi candidate=(DSICarKombi)proxy.getService(null,DSICarKombi.class,0);
                proxy.addResponseListener(null,DSICarKombiListener.class,0,this);candidate.setNotification(attributes,this);service=candidate;connection="Awaiting vehicle readback and capabilities";
            }catch(Exception|LinkageError failure){service=null;connection="Cockpit service unavailable: "+failure.getClass().getSimpleName();if(proxy!=null)try{proxy.removeResponseListener(null,DSICarKombiListener.class,0,this);}catch(Exception ignored){}}
        }
        void close(){open=false;DSICarKombi old=service;service=null;try{if(old!=null)old.clearNotification(attributes,this);}catch(Exception ignored){}
            try{if(proxy!=null)proxy.removeResponseListener(null,DSICarKombiListener.class,0,this);}catch(Exception ignored){}hud=null;dc=null;values.clear();messages.clear();connection="Page closed";retry=0;}
        void accept(String key,Object value,int validity){if(!open)return;if(validity==1&&value!=null)values.put(key,value);else values.remove(key);for(Control row:rows)if(row instanceof Row&&((Row)row).key.equals(key))messages.remove(row.id());}
        int number(String key){Object value=values.get(key);return value instanceof Boolean?((Boolean)value?1:0):((Number)value).intValue();}
        boolean config(String field){return hud!=null&&hud.configuration!=null&&bit(hud.configuration,field)!=0;}
        CarViewOption viewOption(String domain,String field){Object options="hud".equals(domain)?hud:dc;try{return options==null?null:(CarViewOption)options.getClass().getField(field).get(options);}catch(ReflectiveOperationException absent){return null;}}
        void bool(String id,String label,String domain,String capability,String key,BooleanSupplier extra,IntSupplier current,IntConsumer action){
            choice(id,label,domain,capability,key,()->new String[]{"Off","On"},()->new int[]{0,1},current,action,v->extra==null||extra.getAsBoolean());}
        void relative(String id,String label,String domain,String capability,String key,boolean byteValue,IntConsumer action){
            rows.add(new Row(id,label,domain,capability,key,()->new String[]{"Decrease one step","Current value","Increase one step"},()->new int[]{-1,0,1},()->0,
                v->{if(v==0)return;long next=(long)number(key)+v;if(next<Integer.MIN_VALUE||next>Integer.MAX_VALUE||byteValue&&(next<Byte.MIN_VALUE||next>Byte.MAX_VALUE))throw new IllegalArgumentException("Outside transport value range");action.accept((int)next);},v->true){
                public int selected(){return 1;}String currentText(){return values.containsKey(key)?Integer.toString(number(key)):"--";}
            });}
        void choice(String id,String label,String domain,String capability,String key,Supplier<String[]> labels,Supplier<int[]> choices,IntSupplier current,IntConsumer action,IntPredicate supported){rows.add(new Row(id,label,domain,capability,key,labels,choices,current,action,supported));}
        class Row implements Control {
            final String id,label,domain,capability,key;final Supplier<String[]> labels;final Supplier<int[]> choices;final IntSupplier current;final IntConsumer action;final IntPredicate supported;
            Row(String id,String label,String domain,String capability,String key,Supplier<String[]> labels,Supplier<int[]> choices,IntSupplier current,IntConsumer action,IntPredicate supported){this.id=id;this.label=label;this.domain=domain;this.capability=capability;this.key=key;this.labels=labels;this.choices=choices;this.current=current;this.action=action;this.supported=supported;}
            public String id(){return id;}public String label(){return label;}public String[] options(){String[] out=labels.get();return out.length==0?new String[]{"Awaiting advertised options"}:out;}
            public int selected(){if(!values.containsKey(key))return -1;int value=current.getAsInt(),i=0;for(int candidate:choices.get()){if(value==candidate)return i;i++;}return -1;}
            public boolean available(){CarViewOption option=viewOption(domain,capability);return open&&service!=null&&option!=null&&option.state==2&&values.containsKey(key)&&choices.get().length>0;}
            String currentText(){if(!values.containsKey(key))return "--";int selected=current.getAsInt(),i=0;int[] candidates=choices.get();String[] names=labels.get();for(int value:candidates){if(value==selected)return names[i];i++;}return "Value "+selected;}
            public String status(){CarViewOption option=viewOption(domain,capability);if(service==null)return connection;if(option==null)return "Awaiting capability report";if(option.state!=2)return "Unavailable (state "+option.state+", reason "+option.reason+")";
                if(!values.containsKey(key))return "Awaiting valid vehicle readback";String pending=messages.get(id);return "Readback: "+currentText()+(pending==null?"":"; "+pending);}
            public void select(int index){try{int[] candidates=choices.get();if(!available())throw new IllegalStateException(status());if(index<0||index>=candidates.length)throw new IllegalArgumentException("Invalid option");int value=candidates[index];
                    if(!supported.test(value))throw new IllegalArgumentException("Option is not advertised by this vehicle");action.accept(value);messages.put(id,"request dispatched; awaiting readback");
                }catch(Exception failure){messages.put(id,"request rejected: "+failure.getMessage());}}
        }
        String[] presetNames(){DCDisplayPresetsListRecord[] records=(DCDisplayPresetsListRecord[])values.get("dcPresetRecords");if(records==null)return new String[0];List<String> labels=new ArrayList<String>();for(DCDisplayPresetsListRecord record:records)if(record!=null&&record.state!=0)labels.add("Preset "+record.pos+" ("+presetType(record.type)+")");return labels.toArray(new String[labels.size()]);}
        int[] presetIds(){DCDisplayPresetsListRecord[] records=(DCDisplayPresetsListRecord[])values.get("dcPresetRecords");if(records==null)return new int[0];List<Integer> ids=new ArrayList<Integer>();for(DCDisplayPresetsListRecord record:records)if(record!=null&&record.state!=0)ids.add(record.pos);int[] result=new int[ids.size()];for(int i=0;i<result.length;i++)result[i]=ids.get(i);return result;}
        String[] mainNames(String supported){List<String> labels=new ArrayList<String>();for(int i:mainValues(supported))labels.add(MAIN_LABELS[i]);return labels.toArray(new String[labels.size()]);}
        int[] mainValues(String supported){Object setup=values.get(supported);if(setup==null)return new int[0];List<Integer> ids=new ArrayList<Integer>();for(int i=0;i<MAIN_FIELDS.length;i++)if(bit(setup,MAIN_FIELDS[i])!=0)ids.add(i);int[] result=new int[ids.size()];for(int i=0;i<result.length;i++)result[i]=ids.get(i);return result;}
        int mainSelected(String key){Object selection=values.get(key);for(int i=0;i<MAIN_FIELDS.length;i++)if(bit(selection,MAIN_FIELDS[i])!=0)return i;return -1;}
        public void updateHUDViewOptions(HUDViewOptions value,int valid){hud=open&&valid==1?value:null;}
        public void updateDCViewOptions(DCViewOptions value,int valid){dc=open&&valid==1?value:null;}
        public void updateHUDSystemOnOff(boolean value,int valid){accept("hudOn",value,valid);}
        public void updateHUDHeightAdjustment(byte value,int valid){accept("hudHeight",value,valid);}
        public void updateHUDBrightness(byte value,int valid){accept("hudBrightness",value,valid);}
        public void updateHUDRotationAdjustment(int value,int valid){accept("hudRotation",value,valid);}
        public void updateHUDColour(int design,int colour,int valid){accept("hudColour",new int[]{design,colour},valid);}
        public void updateHUDContent(HUDContent value,int valid){accept("hudContent",value==null?null:copy(value),valid);}
        public void updateHUDPresets(int active,int preselection,int valid){accept("hudPresets",new int[]{active,preselection},valid);}
        public void updateHUDCollectiveTopics(HUDCollectiveTopics value,int valid){accept("hudTopics",value==null?null:copy(value),valid);}
        public void updateHUDAutoSkinSwitch(boolean value,int valid){accept("hudAutoSkin",value,valid);}
        public void updateDCBrightness(int value,int valid){accept("dcBrightness",value,valid);}
        public void updateDCVolume(int value,int valid){accept("dcVolume",value,valid);}
        public void updateDCLEDConfiguration(boolean value,int valid){accept("dcLed",value,valid);}
        public void updateDCDisplayViewConfiguration(DCDisplayViewConfiguration value,int valid){accept("dcLayout",value==null?null:copy(value),valid);}
        public void updateDCActiveDisplayPreset(int value,int valid){accept("dcPreset",value,valid);}
        public void updateDCDisplayPresetsListUpdateInfo(CarArrayListUpdateInfo header,DCDisplayPresetsListRecord[] records,int valid){accept("dcPresetRecords",records==null?null:records.clone(),valid);}
        public void responseDCDisplayPresetsList(CarArrayListUpdateInfo header,DCDisplayPresetsListRecord[] records){if(open&&records!=null)values.put("dcPresetRecords",records.clone());}
        public void updateDCDisplay1MainSelection(DCMainItems value,int valid){accept("dcMain1",value==null?null:copy(value),valid);}
        public void updateDCDisplay2MainSelection(DCMainItems value,int valid){accept("dcMain2",value==null?null:copy(value),valid);}
        public void updateDCDisplay3MainSelection(DCMainItems value,int valid){accept("dcMain3",value==null?null:copy(value),valid);}
        public void updateDCDisplay1Setup(DCMainItems value,DCDisplayedAdditionalInfos shown,DCAdditionalInfo first,DCAdditionalInfo second,int valid){accept("dcSupported1",value==null?null:copy(value),valid);}
        public void updateDCDisplay2Setup(DCMainItems value,DCDisplayedAdditionalInfos shown,DCAdditionalInfo first,DCAdditionalInfo second,int valid){accept("dcSupported2",value==null?null:copy(value),valid);}
        public void updateDCDisplay3Setup(DCMainItems value,DCDisplayedAdditionalInfos shown,DCAdditionalInfo first,DCAdditionalInfo second,int valid){accept("dcSupported3",value==null?null:copy(value),valid);}
        public void updateDCAdditionalInstrumentSetup(DCAdditionalInstrument value,int valid){accept("dcInstrument",value==null?null:copy(value),valid);}
        public void updateDCAdditionalInstrument2Setup(DCAdditionalInstrument2 value,int valid){accept("dcInstrument2",value==null?null:copy(value),valid);}
    }
    private static final String[] MAIN_FIELDS={"weatherTemperature","roadSignNotification","tripScreen","tyrePressureControl","sportChrono","shiftAssist","gForce","performance","offroadAllWheel","efficiency","boost","hybrid","eConsumption","nightvision","nightvisionMap","info","carMain","eMobility","navigation","individual","audioMedia","telephone","powerMonitor","speedometer","trafficLightInfo"};
    private static final String[] MAIN_LABELS={"Weather / temperature","Road signs","Trip","Tyre pressure","Sport chrono","Shift assist","G-force","Performance","Offroad / AWD","Efficiency","Boost","Hybrid","Electric consumption","Night vision","Night vision map","Information","Vehicle","Electric mobility","Navigation","Individual","Audio / media","Telephone","Power monitor","Speedometer","Traffic lights"};
    private static String presetType(int type){return type==1?"individual":type==2?"classic":type==3?"driving profile":"type "+type;}
    private static int bit(Object object,String field){if(object==null)return 0;try{return object.getClass().getField(field).getBoolean(object)?1:0;}catch(ReflectiveOperationException absent){return 0;}}
    private static int integer(Object object,String field){try{return object.getClass().getField(field).getInt(object);}catch(ReflectiveOperationException failure){throw new IllegalStateException(failure);}}
    private static void set(Object object,String field,Object value){try{object.getClass().getField(field).set(object,value);}catch(ReflectiveOperationException failure){throw new IllegalStateException(failure);}}
    @SuppressWarnings("unchecked") private static <T>T copy(T source){try{Object out=source.getClass().getConstructor().newInstance();for(Field field:source.getClass().getFields())if(!Modifier.isStatic(field.getModifiers()))field.set(out,field.get(source));return (T)out;}catch(ReflectiveOperationException failure){throw new IllegalStateException(failure);}}
}
