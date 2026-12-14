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
    NativePerformanceParams(CommonHmiServices common) {
        this.common=common;
        if(common.getSkinClassLoader().getSkin()!=2)throw new IllegalStateException("Native Performance candidate requires verified Skin2");
        Object node=common.getSkinClassLoader().getInstance("generated.de.vw.mib.appui.seatcartile.internal.view.Scv__0");
        if(node==null)throw new IllegalStateException("Matching Skin2 node unavailable");
        try{literals=node.getClass().getClassLoader().loadClass("generated.de.vw.mib.view.internal.SkinLiteralPool");}
        catch(ClassNotFoundException error){throw new IllegalStateException(error);}
    }
    Object literal(String name)throws ReflectiveOperationException{return literals.getField(name).get(null);}
    <T extends WidgetParams> T apply(T params,String template) {
        Properties values=new Properties();
        try(InputStream in=NativePerformanceParams.class.getResourceAsStream("factory/"+template+".properties")) {
            if(in==null)throw new FileNotFoundException(template);values.load(in);
            for(String name:values.stringPropertyNames()) {
                Field field=params.getClass().getField(name);String token=values.getProperty(name);
                if(token.equals("dynamic"))continue; // The handler supplies authored geometry/state explicitly.
                Object value;
                if(token.startsWith("literal:"))value=literal(token.substring(8));
                else if(token.startsWith("image:"))value=common.getSkinImagePool().getImage(Integer.parseInt(token.substring(6)));
                else if(token.startsWith("imageArray:"))value=common.getSkinImagePool().getImageArray(Integer.parseInt(token.substring(11)));
                else if(token.startsWith("easingArray:"))value=common.getSkinAnimationPool().getEasingParamsArray(Integer.parseInt(token.substring(12)));
                else if(token.startsWith("easingMap:"))value=common.getSkinAnimationPool().getEasingParamsMap(Integer.parseInt(token.substring(10)));
                else if(token.startsWith("animation:"))value=common.getSkinAnimationPool().getKeyframeAnimationArray(Integer.parseInt(token.substring(10)));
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
