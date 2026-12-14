package moi3.performance;

import java.io.*;
import java.nio.file.*;
import java.util.List;
import java.util.Properties;

/** Persistent presentation settings used only by HMI+ authored tile pages. */
final class TileThemeSettings {
    static final String[] DIAL_LABELS=labels();
    static final String[] DIAL_FACE_LABELS=DialFace.labels();
    static final String DEFAULT_THEME="hmi";
    static final String[] BACKGROUND_LABELS=TileBackgrounds.labels();
    /** Keep the existing stored colour IDs when appending choices. */
    static final String[] NEEDLE_LABELS={"Orange","Red","White","Blue","Cupra","Ambient"};
    static final int[] NEEDLE_COLORS={0xFFF76120,0xFFFF140A,0xFFFFFFFF,0xFF2E8BFF,0xFFB87333};
    static final int AMBIENT_NEEDLE=6;
    static final int DEFAULT_NEEDLE=2;
    static final int FILL_ARC=1;
    static final String[] POINTER_TYPE_LABELS={"Pointer","Fill arc"};
    static final String[] TICK_LABELS={"Standard","Fine","Minimal"};
    private static String dialId=DEFAULT_THEME;
    private static DialFace dialFace=DialFace.BLANK;
    private static int background=1;
    private static boolean showValues=true;
    private static boolean showMinMax=true;
    private static boolean hideTitles;
    private static boolean customNeedle;
    private static int needle,pointerType,ticks;
    private static final long DEFAULT_HIDDEN_PAGES=(1L<<9)|(1L<<VehicleReadings.RSI_REL_BOOST)
        |(1L<<VehicleReadings.RSI_ABS_BOOST)|(1L<<VehicleReadings.CAR_TORQUE);
    private static long revision, hiddenPages;
    private static boolean loaded;
    private TileThemeSettings(){}

    /** Index of the current theme among the loaded themes. */
    static synchronized int dial(){load();return ThemeRegistry.indexOf(dialId());}
    /** Current theme id; an id that is not loaded resolves to hmi without touching the stored choice. */
    static synchronized String dialId(){load();return ThemeRegistry.resolve(dialId);}
    static synchronized String theme(){return dialId();}
    static synchronized DialFace dialFace(){load();return dialFace;}
    static synchronized int background(){load();return background;}
    static synchronized long revision(){load();return revision;}
    static synchronized String dialLabel(){return ThemeRegistry.label(dialId());}
    static synchronized String backgroundLabel(){return TileBackgrounds.LABELS[background()];}
    static synchronized boolean showValues(){load();return showValues;}
    static synchronized boolean showMinMax(){load();return showMinMax;}
    static synchronized boolean hideTitles(){load();return hideTitles;}
    static synchronized long hiddenPages(){load();return hiddenPages;}
    static synchronized boolean pageVisible(int kind){load();return (hiddenPages & (1L << kind))==0;}
    static synchronized void togglePage(int kind){load();hiddenPages ^= 1L << kind;save();}
    static synchronized int needle(){load();return needle;}
    static synchronized int selectedNeedle(){load();return customNeedle?needle:0;}
    static synchronized int pointerType(){load();return pointerType;}
    static synchronized int ticks(){load();return ticks;}
    static synchronized String showValuesLabel(){return showValues()?"On":"Off";}
    static synchronized String needleLabel(){return NEEDLE_LABELS[needle()-1];}
    static synchronized String ticksLabel(){return TICK_LABELS[ticks()];}
    static synchronized void toggleValues(){load();showValues=!showValues;save();}
    static synchronized void nextNeedle(){load();needle=needle%NEEDLE_LABELS.length+1;customNeedle=true;save();}
    static synchronized void nextTicks(){load();ticks=(ticks+1)%TICK_LABELS.length;save();}
    static synchronized void nextDial(){load();dialId=ThemeRegistry.next(dialId());save();}
    static synchronized void nextBackground(){load();background=TileBackgrounds.idAt((TileBackgrounds.indexOf(background)+1)%BACKGROUND_LABELS.length);save();}
    /** Native selectors commit the selected value; opening or dismissing a dropdown never changes a preference. */
    static synchronized void setDial(int index){load();List<String> ids=ThemeRegistry.ids();if(index<0||index>=ids.size())return;String id=ids.get(index);if(!id.equals(dialId)){dialId=id;save();}}
    static synchronized void setDialFace(int index){
        load();
        DialFace[] faces=DialFace.values();
        if(index>=0&&index<faces.length&&dialFace!=faces[index]){dialFace=faces[index];save();}
    }
    static synchronized void setBackground(int value){load();if(TileBackgrounds.isAvailable(value)&&background!=value){background=value;save();}}
    static synchronized void setShowValues(boolean value){load();if(showValues!=value){showValues=value;save();}}
    static synchronized void setShowMinMax(boolean value){load();if(showMinMax!=value){showMinMax=value;save();}}
    static synchronized void setHideTitles(boolean value){load();if(hideTitles!=value){hideTitles=value;save();}}
    static synchronized void setNeedle(int value){load();if(value>=1&&value<=NEEDLE_LABELS.length&&(needle!=value||!customNeedle)){needle=value;customNeedle=true;save();}}
    static synchronized void setPointerType(int value){load();if(value>=0&&value<POINTER_TYPE_LABELS.length&&pointerType!=value){pointerType=value;save();}}
    static synchronized void setTicks(int value){load();if(value>=0&&value<TICK_LABELS.length&&ticks!=value){ticks=value;save();}}
    /** The stored choice is always an explicit, available background. */
    static synchronized int effectiveBackground(){load();return background;}

