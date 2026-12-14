package moi3.performance;

import de.vw.mib.widgets.models.*;
import de.vw.mib.widgets.params.*;
import java.lang.reflect.*;
import java.lang.ref.WeakReference;

/** Copies the actual initialized Driving data text styles, including skin overrides. */
final class FactoryTextStyles {
    private static WeakReference<TextAreaModel> header=new WeakReference<TextAreaModel>(null);
    final TextAreaModel title,value,unit;
    final int left,titleY,titleHeight,unitBaseline;
    FactoryTextStyles(TextAreaModel title,TextAreaModel value,TextAreaModel unit) {
        this.title=title;this.value=value;this.unit=unit;
        left=title.get_x();
        titleY=title.get_y();titleHeight=title.get_height();
        unitBaseline=Math.max(-8,Math.min(24,unit.get_y()-value.get_y()));
    }
    static FactoryTextStyles find(WidgetModel root) {
        // Keep clone templates in this hosted view; neighboring apps may unload.
        // Their live header style is applied through the weak frame reference.
        TextAreaModel title=find(root,"TextArea_Board_Computer_Tile_Title");
        TextAreaModel value=find(root,"TextArea_Board_Computer_Tile_Consumption_PrimaryValue");
        TextAreaModel unit=find(root,"TextArea_Board_Computer_Tile_Consumption_PrimaryUnit");
        return title==null||value==null||unit==null?null:new FactoryTextStyles(title,value,unit);
    }
    static void beginFrame(){header.clear();}
    static void observeHeader(WidgetModel root) {
        TextAreaModel candidate=find(root,"TextArea_AmbientLight_Title");
        if(candidate!=null&&candidate.get_font()!=null)header=new WeakReference<TextAreaModel>(candidate);
    }
    private static final java.util.HashSet<String> logged=new java.util.HashSet<String>();
    private static String lastSource="";
    static boolean usable(TextAreaModel model) {
        return hasStyle(model)&&model.get_height()>0;
    }
    private static boolean hasStyle(TextAreaModel model) {
        try {
            if(model==null||model.get_font()==null||model.get_font().getSize()<=0)return false;
            de.vw.mib.graphics.Color colour=model.get_colorForeground();
            return colour!=null&&colour.getCurrentColor()!=null&&!colour.getCurrentColor().isFullyTransparent();
        }catch(RuntimeException unavailable){return false;}
    }
    static String describe(TextAreaModel model) {
        try {
            return "font="+(model.get_font()==null?"null":model.get_font().getSize()+"/"+model.get_font().getStyle())
                +" colour="+(model.get_colorForeground()==null||model.get_colorForeground().getCurrentColor()==null?"null":Integer.toHexString(model.get_colorForeground().getCurrentColor().getRGBA()))
                +" x="+model.get_x()+" y="+model.get_y()+" w="+model.get_width()+" h="+model.get_height()+" text="+model.get_text();
        }catch(RuntimeException unavailable){return "unavailable "+unavailable;}
    }
    /** Bounded diagnostic: each distinct line is written once (at most 64 lines). */
    static void log(String line) {
        synchronized(logged){if(logged.size()<64&&logged.add(line))System.err.println("[PERFORMANCE] "+line);}
    }
    static void syncHeader(TextAreaModel target) {syncHeader(target,null);}
    /** Follows the live native header when it is usable; otherwise keeps the clone template style and guarantees a visible fallback. */
    static void syncHeader(TextAreaModel target,TextAreaModel template) {
        // Authored factory-hosted pages have their own pinned header recipe.
        // A neighboring Ambient-light view must not replace its typography.
        // The native layout measures the title later. The template font is already available.
        if(hasStyle(template)){
            boolean missing=!hasStyle(target);
            if(missing||!target.get_font().equals(template.get_font())||target.get_baselineOffset()!=template.get_baselineOffset())apply(template,target);
            if(template.get_height()>0&&(missing||target.get_height()<=0))target.set_height(template.get_height());
            target.set_y(template.get_y());return;
        }
        TextAreaModel source=header.get();
        if(source!=null&&usable(source)) {
            if(!lastSource.equals("captured")){lastSource="captured";log("title style source=captured "+describe(source));}
            if(!target.get_font().equals(source.get_font())||target.get_baselineOffset()!=source.get_baselineOffset())apply(source,target);
            target.set_height(source.get_height());target.set_y(source.get_y());
        }else if(!usable(target)) {
            if(!lastSource.equals("fallback")){lastSource="fallback";log("title style source=fallback (header "+(source==null?"not observed":"unusable "+describe(source))+") target "+describe(target));}
            int size=template!=null&&template.get_font()!=null&&template.get_font().getSize()>0?template.get_font().getSize():FALLBACK_SIZE;
            target.set_font(new de.vw.mib.graphics.font.FontAttribs(FALLBACK_FONT,size,0));
            target.set_colorForeground(de.vw.mib.graphics.Color.WHITE);
            if(target.get_height()<=0)target.set_height(template!=null&&template.get_height()>0?template.get_height():FALLBACK_HEIGHT);
        }else if(!lastSource.equals("template")) {
            lastSource="template";log("title style source=template (header "+(source==null?"not observed":"unusable "+describe(source))+") "+describe(target));
        }
    }
    static final String FALLBACK_FONT="SeatBcn-Web-Regular.ttf";
    static final int FALLBACK_SIZE=36,FALLBACK_HEIGHT=60;
    static void apply(TextAreaModel source,TextAreaModel target) {
        TextAreaParams params=copy(source);
        for(Field field:AbstractTextParams.class.getFields()) {
            if(Modifier.isStatic(field.getModifiers())||field.getDeclaringClass()!=AbstractTextParams.class||field.getName().equals("text"))continue;
            set(field,params,target);
        }
        for(String name:new String[]{"alignmentVertical","lineBreakMode","shorten","shadowAlpha","shadowBlurRadius",
                "shadowColor","shadowDistance","shadowEnabled","shadowInclinationX","shadowInclinationY",
                "shadowOffsetX","shadowOffsetY","shadowSize"})try {set(TextAreaParams.class.getField(name),params,target);}
                catch(NoSuchFieldException impossible){throw new IllegalStateException(impossible);}
    }
    private static void set(Field field,TextAreaParams params,TextAreaModel target) {
        try {
            Method setter=target.getClass().getMethod("set_"+field.getName(),field.getType());setter.setAccessible(true);
            setter.invoke(target,field.get(params));
        }catch(ReflectiveOperationException error){throw new IllegalStateException("Cannot apply factory style "+field.getName(),error);}
    }
    private static TextAreaModel find(WidgetModel root,String name) {
        if(root instanceof TextAreaModel&&name.equals(root.get_name()))return (TextAreaModel)root;
        if(root instanceof ContainerModel)for(WidgetModel child:((ContainerModel)root).getChildren()) {
            TextAreaModel found=find(child,name);if(found!=null)return found;
        }
        return null;
    }
    static TextAreaParams copy(TextAreaModel source) {
        TextAreaParams params=new TextAreaParams();
        for(Field field:AbstractTextParams.class.getFields()) {
            if(Modifier.isStatic(field.getModifiers())||field.getDeclaringClass()!=AbstractTextParams.class)continue;
            copy(field,source,params);
        }
        for(String name:new String[]{"alignmentVertical","lineBreakMode","shorten","shadowAlpha","shadowBlurRadius",
                "shadowColor","shadowDistance","shadowEnabled","shadowInclinationX","shadowInclinationY",
                "shadowOffsetX","shadowOffsetY","shadowSize"})try {copy(TextAreaParams.class.getField(name),source,params);}
                catch(NoSuchFieldException impossible){throw new IllegalStateException(impossible);}
        params.layoutable=false;
        return params;
    }
    /** Preserve the header's native vertical text sizing; other authored text keeps its explicit geometry. */
    static TextAreaParams copyHeader(TextAreaModel source){
        TextAreaParams params=copy(source);
        params.dynamicResizeDirection=source.get_dynamicResizeDirection();
        params.dynamicSize=source.get_dynamicSize();
        params.dynamicSizeSecondary=source.get_dynamicSizeSecondary();
        return params;
    }
    private static void copy(Field field,TextAreaModel source,TextAreaParams destination) {
        String getter=(field.getType()==boolean.class?"is_":"get_")+field.getName();
        try {
            Method method=source.getClass().getMethod(getter);method.setAccessible(true);
            field.set(destination,method.invoke(source));
        }catch(ReflectiveOperationException error){throw new IllegalStateException("Cannot copy factory text style "+getter,error);}
    }
}
