package moi3.performance;

import de.vw.mib.hmi.internal.CommonHmiServices;
import de.vw.mib.widgets.params.WidgetParams;
import java.io.*;
import java.lang.reflect.*;
import java.util.*;

/** Named parameters extracted from the pinned factory appdata/viewhandler pair at build time. */
final class NativePerformanceParams {
    private final CommonHmiServices common;
    private final Class<?> literals;
    private final Properties bindings;
    NativePerformanceParams(CommonHmiServices common) {
        this.common=common;
        int skin=common.getSkinClassLoader().getSkin();
        bindings=HostedTileSkin.bindings(skin);
        if(bindings==null)throw new IllegalStateException("No verified factory tile bindings for skin "+skin);
        Object node=common.getSkinClassLoader().getInstance("generated.de.vw.mib.appui.seatcartile.internal.view.Scv__0");
        if(node==null)throw new IllegalStateException("Factory tile node unavailable for skin "+skin);
        try{literals=node.getClass().getClassLoader().loadClass("generated.de.vw.mib.view.internal.SkinLiteralPool");}
        catch(ClassNotFoundException error){throw new IllegalStateException(error);}
    }
    Object literal(String name)throws ReflectiveOperationException{return literals.getField(name).get(null);}
    int backgroundShift(){return Integer.parseInt(bindings.getProperty("background.shift"));}
    private int resource(String token){return Integer.parseInt(bindings.getProperty(token.replace(':','.')));}
    <T extends WidgetParams> T apply(T params,String template) {
        Properties values=new Properties();
        try(InputStream in=NativePerformanceParams.class.getResourceAsStream("factory/"+template+".properties")) {
            if(in==null)throw new FileNotFoundException(template);values.load(in);
            for(String name:values.stringPropertyNames()) {
                Field field=params.getClass().getField(name);String token=values.getProperty(name);
                if(token.equals("dynamic"))continue; // The handler supplies authored geometry/state explicitly.
                Object value;
                if(token.startsWith("literal:"))value=literal(token.substring(8));
                else if(token.startsWith("image:"))value=common.getSkinImagePool().getImage(resource(token));
                else if(token.startsWith("imageArray:"))value=common.getSkinImagePool().getImageArray(resource(token));
                else if(token.startsWith("easingArray:"))value=common.getSkinAnimationPool().getEasingParamsArray(resource(token));
                else if(token.startsWith("easingMap:"))value=common.getSkinAnimationPool().getEasingParamsMap(resource(token));
                else if(token.startsWith("animation:"))value=common.getSkinAnimationPool().getKeyframeAnimationArray(resource(token));
                else if(token.equals("null"))value=null;
                else if(field.getType()==boolean.class)value=Boolean.valueOf(token);
                else if(field.getType()==int.class)value=Integer.valueOf(token);
                else if(field.getType()==long.class)value=Long.valueOf(token.replace("L",""));
                else if(field.getType()==float.class)value=Float.valueOf(token.replace("f",""));
                else if(field.getType()==String.class)value=token.substring(1,token.length()-1);
                else throw new IllegalStateException("Unsupported native parameter "+template+"."+name+"="+token);
                field.set(params,value);
            }
            return params;
        }catch(IOException|ReflectiveOperationException error){throw new IllegalStateException("Factory parameter binding failed: "+template,error);}
    }
}
