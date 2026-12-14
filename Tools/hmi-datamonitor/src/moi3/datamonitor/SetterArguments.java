package moi3.datamonitor;

import java.lang.reflect.*;
import java.math.BigDecimal;
import java.util.*;

/** Strict typed conversion into existing API values/builders; never constructs arbitrary classes. */
final class SetterArguments {
    private SetterArguments(){}
    static Object convert(Object value,Class<?> type,Object factory)throws Exception {
        if(value==null){if(type.isPrimitive())throw new IllegalArgumentException(type.getSimpleName()+" cannot be null");return null;}
        if(type==String.class){if(!(value instanceof String))throw mismatch(type);return value;}
        if(type==boolean.class||type==Boolean.class){if(!(value instanceof Boolean))throw mismatch(type);return value;}
        if(type==char.class||type==Character.class){if(!(value instanceof String)||((String)value).length()!=1)throw mismatch(type);return ((String)value).charAt(0);}
        if(type.isEnum()) {
            for(Object option:type.getEnumConstants()) {
                if(value instanceof String&&((Enum<?>)option).name().equals(value))return option;
                if(value instanceof BigDecimal)try{if(((BigDecimal)value).intValueExact()==((Number)type.getMethod("value").invoke(option)).intValue())return option;}catch(NoSuchMethodException absent){}
            }
            throw new IllegalArgumentException("Choose an enum name: "+Arrays.toString(type.getEnumConstants()));
        }
        if(value instanceof BigDecimal) {
            BigDecimal n=(BigDecimal)value;
            if(type==byte.class||type==Byte.class)return n.byteValueExact();if(type==short.class||type==Short.class)return n.shortValueExact();
            if(type==int.class||type==Integer.class)return n.intValueExact();if(type==long.class||type==Long.class)return n.longValueExact();
            if(type==float.class||type==Float.class){float result=n.floatValue();if(!Float.isFinite(result))throw mismatch(type);return result;}
            if(type==double.class||type==Double.class){double result=n.doubleValue();if(!Double.isFinite(result))throw mismatch(type);return result;}
        }
        if(type.isArray()) {
            if(!(value instanceof List))throw mismatch(type);List<?> list=(List<?>)value;Object out=Array.newInstance(type.getComponentType(),list.size());
            for(int i=0;i<list.size();i++)Array.set(out,i,convert(list.get(i),type.getComponentType(),factory));return out;
        }
        if(factory==null)throw new IllegalArgumentException("No API factory for "+type.getName());
        if(value instanceof List&&type.getSimpleName().endsWith("List")) {
            List<?> source=(List<?>)value;Class<?> element=type.getMethod("get",int.class).getReturnType();
            List<Object> converted=new ArrayList<Object>();for(Object item:source)converted.add(convert(item,element,factory));
            for(Method method:factory.getClass().getMethods())if(type.isAssignableFrom(method.getReturnType())&&method.getParameterCount()==1) {
                Class<?> parameter=method.getParameterTypes()[0];Object argument=null;
                if(parameter.isArray()&&parameter.getComponentType()==element){argument=Array.newInstance(element,converted.size());for(int i=0;i<converted.size();i++)Array.set(argument,i,converted.get(i));}
                else if(List.class.isAssignableFrom(parameter))argument=converted;
                if(argument!=null){method.setAccessible(true);return method.invoke(factory,argument);}
            }
            // API-specific typed lists are constructed by the corresponding container builder.
            Class<?> outer=type.getDeclaringClass();if(outer!=null)return listFromBuilder(converted,type,outer,factory);
            throw new IllegalArgumentException("No list factory for "+type.getName());
        }
        if(value instanceof Map&&type.getName().startsWith("de.vw.mib.asl.clientapi.")) {
            Object builder=builder(type,factory);
            for(Map.Entry<?,?> entry:((Map<?,?>)value).entrySet()) {
                String key=String.valueOf(entry.getKey());if(key.isEmpty())throw new IllegalArgumentException("Empty builder field");String setter="set"+Character.toUpperCase(key.charAt(0))+key.substring(1);Method selected=null;
                for(Method method:builder.getClass().getMethods())if(method.getName().equals(setter)&&method.getParameterCount()==1) {
                    if(selected!=null)throw new IllegalArgumentException("Ambiguous builder field "+key);selected=method;
                }
                if(selected==null)throw new IllegalArgumentException("Unknown builder field "+key);
                Object converted=convert(entry.getValue(),selected.getParameterTypes()[0],factory);selected.setAccessible(true);selected.invoke(builder,converted);
            }
            Method create=builder.getClass().getMethod("create"+type.getSimpleName());create.setAccessible(true);return create.invoke(builder);
        }
        throw mismatch(type);
    }
    private static Object builder(Class<?> type,Object factory)throws Exception {
        Method create=factory.getClass().getMethod("create"+type.getSimpleName()+"_Builder");create.setAccessible(true);return create.invoke(factory);
    }
    private static Object listFromBuilder(List<?> values,Class<?> list,Class<?> element,Object factory)throws Exception {
        Object builder=builder(element,factory);
        for(Method method:builder.getClass().getMethods())if(list.isAssignableFrom(method.getReturnType())&&method.getParameterCount()==1&&List.class.isAssignableFrom(method.getParameterTypes()[0])) {
            method.setAccessible(true);return method.invoke(builder,values);
        }
        throw new IllegalArgumentException("No list builder for "+list.getName());
    }
    private static IllegalArgumentException mismatch(Class<?> type){return new IllegalArgumentException("Value does not match "+type.getName());}
}
