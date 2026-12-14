package moi3.datamonitor;

import de.vw.mib.asl.clientapi.*;
import de.vw.mib.asl.framework.api.dsiproxy.*;
import de.vw.mib.asl.framework.internal.framework.dsi.util.Utils;
import java.lang.invoke.MethodType;
import java.lang.reflect.*;
import java.util.*;

/** One selected setter owns one readback. Pairing inspects contracts, never starts services. */
final class SetterReadback {
    interface Services {Object api(Class<?> type)throws Exception;DSIProxy dsi();}
    private final Services services;
    SetterReadback(){this(new Services(){public Object api(Class<?> type)throws Exception {
        ASLClientAPIRegistry registry=(ASLClientAPIRegistry)DataMonitor.service(ASLClientAPIRegistry.class.getName());
        if(registry==null)throw new IllegalStateException("ASL registry unavailable");return registry.getAPI((Class)type,0);
    }public DSIProxy dsi(){return DSIProxyFactory.getDSIProxyAPI().getDSIProxy();}});}
    SetterReadback(Services services){this.services=services;}
    static final class Pair {
        final Class<?> api,contract,listener;final Method getter,valid,callback;final int attribute;final boolean dsi,unitEnum;
        Pair(Class<?> api,Class<?> contract,Class<?> listener,Method getter,Method valid,Method callback,int attribute,boolean dsi,boolean unitEnum){
            this.api=api;this.contract=contract;this.listener=listener;this.getter=getter;this.valid=valid;this.callback=callback;this.attribute=attribute;this.dsi=dsi;this.unitEnum=unitEnum;
        }
        String source(){return listener.getSimpleName()+"."+callback.getName()+" (instance 0)";}
    }
    static Pair pair(SetterCatalog.Entry entry) {
        try {
            ClassLoader loader=SetterReadback.class.getClassLoader();Class<?> api=Class.forName(entry.owner,false,loader);
            Class<?>[] args=MethodType.fromMethodDescriptorString(entry.descriptor,loader).parameterArray();List<Class<?>> values=new ArrayList<Class<?>>();
            for(Class<?> type:args)if(!ASLClientAPIResponse.class.isAssignableFrom(type))values.add(type);
            if(values.isEmpty())return null;String suffix=entry.name.substring(3);
            if("ASL".equals(entry.layer)) {
                // UnitsClientAPI is request-only. These two mappings were reviewed against UnitMapper.
                if(entry.owner.equals("de.vw.mib.asl.clientapi.units.UnitsClientAPI")&&values.size()==1&&
                    (entry.name.equals("setPressureUnit")||entry.name.equals("setTemperatureUnit"))) {
                    String expected=entry.name.equals("setPressureUnit")?"PressureUnitConfiguration":"TemperatureUnitConfiguration";
                    if(values.get(0).getSimpleName().equals(expected))return dsiPair(Class.forName("org.dsi.ifc.cartimeunitslanguage.DSICarTimeUnitsLanguage",false,loader),suffix,new Class<?>[]{int.class},true);
                }
                if(values.size()!=1)return null;
                Class<?> attrs=api.getMethod("attributes").getReturnType(),listener=Class.forName(entry.owner+"$Listener",false,loader);
                Method getter=null;for(String prefix:new String[]{"get","is","has"})try {
                    Method candidate=attrs.getMethod(prefix+suffix);if(candidate.getReturnType()==values.get(0)){if(getter!=null)return null;getter=candidate;}
                }catch(NoSuchMethodException absent){}
                if(getter==null)return null;
                Method callback=listener.getMethod("update"+suffix,boolean.class,values.get(0));Method valid=null;
                try{valid=attrs.getMethod("is"+suffix+"Valid");if(valid.getReturnType()!=boolean.class)valid=null;}catch(NoSuchMethodException absent){}
                Field field=attrs.getField(suffix);if(field.getType()!=int.class||!Modifier.isStatic(field.getModifiers()))return null;
                return new Pair(api,attrs,listener,getter,valid,callback,field.getInt(null),false,false);
            }
            return dsiPair(api,suffix,values.toArray(new Class<?>[values.size()]),false);
        }catch(ReflectiveOperationException|LinkageError|RuntimeException unavailable){return null;}
    }
    private static Pair dsiPair(Class<?> api,String suffix,Class<?>[] args,boolean unitEnum)throws ReflectiveOperationException {
        Class<?> listener=Class.forName(api.getName()+"Listener",false,SetterReadback.class.getClassLoader());
        Class<?>[] callback=Arrays.copyOf(args,args.length+1);callback[args.length]=int.class;
        Method update=listener.getMethod("update"+suffix,callback);
        return new Pair(api,null,listener,null,null,update,0,true,unitEnum);
    }
    private Pair selected;private volatile SetterCatalog.Entry entry;private volatile Binding binding;
    private long retry;private volatile String current="--",draft,context="No paired readback";
    String current(){return current;}String draft(){return draft;}String context(){return context;}
    boolean matches(SetterCatalog.Entry next){return entry!=null&&next!=null&&entry.id.equals(next.id);}
    void select(SetterCatalog.Entry next) {
        if(entry!=null&&entry.id.equals(next.id))return;close();entry=next;selected=pair(next);retry=0;
        current="--";draft=null;context=selected==null?"No paired readback":selected.source()+"; awaiting valid value";
    }
    void tick() {
        if(selected==null||binding!=null||VehicleSources.now()<retry)return;retry=VehicleSources.now()+5000;
        Binding candidate=new Binding(selected);binding=candidate;
        try{candidate.open();}catch(Exception|LinkageError error){candidate.active=false;candidate.close();binding=null;context=selected.source()+"; unavailable: "+error.getClass().getSimpleName();}
    }
    void close(){Binding old;synchronized(this){old=binding;binding=null;if(old!=null)old.active=false;entry=null;selected=null;draft=null;current="--";}if(old!=null)old.close();}
    private final class Binding {
        final Pair pair;final SetterCatalog.Entry sourceEntry=entry;volatile boolean active=true;Object attrs,listener;DSIProxy proxy;DSIProxyInterceptor interceptor;
        Binding(Pair pair){this.pair=pair;}
        boolean live(){return active&&binding==this;}
        void open()throws Exception {
            if(pair.dsi) {
                proxy=services.dsi();final int index=Utils.getTypeIndex(pair.listener);
                interceptor=new DSIProxyInterceptor(){public boolean before(String name,int instance,int method,Object[] args){return true;}
                    public void after(String name,int instance,int method,Object[] args){if(!live()||instance!=0||args==null||!pair.callback.getName().equals(Utils.getRuntimeListenerMethodName(index,method)))return;
                        accept(args);}};
                // Observe only existing factory notifications; never call setNotification or request a value.
                proxy.addListenerInterceptor(pair.listener,interceptor);
            }else {
                Object api=services.api(pair.api);attrs=pair.api.getMethod("attributes").invoke(api);
                listener=Proxy.newProxyInstance(pair.listener.getClassLoader(),new Class<?>[]{pair.listener},(p,m,args)->{
                    if(m.getDeclaringClass()==Object.class){if(m.getName().equals("hashCode"))return System.identityHashCode(p);if(m.getName().equals("equals"))return p==args[0];return "SetterReadbackListener";}
                    if(live()&&m.equals(pair.callback))accept(args);return null;});
                pair.contract.getMethod("subscribe",pair.listener,int.class).invoke(attrs,listener,pair.attribute);
                if(pair.valid!=null&&(Boolean)pair.valid.invoke(attrs))accept(new Object[]{true,pair.getter.invoke(attrs)});
            }
        }
        void accept(Object[] args) {
            if(!live()||args==null)return;
            Class<?>[] types=pair.callback.getParameterTypes();if(args.length!=types.length)return;
            boolean valid=pair.dsi?args[args.length-1] instanceof Integer&&((Integer)args[args.length-1])==1:Boolean.TRUE.equals(args[0]);
            if(!valid){synchronized(SetterReadback.this){if(live()){current="--";draft=null;context=pair.source()+"; value unavailable";}}return;}
            Object[] values=pair.dsi?Arrays.copyOf(args,args.length-1):new Object[]{args[1]};
            if(pair.unitEnum){int code=(Integer)values[0];int maximum=pair.callback.getName().equals("updatePressureUnit")?2:1;
                if(code<0||code>maximum){synchronized(SetterReadback.this){if(live()){current="--";draft=null;}}return;}
                try {Class<?> type=MethodType.fromMethodDescriptorString(sourceEntry.descriptor,SetterReadback.class.getClassLoader()).parameterArray()[1];
                    values[0]=SetterArguments.convert(new java.math.BigDecimal(code),type,null);
                }catch(Exception error){return;}}
            ReadbackValue.Value value=ReadbackValue.encode(values);if(!live())return;
            synchronized(SetterReadback.this){if(live()){current=value.text;draft=value.arguments;context=pair.source();}}
        }
        void close() {
            try{if(interceptor!=null&&proxy!=null)proxy.removeListenerInterceptor(pair.listener,interceptor);
                if(listener!=null&&attrs!=null)pair.contract.getMethod("unsubscribe",pair.listener,int.class).invoke(attrs,listener,pair.attribute);
            }catch(Exception|LinkageError error){System.err.println("[SETTER READBACK] unsubscribe: "+error.getClass().getSimpleName());}
        }
    }
}
