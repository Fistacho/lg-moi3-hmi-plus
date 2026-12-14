package moi3.expert.ambience;

import de.vw.mib.asl.clientapi.*;
import de.vw.mib.asl.clientapi.car.ambiencelight.*;
import de.vw.mib.asl.clientapi.car.ambiencelight.colorscheme.*;
import de.vw.mib.list.*;
import moi3.expert.*;
import java.util.*;

/** Uses the same client API and brightness collection as the factory ambience pages. */
public final class AmbienceControls {
    static CarAmbienceLightAPI api;
    static IntLightColorSchemeAPI schemes;
    static HMIListView brightness;
    static boolean active;
    static final List<Control> rows=new ArrayList<>();
    static final String[] AREAS={"","Roof front","Roof rear","Footwell front","Footwell rear","Footwell front and rear","Cockpit","Doors front and rear","Doors and front footwell","Rear footwell (without doors)","All areas synchronized","Standard set","Sunroof","Contour","Roof front and rear","Centre console","Rear","Surface","Line"};
    static {
        rows.add(new RGB(false));rows.add(new RGB(true));rows.add(new Palette(false));rows.add(new Palette(true));rows.add(new Mode());
        rows.add(new Scheme());rows.add(new Profile());
        for(int i=1;i<AREAS.length;i++)rows.add(new Area(i));
    }
    public static List<Control> controls(){active=true;tick();return Collections.unmodifiableList(rows);}
    public static void tick(){
        if(!active)return;
        try{
            ASLClientAPIRegistry registry=(ASLClientAPIRegistry)ExpertScreens.service(ASLClientAPIRegistry.class.getName());
            CarAmbienceLightAPI next=registry==null?null:registry.getAPI(CarAmbienceLightAPI.class,0);
            if(next==null||next.getAPIState()!=1)next=null;
            if(next!=api){release();api=next;}
            schemes=registry==null?null:registry.getAPI(IntLightColorSchemeAPI.class,0);
            if(api!=null&&brightness==null)brightness=api.lists().brightnessCollection().createListFullView(new HMIListObserverAdapter(){},0);
        }catch(RuntimeException failure){release();api=null;schemes=null;}
    }
    static void release(){if(brightness!=null){brightness.releaseView();brightness=null;}for(Control c:rows)((Base)c).result="";}
    public static void close(){active=false;release();api=null;schemes=null;}
    static boolean yes(FunctionState state){return state!=null&&state.getExist()&&state.getAvailable();}
    static CarAmbienceLightAPI.Attributes attrs(){return api==null?null:api.attributes();}
    static boolean connected(){return api!=null&&api.getAPIState()==1;}
    static abstract class Base implements Control {
        String result="";
        public String status(){return !connected()?"Lighting API disconnected":!available()?"Not advertised or currently restricted":result.isEmpty()?"Vehicle readback; changes require Send request":result;}
        CarAmbienceLightAPI.Response response(){result="Request sent; waiting for vehicle readback";return new CarAmbienceLightAPI.Response.Adapter(){public void request_finished(int code){result="Response "+code+"; current value comes from vehicle readback";}};}
        void guard(){if(!available())throw new IllegalStateException("Lighting control unavailable");}
    }
    static class RGB extends Base implements RgbControl {
        final boolean contour;
        RGB(boolean contour){this.contour=contour;}
        public String id(){return "ambience."+(contour?"contour":"ambient")+".rgb";}
        public String label(){return (contour?"Contour":"Ambient")+" RGB colour";}
        public String[] options(){int c=color();return c<0?new String[0]:new String[]{String.format("#%06X",c)};}
        public int selected(){return color()<0?-1:0;}
        public boolean available(){try{CarAmbienceLightAPI.Attributes a=attrs();return connected()&&(contour?a.isContourColorFunctionStateValid()&&yes(a.getContourColorFunctionState()):a.isAmbienceColorFunctionStateValid()&&yes(a.getAmbienceColorFunctionState()));}catch(RuntimeException e){return false;}}
        public int color(){try{CarAmbienceLightAPI.Attributes a=attrs();if(!connected())return -1;boolean valid=contour?a.isRGBColorListContourValid()&&a.isRGBColorListContourIndexValid():a.isRGBColorListValid()&&a.isRGBColorListIndexValid();if(!valid)return -1;ASLClientAPI.IntList list=contour?a.getRGBColorListContour():a.getRGBColorList();int at=contour?a.getRGBColorListContourIndex():a.getRGBColorListIndex();return list!=null&&at>=0&&at<list.size()?list.get(at)&0xffffff:-1;}catch(RuntimeException e){return -1;}}
        public void sendColor(int rgb){guard();if(rgb<0||rgb>0xffffff)throw new IllegalArgumentException("RGB outside 0x000000..0xFFFFFF");if(contour)api.requests().setIntLightContourColor(response(),rgb);else api.requests().setAmbienceLightColor(response(),rgb);}
        public void select(int index){throw new IllegalArgumentException("Use the RGB editor");}
    }
    static class Palette extends RGB {
        Palette(boolean contour){super(contour);}
        public String id(){return "ambience."+(contour?"contour":"ambient")+".palette";}
        public String label(){return (contour?"Contour":"Ambient")+" advertised palette";}
        int[] colors(){try{if(!connected())return new int[0];CarAmbienceLightAPI.Attributes a=attrs();if(!(contour?a.isRGBColorListContourValid():a.isRGBColorListValid()))return new int[0];return (contour?a.getRGBColorListContour():a.getRGBColorList()).toArray();}catch(RuntimeException e){return new int[0];}}
        public String[] options(){int[] values=colors();String[] labels=new String[values.length];for(int i=0;i<labels.length;i++)labels[i]=(i+1)+"  "+String.format("#%06X",values[i]&0xffffff);return labels;}
        public int selected(){try{CarAmbienceLightAPI.Attributes a=attrs();return connected()&&(contour?a.isRGBColorListContourIndexValid():a.isRGBColorListIndexValid())?(contour?a.getRGBColorListContourIndex():a.getRGBColorListIndex()):-1;}catch(RuntimeException e){return -1;}}
        public boolean available(){return super.available()&&colors().length>0;}
        public void select(int index){int[] values=colors();if(index<0||index>=values.length)throw new IllegalArgumentException("Palette index");sendColor(values[index]&0xffffff);}
    }
    static final class Mode extends Base {
        public String id(){return "ambience.mode";}public String label(){return "Lighting mode";}
        public String[] options(){return new String[]{"Off","Manual","Auto"};}
        public int selected(){return connected()&&attrs().isAmbienceLightModeValid()?attrs().getAmbienceLightMode():-1;}
        public boolean available(){try{return connected()&&attrs().isLightModeFunctionStateValid()&&yes(attrs().getLightModeFunctionState());}catch(RuntimeException e){return false;}}
        public void select(int index){guard();if(index<0||index>2)throw new IllegalArgumentException("Mode");if(index==2&&(!attrs().isAutoModeFunctionStateValid()||!yes(attrs().getAutoModeFunctionState())))throw new IllegalStateException("Auto mode unavailable");api.requests().setAmbienceLightMode(response(),index);}
    }
    static final class Profile extends Base {
        public String id(){return "ambience.profile";}public String label(){return "Advertised lighting profile";}
        int[] ids(){try{if(!connected()||!attrs().isIlluminationProfileConfigurationsValid())return new int[0];List<Integer> ids=new ArrayList<>();for(IlluminationProfileConfiguration p:attrs().getIlluminationProfileConfigurations())if(p.getIsExistent()&&p.getIsAvailable())ids.add(p.getIlluminationProfileId());int[] result=new int[ids.size()];for(int i=0;i<result.length;i++)result[i]=ids.get(i);return result;}catch(RuntimeException e){return new int[0];}}
        public String[] options(){int[] ids=ids();String[] labels=new String[ids.length];for(int i=0;i<ids.length;i++)labels[i]="Profile "+ids[i];return labels;}
        public int selected(){if(!connected()||!attrs().isActiveIlluminationProfileValid())return -1;int[] ids=ids();for(int i=0;i<ids.length;i++)if(ids[i]==attrs().getActiveIlluminationProfile())return i;return -1;}
        public boolean available(){return connected()&&ids().length>0;}
        public void select(int index){guard();int[] ids=ids();if(index<0||index>=ids.length)throw new IllegalArgumentException("Profile index");api.requests().setActiveIlluminationProfile(response(),ids[index]);}
    }
    static final class Scheme extends Base {
        public String id(){return "ambience.scheme";}public String label(){return "Advertised colour scheme";}
        boolean connectedScheme(){return schemes!=null&&schemes.getAPIState()==1;}
        int[] ids(){try{if(!connectedScheme()||!schemes.attributes().isColorSchemesValid())return new int[0];ColorSchemes colors=schemes.attributes().getColorSchemes();List<Integer> ids=new ArrayList<>();for(int i=1;i<=8;i++)if(Boolean.TRUE.equals(ColorSchemes.class.getMethod("isScheme"+i+"Set").invoke(colors))){ColorScheme c=(ColorScheme)ColorSchemes.class.getMethod("getScheme"+i).invoke(colors);if(c!=null&&(c.getMemberTop()!=0||c.getMemberUpperMiddle()!=0||c.getMemberMiddle()!=0||c.getMemberLowerMiddle()!=0||c.getMemberBottom()!=0))ids.add(i-1);}int[] result=new int[ids.size()];for(int i=0;i<result.length;i++)result[i]=ids.get(i);return result;}catch(Exception e){return new int[0];}}
        public String[] options(){int[] ids=ids();String[] labels=new String[ids.length];for(int i=0;i<ids.length;i++)labels[i]="Scheme "+(ids[i]+1);return labels;}
        public int selected(){if(!connectedScheme()||!schemes.attributes().isActiveColorSchemeValid())return -1;int[] ids=ids();for(int i=0;i<ids.length;i++)if(ids[i]==schemes.attributes().getActiveColorScheme())return i;return -1;}
        public boolean available(){try{return connectedScheme()&&schemes.attributes().isColorSchemeControlFunctionStateValid()&&yes(schemes.attributes().getColorSchemeControlFunctionState())&&ids().length>0;}catch(RuntimeException e){return false;}}
        public String status(){return !connectedScheme()?"Colour scheme API disconnected":!available()?"No available colour scheme advertised":result.isEmpty()?"Select an existing vehicle colour scheme":result;}
        public void select(int index){guard();int[] ids=ids();if(index<0||index>=ids.length)throw new IllegalArgumentException("Scheme index");result="Request sent; waiting for vehicle readback";schemes.requests().setActiveColorScheme(new IntLightColorSchemeAPI.Response.Adapter(){public void request_finished(int code){result="Response "+code+"; current scheme comes from vehicle readback";}},ids[index]);}
    }
    static final class Area extends Base implements RangeControl {
        final int area;Area(int area){this.area=area;}
        public String id(){return "ambience.brightness."+area;}public String label(){return AREAS[area]+" brightness";}
        Brightness current(){try{if(!connected()||brightness==null)return null;for(int i=0;i<brightness.getListSize();i++){Brightness b=(Brightness)brightness.getItem(i);if(b!=null&&b.getId()==area&&b.isValueSet())return b;}}catch(RuntimeException ignored){}return null;}
        public String[] options(){String[] values=new String[101];for(int i=0;i<values.length;i++)values[i]=i+"%";return values;}
        public int selected(){Brightness b=current();return b==null||b.getValue()<0||b.getValue()>100?-1:b.getValue();}
        public boolean available(){try{Brightness b=current();FunctionState.List states=attrs()==null?null:attrs().getAmbienceAreaFunctionStates();return connected()&&b!=null&&!b.getIsRestricted()&&attrs().isAmbienceAreaFunctionStatesValid()&&states!=null&&area<states.size()&&yes(states.get(area));}catch(RuntimeException e){return false;}}
        public void select(int value){guard();if(value<0||value>100)throw new IllegalArgumentException("Brightness outside 0..100");api.requests().setBrightness(response(),area,value);}
    }
}
