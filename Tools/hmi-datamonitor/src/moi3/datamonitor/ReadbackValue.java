package moi3.datamonitor;

import java.lang.reflect.*;
import java.util.*;

/** Bounded presentation; only lossless scalar/array values can prefill an executable draft. */
final class ReadbackValue {
    static final class Value {final String text,arguments;Value(String text,String arguments){this.text=text;this.arguments=arguments;}}
    static Value encode(Object[] values) {
        State state=new State();StringBuilder out=new StringBuilder("[");
        for(int i=0;i<values.length;i++){if(i>0)out.append(", ");out.append(state.value(values[i],0));}
        out.append(']');String json=out.toString();return new Value(json.length()>600?json.substring(0,597)+"...":json,state.exact&&json.length()<=2048?json:null);
    }
    private static final class State {
        int budget=128;boolean exact=true;final Set<Object> seen=Collections.newSetFromMap(new IdentityHashMap<Object,Boolean>());
        String value(Object value,int depth) {
            if(--budget<0||depth>4){exact=false;return quote("...");}
            if(value==null){exact=false;return "null";}
            if(value instanceof Boolean)return value.toString();
            if(value instanceof Number){double n=((Number)value).doubleValue();if(!Double.isFinite(n)){exact=false;return "null";}return value.toString();}
            if(value instanceof Enum)return quote(((Enum<?>)value).name());
            if(value instanceof String||value instanceof Character){String text=value.toString();if(text.length()>256){text=text.substring(0,256)+"...";exact=false;}return quote(text);}
            if(!seen.add(value)){exact=false;return quote("...");}
            try {
                Class<?> type=value.getClass();
                if(type.isArray()){StringBuilder out=new StringBuilder("[");int length=Array.getLength(value),count=Math.min(32,length);if(count<length)exact=false;
                    for(int i=0;i<count;i++){if(i>0)out.append(',');out.append(value(Array.get(value,i),depth+1));}if(count<length)out.append(",\"...\"");return out.append(']').toString();}
                exact=false;Map<String,Object> fields=new TreeMap<String,Object>();
                if(type.getName().startsWith("org.dsi.ifc."))for(Field field:type.getFields())if(!Modifier.isStatic(field.getModifiers())&&fields.size()<16)try{fields.put(field.getName(),field.get(value));}catch(ReflectiveOperationException ignored){}
                for(Class<?> contract:interfaces(type))if(contract.getName().startsWith("de.vw.mib.asl.clientapi."))for(Method method:contract.getMethods()) {
                    String name=method.getName();if(fields.size()>=16||method.getParameterCount()!=0||!name.startsWith("get")||name.length()<=3)continue;
                    try {try{if(Boolean.FALSE.equals(contract.getMethod("is"+name.substring(3)+"Set").invoke(value)))continue;}catch(NoSuchMethodException absent){}
                        fields.put(Character.toLowerCase(name.charAt(3))+name.substring(4),method.invoke(value));
                    }catch(ReflectiveOperationException ignored){}
                }
                if(fields.isEmpty())return quote(type.getSimpleName()+" (structured value)");
                StringBuilder out=new StringBuilder("{");for(Map.Entry<String,Object> field:fields.entrySet()){if(out.length()>1)out.append(',');out.append(quote(field.getKey())).append(':').append(value(field.getValue(),depth+1));}return out.append('}').toString();
            }finally{seen.remove(value);}
        }
    }
    private static Set<Class<?>> interfaces(Class<?> type){Set<Class<?>> out=new LinkedHashSet<Class<?>>();for(Class<?> current=type;current!=null;current=current.getSuperclass())for(Class<?> contract:current.getInterfaces()){out.add(contract);out.addAll(interfaces(contract));}return out;}
    private static String quote(String text){StringBuilder out=new StringBuilder("\"");for(int i=0;i<text.length();i++){char c=text.charAt(i);if(c=='\"'||c=='\\')out.append('\\').append(c);else if(c<32)out.append(String.format(java.util.Locale.ROOT,"\\u%04x",(int)c));else out.append(c);}return out.append('"').toString();}
}
