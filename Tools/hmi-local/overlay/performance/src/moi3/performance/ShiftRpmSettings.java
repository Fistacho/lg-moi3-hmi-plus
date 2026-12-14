package moi3.performance;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.util.Arrays;
import java.util.Properties;

/** Live shift thresholds edited by the HMI+ sliders, with the old calibration file as storage. */
final class ShiftRpmSettings {
    static final int YELLOW=11, RED=12, HEADING=13;
    private static final int OFF=-1, MAX_RPM=12000, STEP=50, DEFAULT_HYSTERESIS=100;
    private static final String YELLOW_KEY="yellowRpm", RED_KEY="shiftCueRpm", HYSTERESIS_KEY="downwardHysteresisRpm";
    private static Calibration current;
    private static Properties stored;

    static final class Calibration {
        final int yellowRpm,redRpm,downwardHysteresisRpm;

        private Calibration(int yellow,int red,int hysteresis) {
            yellowRpm=yellow;
            redRpm=red;
            downwardHysteresisRpm=hysteresis;
        }
    }

    private ShiftRpmSettings(){}

    static int[] appendRows(int[] rows){
        int[] result=Arrays.copyOf(rows,rows.length+3);
        result[rows.length]=HEADING;
        result[rows.length+1]=YELLOW;
        result[rows.length+2]=RED;
        return result;
    }

    static boolean owns(int kind){return kind==YELLOW||kind==RED;}
    static int count(){return MAX_RPM+2;}

    static String label(int kind){
        return TileText.text(kind==HEADING?"tile.page.shiftLight":kind==YELLOW?"tiles.shiftYellowRpm":"tiles.shiftRedRpm");
    }

    static synchronized Calibration calibration(){
        if(current==null){
            stored=new Properties();
            try{
                Path path=settingsFile();
                if(Files.isRegularFile(path))try(InputStream input=Files.newInputStream(path)){stored.load(input);}
            }catch(IOException|IllegalArgumentException|SecurityException failure){
                stored.clear();
                System.err.println("[SHIFT LIGHT] Calibration unavailable: "+failure.getMessage());
            }
            current=parse(stored);
        }
        return current;
    }

    static synchronized boolean reset(){
        try{Files.deleteIfExists(settingsFile());}
        catch(IOException|SecurityException failure){
            System.err.println("[SHIFT LIGHT] Reset failed: "+failure);
            return false;
        }
        stored=new Properties();
        current=parse(stored);
        return true;
    }

    static Calibration parse(Properties properties){
        int red=number(properties,RED_KEY,OFF);
        if(red<=0)red=OFF;
        int yellow=number(properties,YELLOW_KEY,OFF);
        if(!properties.containsKey(YELLOW_KEY)&&red>0){
            int legacyOffset=number(properties,"yellowOffsetRpm",700);
            if(legacyOffset>0&&legacyOffset<=red)yellow=red-legacyOffset;
        }
        if(yellow<0||red>0&&yellow>=red)yellow=OFF;
        int hysteresis=number(properties,HYSTERESIS_KEY,DEFAULT_HYSTERESIS);
        return new Calibration(yellow,red,hysteresis<0?DEFAULT_HYSTERESIS:hysteresis);
    }

    static synchronized int selected(int kind){return sliderValue(rpm(calibration(),kind));}

    static synchronized String option(int kind,int index){
        Calibration settings=calibration();
        int value=index==sliderValue(rpm(settings,kind))?rpm(settings,kind):adjusted(settings,kind,index);
        return value<0?TileText.text("common.off"):value+" rpm";
    }

    static synchronized int adjacent(int kind,int direction){
        Calibration settings=calibration();
        int currentRpm=rpm(settings,kind),next;
        if(direction<0)next=currentRpm<=STEP?OFF:((Math.min(currentRpm,MAX_RPM)-1)/STEP)*STEP;
        else next=currentRpm>=MAX_RPM?currentRpm:(Math.max(0,currentRpm)/STEP+1)*STEP;
        return sliderValue(allowed(settings,kind,next));
    }

    static synchronized void select(int kind,int index){
        Calibration old=calibration();
        if(!owns(kind)||index<0||index>=count()||index==sliderValue(rpm(old,kind)))return;
        int value=adjusted(old,kind,index);
        if(value==rpm(old,kind))return;
        Calibration next=new Calibration(kind==YELLOW?value:old.yellowRpm,kind==RED?value:old.redRpm,old.downwardHysteresisRpm);
        Properties modified=new Properties();
        modified.putAll(stored);
        modified.setProperty(YELLOW_KEY,Integer.toString(next.yellowRpm));
        modified.setProperty(RED_KEY,Integer.toString(next.redRpm));
        try{
            save(modified);
            stored=modified;
            current=next;
        }catch(IOException|IllegalArgumentException|SecurityException failure){
            System.err.println("[SHIFT LIGHT] Calibration save failed: "+failure.getMessage());
        }
    }

    private static int adjusted(Calibration settings,int kind,int index){
        int value=index==0?OFF:((index-1+STEP/2)/STEP)*STEP;
        return allowed(settings,kind,value);
    }

    private static int allowed(Calibration settings,int kind,int value){
        if(value<0)return OFF;
        if(kind==YELLOW)return settings.redRpm>0?Math.min(value,settings.redRpm-1):value;
        if(settings.yellowRpm>=MAX_RPM)return settings.redRpm;
        return Math.max(value,Math.max(1,settings.yellowRpm+1));
    }

    private static int sliderValue(int rpm){return rpm<0?0:Math.min(rpm,MAX_RPM)+1;}
    private static int rpm(Calibration settings,int kind){return kind==YELLOW?settings.yellowRpm:settings.redRpm;}

    private static int number(Properties properties,String key,int fallback){
        String value=properties.getProperty(key);
        if(value==null)return fallback;
        try{return Integer.parseInt(value.trim());}catch(NumberFormatException invalid){return fallback;}
    }

    private static Path settingsFile(){
        String explicit=System.getProperty("moi3.shiftlight.settings.file","");
        if(!explicit.isEmpty())return Paths.get(explicit);
        if(Boolean.getBoolean("moi3.oncar"))return Paths.get("/vw/moi3-hmi-trial/shift-light.properties");
        return Paths.get(System.getProperty("moi3.local.root","")+"/tmp/shift-light.properties");
    }

    private static void save(Properties properties)throws IOException{
        Path target=settingsFile().toAbsolutePath(),parent=target.getParent();
        Files.createDirectories(parent);
        Path temp=Files.createTempFile(parent,".shift-light-",".properties");
        try{
            try(OutputStream output=Files.newOutputStream(temp)){properties.store(output,"HMI+ Shift light");}
            try{Files.move(temp,target,StandardCopyOption.REPLACE_EXISTING,StandardCopyOption.ATOMIC_MOVE);}
            catch(AtomicMoveNotSupportedException unsupported){Files.move(temp,target,StandardCopyOption.REPLACE_EXISTING);}
        }finally{Files.deleteIfExists(temp);}
    }
}
