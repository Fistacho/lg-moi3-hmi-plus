package moi3.expert.catalogue;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import moi3.expert.Control;

/** Remaining ASL requests and RSI mutations, partitioned once into functional expert pages. */
public final class MissingControls {
    public static final String[] CATEGORIES={"charging","navrouting","map","traffic","guidance","assistance","climate","light","audio","display","connectivity","system","actions"};
    private static final Set<String> IMPLEMENTED=new HashSet<String>(Arrays.asList(
        "setDigitalSpeed","setOilTemperature","setCoolantTemperature","setCurrentConsumption","setAverageConsumption","setAverageSpeed","setTime","setDistance","setEcoLiveTips","setSignAssist",
        "setComingHome","setLeavingHome","setLightMediumResponse","setDaytimeRunningLight","setMotorwayBlinking","setRearLampAnimation","setTurnLightAnimation","setActiveOperationMode","setCharismaHybridSport","setESound",
        "setAutomaticLightRain","setDynamicLightBending","setAmbienceLightColor","setIntLightContourColor","setAmbienceLightMode","setActiveIlluminationProfile","setActiveColorScheme","setBrightness",
        "setGoodbyeSoundActivityState","setTouchScreenFeedbackState","setSensorButtonFeedbackState","setSpaceGestureFeedbackState","setEasyEntryExitDriver","setEasyEntryExitPassenger",
        "setMirrorFolding","setMirrorLowering","setMirrorSyncAdjust","setRainSensor","setRearWiping","setAutomaticLocking","setAutomaticUnlocking","setRainProtectionSystem","setCurrentProfile","setSoundparameterValue",
        "rsiSetRouteColor","rsiSetFontSizes","rsiSetCameraTransition","rsiSetLayersToRenderer","rsiSetTiltAndOrientationModeToCamera"));
    private static List<Entry> all;

    public static synchronized List<Control> controls(String category){
        if(all==null)all=load();
        List<Control> result=new ArrayList<Control>();
        for(Entry entry:all)if(entry.category.equals(category))result.add(entry);
        return result;
    }
    public static synchronized List<Control> all(){if(all==null)all=load();return new ArrayList<Control>(all);}

    private static List<Entry> load(){
        List<Entry> result=new ArrayList<Entry>();load(result,"/moi3/expert/asl-setters.tsv","ASL");load(result,"/moi3/expert/rsi-mutations.tsv","RSI");
        Collections.sort(result,(a,b)->a.sortKey.compareTo(b.sortKey));return Collections.unmodifiableList(result);
    }
    private static void load(List<Entry> result,String resource,String expected){
        InputStream stream=MissingControls.class.getResourceAsStream(resource);if(stream==null)throw new IllegalStateException("Missing "+resource);
        try(BufferedReader reader=new BufferedReader(new InputStreamReader(stream,StandardCharsets.UTF_8))){String line;while((line=reader.readLine())!=null){
            String[] f=line.split("\\t",-1);if(f.length>=6&&expected.equals(f[1])&&!IMPLEMENTED.contains(f[4]))result.add(new Entry(result.size(),f[1],f[2],f[3],f[4],f[5]));
        }}catch(IOException failure){throw new IllegalStateException("Cannot read "+resource,failure);}
    }
    private static String category(String domain,String owner,String method){
        String text=(domain+" "+owner+" "+method).toLowerCase(Locale.ROOT);
        if(any(text,"charging","etimer","etrak","energy","powerhandling"))return "charging";
        if(any(text,"maprenderer","camera","viewport","carsor"))return "map";
        if(any(text,"traffic","vics","congestion","incident"))return "traffic";
        if(any(text,"guidance","places","tripview","destination","location","search"))return "guidance";
        if(any(text,"navigation","navdata","routing","route"))return "navrouting";
        if(any(text,"carfas","assist","parking","brake","maneuver"))return "assistance";
        if(any(text,"climate","aircon","heater","ventilation"))return "climate";
        if(any(text,"light","ambience","lamp"))return "light";
        if(any(text,"sound","audio","haptic","shaker","volume","balance","fader"))return "audio";
        if(any(text,"display","offroad","kombi","mfa","hud","cockpit","backlight"))return "display";
        if(any(text,"phone","bluetooth","connectivity","smartphone","microphone","media"))return "connectivity";
        if(any(text,"system","setup","privacy","user","lsc","controlcenter","language","unit","time"))return "system";
        return "actions";
    }
    private static boolean any(String text,String... needles){for(String needle:needles)if(text.contains(needle))return true;return false;}
    private static final class Entry implements Control{
        final String id,label,status,category,sortKey;
        Entry(int index,String layer,String domain,String owner,String method,String descriptor){category=category(domain,owner,method);id="catalogue."+category+"."+layer.toLowerCase(Locale.ROOT)+"."+index;String simple=owner.substring(owner.lastIndexOf('.')+1);label=layer+" | "+simple+"."+method;status=owner+"."+method+descriptor+" | Catalogued contract; no dedicated argument/readback adapter";sortKey=category+"\u0000"+layer+"\u0000"+owner.toLowerCase(Locale.ROOT)+"\u0000"+method.toLowerCase(Locale.ROOT)+"\u0000"+descriptor;}
        public String id(){return id;}public String label(){return label;}public String[] options(){return new String[]{"Contract inventory"};}public int selected(){return -1;}public boolean available(){return false;}public String status(){return status;}public void select(int index){throw new IllegalStateException("No dedicated adapter for this contract");}
    }
}