    private static Path file(){
        String explicit=System.getProperty("moi3.tile.theme.file","");
        if(!explicit.isEmpty())return Paths.get(explicit);
        if(Boolean.getBoolean("moi3.oncar"))return Paths.get("/vw/moi3-hmi-trial/tile-theme.properties");
        return Paths.get(System.getProperty("moi3.local.root","")+"/tmp/tile-theme.properties");
    }
    private static void load(){
        if(loaded)return;loaded=true;Properties p=new Properties();Path path=file();
        boolean existing=Files.isRegularFile(path);
        if(existing)try(InputStream in=Files.newInputStream(path)){p.load(in);}catch(IOException error){System.err.println("[TILE THEME] Read failed: "+error);}
        try{hiddenPages=Long.parseLong(p.getProperty("hiddenPages",existing?"0":Long.toString(DEFAULT_HIDDEN_PAGES)));}
        catch(NumberFormatException invalid){hiddenPages=0;}
        String id=p.getProperty("dialThemeId"),legacy=p.getProperty("dialTheme"),mapped;boolean migrate=false;
        if(id!=null){
            mapped=known(id);
            if(mapped==null)mapped=id;                       // unknown or not-loaded id: kept as stored, shown as hmi
            else migrate=!mapped.equals(id);
        }else if(legacy!=null){
            migrate=true;mapped=known(legacy);
            if(mapped==null){int index=parse(legacy,3);mapped=index==0?"hmi":"oem";}
        }else mapped=DEFAULT_THEME;
        id=mapped;
        dialId=id;background=parse(p.getProperty("backgroundTheme"),TileBackgrounds.LABELS.length);
        dialFace=DialFace.fromId(p.getProperty("dialFace"));
        if(!TileBackgrounds.isAvailable(background)){background=1;migrate=true;}
        showValues=!"false".equals(p.getProperty("showDialValues"));showMinMax=!"false".equals(p.getProperty("showGaugeMinMax"));needle=parse(p.getProperty("needleColor"),NEEDLE_LABELS.length+1);ticks=parse(p.getProperty("tickMode"),TICK_LABELS.length);
        pointerType=parse(p.getProperty("pointerType"),POINTER_TYPE_LABELS.length);
        hideTitles=Boolean.parseBoolean(p.getProperty("hideTileTitles"));
        customNeedle=needle>0;
        if(needle==0){needle=DEFAULT_NEEDLE;if("0".equals(p.getProperty("needleColor")))migrate=true;}
        if(migrate){write();System.err.println("[TILE THEME] Migrated dial theme to "+dialId);}
    }
    /** Maps current and legacy theme names onto current ids; null when the name is not a known legacy name. */
    private static String known(String name){
        if(name.equals("hmi-plus"))return "hmi";
        if(name.equals("performance")||name.equals("offroad"))return "oem";
        return name.equals("hmi")||name.equals("oem")||ThemeRegistry.has(name)?name:null;
    }
    private static String[] labels(){List<String> ids=ThemeRegistry.ids();String[] result=new String[ids.size()];for(int i=0;i<result.length;i++)result[i]=ThemeRegistry.label(ids.get(i));return result;}
    private static int parse(String value,int count){try{int result=Integer.parseInt(value);return result>=0&&result<count?result:0;}catch(RuntimeException invalid){return 0;}}
    private static void save(){revision++;write();}
    private static void write(){
        Path path=file(),parent=path.getParent();Properties p=new Properties();p.setProperty("schema","4");p.setProperty("dialThemeId",dialId);p.setProperty("backgroundTheme",String.valueOf(background));
        p.setProperty("showDialValues",String.valueOf(showValues));p.setProperty("tickMode",String.valueOf(ticks));
        if(customNeedle)p.setProperty("needleColor",String.valueOf(needle));
        p.setProperty("pointerType",String.valueOf(pointerType));
        p.setProperty("dialFace",dialFace.id);
        p.setProperty("showGaugeMinMax",String.valueOf(showMinMax));
        p.setProperty("hideTileTitles",Boolean.toString(hideTitles));
        p.setProperty("hiddenPages",Long.toString(hiddenPages));
        try{
            if(parent!=null)Files.createDirectories(parent);Path temporary=path.resolveSibling(path.getFileName()+".new");
            try(OutputStream out=Files.newOutputStream(temporary)){p.store(out,"HMI+ custom tile presentation");}
            try{Files.move(temporary,path,StandardCopyOption.REPLACE_EXISTING,StandardCopyOption.ATOMIC_MOVE);}catch(AtomicMoveNotSupportedException unsupported){Files.move(temporary,path,StandardCopyOption.REPLACE_EXISTING);}
        }catch(IOException error){System.err.println("[TILE THEME] Write failed: "+error);}
    }
}
