package moi3.performance;

import java.util.HashMap;
import java.util.Map;

import static org.dsi.ifc.cardrivingcharacteristics.DSICarDrivingCharacteristics.*;

/** Builds dial geometry from the current theme file plus the user options of the settings screen. */
final class DialStyles {
    private static volatile int contourRgb=-1;

    private DialStyles(){}

    /** Changes whenever the saved theme or options change. */
    static long revision(){return TileThemeSettings.revision();}

    static void refreshAmbientColor(){
        if(TileThemeSettings.needle()!=TileThemeSettings.AMBIENT_NEEDLE){
            AmbientContourColor.stop();
            contourRgb=-1;
            return;
        }
        int readback=AmbientContourColor.read();
        if(readback>=0)contourRgb=readback;
    }

    static int indicatorColor(int needle){
        if(needle==0)return 0;
        if(needle==TileThemeSettings.DRIVE_PROFILE_NEEDLE)return driveProfileColor();
        if(needle==TileThemeSettings.AMBIENT_NEEDLE){
            int rgb=contourRgb;
            if(rgb>=0)return 0xff000000|rgb;
            needle=TileThemeSettings.DEFAULT_NEEDLE;
        }
        return TileThemeSettings.NEEDLE_COLORS[needle-1];
    }

    private static int driveProfileColor(){
        switch(DrivingProfileBackend.activeFactoryProfile()){
            case CHARISMAPROFILES_DYNAMIC:return TileThemeSettings.NEEDLE_COLORS[0];
            case CHARISMAPROFILES_SPORT_RACE:
            case CHARISMAPROFILES_RACETRACK:return TileThemeSettings.NEEDLE_COLORS[1];
            case CHARISMAPROFILES_INDIVIDUAL:return 0xFFA855F7;
            case CHARISMAPROFILES_OFFROAD_ALLROAD:
            case CHARISMAPROFILES_OFFROADLEVEL2:
            case CHARISMAPROFILES_OFFROADLEVEL3:
            case CHARISMAPROFILES_OFFROADLEVEL4:
            case CHARISMAPROFILES_OFFROADLEVEL5:
            case CHARISMAPROFILES_OFFROADLEVEL6:return 0xFFFFD400;
            default:return TileThemeSettings.NEEDLE_COLORS[2];
        }
    }

    /** The current style: theme file values with the settings-screen options on top. */
    static ThemeStyle style(){
        return style(null);
    }

    static ThemeStyle style(String gauge){
        ThemeStyle base=ThemeRegistry.style(TileThemeSettings.theme());
        return override(base,gauge,TileThemeSettings.needle(),TileThemeSettings.ticks());
    }

    static ThemeStyle override(ThemeStyle base,String gauge,int needle,int ticks){
        if(base==null)return null;
        Map<String,String> extra=new HashMap<String,String>();
        if(needle>0){
            String color=String.format("#%08X",indicatorColor(needle));
            for(String key:new String[]{"needle.color","bar.color","ring.bar.color","steering.bar.color","steering.tyre.bar.color","north.marker.color","ring.tick.north.color","letter.north.color","gmeter.color"})extra.put(key,color);
        }
        String cls=gauge==null?"scalar":VectorDial.classOf(gauge);
        if(ticks==1){
            int count=Math.max(1,base.integer(gauge,cls,"tick.count",32)),every=Math.max(1,base.integer(gauge,cls,"tick.major.every",8));
            extra.put("tick.count",String.valueOf(count*2));extra.put("tick.major.every",String.valueOf(every*2));
            extra.put("tick.step",String.valueOf(Math.max(1,base.num(gauge,cls,"tick.step",cls.equals("compass")?45:10)/2)));
            extra.put("ring.tick.step",String.valueOf(Math.max(1,base.num(gauge,cls,"ring.tick.step",15)/2)));
            extra.put("steering.tick.step",String.valueOf(base.num(gauge,cls,"steering.tick.step",9)/2));
            extra.put("steering.tick.span",String.valueOf(base.integer(gauge,cls,"steering.tick.span",6)*2));
        }
        else if(ticks==2){extra.put("tick.minor.width","0");extra.put("tick.inner.width","0");extra.put("ring.tick.minor.width","0");}
        return extra.isEmpty()?base:base.withOverrides(extra);
    }

    /** Geometry of one gauge at the given pixel size; null when no theme is loaded. */
    static VectorDial dial(String gauge,int size){
        return dial(gauge,size,DialFace.BLANK);
    }

    static VectorDial dial(String gauge,int size,DialFace face){
        ThemeStyle style=style(gauge);
        return style==null?null:new VectorDial(style,gauge,size,face.replacesOuterRim(),face.insetRim,face.fillColor);
    }

    /** Downward correction of the scale-number text, in pixels: the label font draws high inside its box. */
    static float labelDy(String gauge,int size){
        ThemeStyle style=style();
        if(style==null)return 0f;
        String cls=VectorDial.classOf(gauge);
        return (float)(size*style.num(gauge,cls,"label.dy",24)/style.num(gauge,cls,"design.size",244));
    }

    /** Horizontal scale-number distance from the dial centre in pixels. The numbers sit on an ellipse: wide ones ("130") clear the rim at the sides while the top one stays under the title. */
    static float labelRadiusX(String gauge,int size){
        ThemeStyle style=style();
        if(style==null)return size*0.5f;
        String cls=VectorDial.classOf(gauge);
        double radius=style.num(gauge,cls,"label.radius",127);
        return (float)(size*style.num(gauge,cls,"label.radius.x",radius)/style.num(gauge,cls,"design.size",244));
    }

    /** Vertical scale-number distance from the dial centre in pixels (the labels sit outside the ring in the HMI+ theme). */
    static float labelRadius(String gauge,int size){
        ThemeStyle style=style();
        if(style==null)return size*0.5f;
        String cls=VectorDial.classOf(gauge);
        return (float)(size*style.num(gauge,cls,"label.radius",127)/style.num(gauge,cls,"design.size",244));
    }
}
