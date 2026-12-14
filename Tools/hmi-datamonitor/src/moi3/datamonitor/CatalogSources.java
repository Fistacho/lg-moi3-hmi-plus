package moi3.datamonitor;

import de.vw.mib.asl.clientapi.ASLClientAPIRegistry;
import de.vw.mib.asl.framework.api.dsiproxy.*;
import de.vw.mib.asl.framework.internal.framework.dsi.util.Utils;
import java.lang.reflect.*;
import java.util.*;

/** Only visible declaration rows own observers; ASL uses individual attributes, never subscribeAll. */
final class CatalogSources {
    private final Catalog catalog;private final SignalBook book;
    private final Map<String,Set<String>> providers=new HashMap<String,Set<String>>(),listeners=new HashMap<String,Set<String>>();
    private volatile Map<String,Set<String>> dsiPlan=Collections.emptyMap();private volatile Map<String,AslKey> aslPlan=Collections.emptyMap();
    volatile Set<String> want=Collections.emptySet();
    int activeCount(){return observers.size()+subscriptions.size();}
    private final Map<String,Observer> observers=new HashMap<String,Observer>();
    private final Map<String,Subscription> subscriptions=new HashMap<String,Subscription>();
    private final Map<String,Long> retry=new HashMap<String,Long>();
    CatalogSources(Catalog catalog,SignalBook book) {
        this.catalog=catalog;this.book=book;
        for(Catalog.Entry e:catalog.entries) {
            if(e.provider)providers.computeIfAbsent(e.group(),k->new TreeSet<String>()).add(e.owner);
            if("DSI".equals(e.layer)&&"updates".equals(e.kind))listeners.computeIfAbsent(e.group(),k->new TreeSet<String>()).add(e.owner);
        }
    }
    void reconcile(Collection<Catalog.Entry> entries) {
        Set<String> ids=new HashSet<String>();for(Catalog.Entry e:entries)ids.add(e.id);
        if(!ids.equals(want)) {
            for(String id:want)if(!ids.contains(id))book.pause(id);
            for(String id:ids)if(!want.contains(id)){book.pause(id);if(book.signal(id)!=null)book.waiting(id,"visible; awaiting callback");}
            want=Collections.unmodifiableSet(ids);plan(entries);
        }
        // Remove before adding new sources. Pending callbacks cannot record hidden rows.
        for(Iterator<Map.Entry<String,Observer>> it=observers.entrySet().iterator();it.hasNext();) {
            Map.Entry<String,Observer> entry=it.next();if(dsiPlan.containsKey(entry.getKey()))continue;
            try {entry.getValue().close();it.remove();}catch(Exception error){failure(entry.getKey(),error);}
        }
        for(Iterator<Map.Entry<String,Subscription>> it=subscriptions.entrySet().iterator();it.hasNext();) {
            Map.Entry<String,Subscription> entry=it.next();if(aslPlan.containsKey(entry.getKey())){entry.getValue().active=true;continue;}
            entry.getValue().active=false;
            try {entry.getValue().close();it.remove();}catch(Exception error){failure(entry.getKey(),error);}
        }
        int budget=2;long now=VehicleSources.now();
        for(String owner:dsiPlan.keySet())if(budget>0&&!observers.containsKey(owner)&&ready(owner,now)) {
            budget--;try{observers.put(owner,new Observer(owner));}catch(Exception|LinkageError error){failure(owner,error);}
        }
        for(Map.Entry<String,AslKey> entry:aslPlan.entrySet())if(budget>0&&!subscriptions.containsKey(entry.getKey())&&ready(entry.getKey(),now)) {
            budget--;try{subscriptions.put(entry.getKey(),new Subscription(entry.getValue()));}catch(Exception|LinkageError error){failure(entry.getKey(),error);}
        }
        retry.keySet().retainAll(union(dsiPlan.keySet(),aslPlan.keySet()));
    }
    private boolean ready(String key,long now){Long due=retry.get(key);if(due!=null&&now<due)return false;retry.put(key,now+5000);return true;}
    private static Set<String> union(Set<String> a,Set<String> b){Set<String> out=new HashSet<String>(a);out.addAll(b);return out;}
    private void failure(String owner,Throwable error){System.err.println("[DATA CATALOG] "+owner+": "+error.getClass().getSimpleName());}
    private static String attribute(String name) {
        if(name.startsWith("get"))return name.substring(3);
        if(name.startsWith("is"))return name.endsWith("Valid")?name.substring(2,name.length()-5):name.substring(2);
        if(name.startsWith("has"))return name.substring(3);return "";
    }
    private void plan(Collection<Catalog.Entry> entries) {
        Map<String,Set<String>> ds=new TreeMap<String,Set<String>>();Map<String,AslKey> as=new TreeMap<String,AslKey>();
        Set<String> groups=new HashSet<String>();for(Catalog.Entry e:entries)groups.add(e.group());
        for(String group:groups) {
            Set<String> types=new HashSet<String>();for(Catalog.Entry e:entries)if(group.equals(e.group())&&!e.provider&&!"updates".equals(e.kind))types.add(e.owner);
            for(String owner:listeners.getOrDefault(group,Collections.<String>emptySet()))try {
                Class<?> type=Class.forName(owner,false,getClass().getClassLoader());Set<String> callbacks=new HashSet<String>();
                for(Method method:type.getMethods())if(method.getName().startsWith("update")) {
                    boolean selected=false;
                    for(Catalog.Entry e:entries)if(owner.equals(e.owner)&&method.getName().equals(e.name))selected=true;
                    for(Class<?> parameter:method.getParameterTypes())if(reaches(parameter,types,0,new HashSet<Class<?>>()))selected=true;
                    if(selected)callbacks.add(method.getName());
                }
                if(!callbacks.isEmpty())ds.put(owner,callbacks);
            }catch(Exception|LinkageError error){failure(owner,error);}
            for(String owner:providers.getOrDefault(group,Collections.<String>emptySet()))try {
                Class<?> api=Class.forName(owner,false,getClass().getClassLoader()),attrs=api.getMethod("attributes").getReturnType();
                for(Method method:attrs.getMethods())if(method.getParameterTypes().length==0) {
                    String name=attribute(method.getName());if(name.isEmpty())continue;boolean selected=false;
                    for(Catalog.Entry e:entries)if(owner.equals(e.owner)&&name.equals(attribute(e.name)))selected=true;
                    if(reaches(method.getReturnType(),types,0,new HashSet<Class<?>>()))selected=true;
                    if(selected)try {int id=attrs.getField(name).getInt(null);AslKey key=new AslKey(owner,name,id);as.put(key.key(),key);}catch(NoSuchFieldException ignored){}
                }
            }catch(Exception|LinkageError error){failure(owner,error);}
        }
        dsiPlan=ds;aslPlan=as;
    }
    private static boolean reaches(Class<?> type,Set<String> targets,int depth,Set<Class<?>> seen) {
        if(targets.contains(type.getName()))return true;if(depth>=4||!seen.add(type))return false;
        if(type.isArray())return reaches(type.getComponentType(),targets,depth+1,seen);
        String name=type.getName();if(!(name.startsWith("org.dsi.ifc.")||name.startsWith("de.vw.mib.asl.clientapi.")))return false;
        for(Field field:type.getFields())if(!Modifier.isStatic(field.getModifiers())&&reaches(field.getType(),targets,depth+1,seen))return true;
        for(Method method:type.getMethods())if(method.getParameterTypes().length==0&&!attribute(method.getName()).isEmpty()
            &&reaches(method.getReturnType(),targets,depth+1,seen))return true;
        return false;
    }
    private static final class AslKey {
        final String owner,name;final int id;AslKey(String owner,String name,int id){this.owner=owner;this.name=name;this.id=id;}
        String key(){return owner+"#"+id;}
    }
    private final class Subscription {
        final Object attrs,listener;final Class<?> contract;final int id;volatile boolean active=true;
        @SuppressWarnings({"rawtypes","unchecked"}) Subscription(final AslKey key)throws Exception {
            ASLClientAPIRegistry registry=(ASLClientAPIRegistry)DataMonitor.service(ASLClientAPIRegistry.class.getName());
            if(registry==null)throw new IllegalStateException("ASL not ready");
            Class api=Class.forName(key.owner,false,getClass().getClassLoader());Object instance=registry.getAPI(api,0);
            Method accessor=api.getMethod("attributes");attrs=accessor.invoke(instance);contract=accessor.getReturnType();id=key.id;
            Class<?> listenerType=Class.forName(key.owner+"$Listener",false,getClass().getClassLoader());
            listener=Proxy.newProxyInstance(listenerType.getClassLoader(),new Class<?>[]{listenerType},(p,m,args)->{
                if(m.getDeclaringClass()==Object.class){if(m.getName().equals("hashCode"))return System.identityHashCode(p);if(m.getName().equals("equals"))return p==args[0];return "DataMonitorListener:"+key.owner;}
                if(active&&aslPlan.containsKey(key.key())&&m.getName().equals("update"+key.name)&&args!=null&&args.length>=2&&args[0] instanceof Boolean) {
                    boolean valid=(Boolean)args[0];Object value=args.length==2?args[1]:Arrays.copyOfRange(args,1,args.length);
                    String note="visible ASL callback outerValid="+valid;
                    for(String prefix:new String[]{"get","is","has"})observed("ASL client API",key.owner,"getters",prefix+key.name,summary(value),valid,note);
                    observed("ASL client API",key.owner,"getters","is"+key.name+"Valid",valid,true,"ASL callback validity metadata");
                    walk(value,"ASL client API",key.owner+"."+m.getName(),valid,note,0,new int[]{128},Collections.newSetFromMap(new IdentityHashMap<Object,Boolean>()));
                }
                return null;
            });
            contract.getMethod("subscribe",listenerType,int.class).invoke(attrs,listener,id);
        }
        void close()throws Exception {contract.getMethod("unsubscribe",listener.getClass().getInterfaces()[0],int.class).invoke(attrs,listener,id);}
    }
    private final class Observer {
        final DSIProxy proxy;final Class<?> type;final DSIProxyInterceptor listener;
        Observer(final String owner)throws Exception {
            type=Class.forName(owner,false,getClass().getClassLoader());final int index=Utils.getTypeIndex(type);
            proxy=DSIProxyFactory.getDSIProxyAPI().getDSIProxy();
            listener=new DSIProxyInterceptor(){
                private final Map<String,Long> sampled=new HashMap<String,Long>();
                public boolean before(String name,int instance,int method,Object[] args){return true;}
                public void after(String name,int instance,int method,Object[] args) {
                    Set<String> methods=dsiPlan.get(owner);if(args==null||methods==null)return;
                    String callback=Utils.getRuntimeListenerMethodName(index,method);if(!methods.contains(callback))return;
                    long now=VehicleSources.now();String key=instance+":"+method;
                    synchronized(sampled){Long previous=sampled.get(key);if(previous!=null&&now-previous<1000)return;sampled.put(key,now);}
                    int flag=args.length>0&&args[args.length-1] instanceof Integer?(Integer)args[args.length-1]:0;
                    String note="visible DSI sampled<=1Hz instance="+instance+" method="+callback+" validFlag="+flag;
                    observed("DSI",owner,"updates",callback,summary(args.length==2?args[0]:args),flag==1,note);
                    int[] budget={128};Set<Object> seen=Collections.newSetFromMap(new IdentityHashMap<Object,Boolean>());
                    for(int n=0;n<args.length;n++)walk(args[n],"DSI",owner+"."+callback+"["+n+"]",flag==1,note,0,budget,seen);
                }
            };
            proxy.addListenerInterceptor(type,listener);
        }
        void close(){proxy.removeListenerInterceptor(type,listener);}
    }
    private void observed(String layer,String owner,String kind,String name,Object value,boolean valid,String note) {
        List<Catalog.Entry> entries=catalog.members.get(layer+"|"+owner+"|"+kind+"|"+name);if(entries==null)return;
        for(Catalog.Entry entry:entries)if(want.contains(entry.id)) {
            book.define(entry.id,entry.name,entry.layer+"."+entry.domain+"."+entry.owner.substring(entry.owner.lastIndexOf('.')+1));
            book.observe(entry.id,value,"?",valid,true,note,VehicleSources.now());
        }
    }
    private void walk(Object value,String layer,String path,boolean valid,String note,int depth,int[] budget,Set<Object> seen) {
        if(value==null||depth>4||budget[0]<=0||value instanceof Number||value instanceof Boolean||value instanceof String||!seen.add(value))return;
        Class<?> type=value.getClass();
        if(type.isArray()){int count=Math.min(32,Array.getLength(value));for(int i=0;i<count;i++)walk(Array.get(value,i),layer,path+"["+i+"]",valid,note,depth+1,budget,seen);return;}
        if("DSI".equals(layer))for(Field field:type.getFields()) {
            if(Modifier.isStatic(field.getModifiers())||budget[0]--<=0)continue;
            try {Object member=field.get(value);String next=path+"."+field.getName();
                observed(layer,type.getName(),"fields",field.getName(),summary(member),valid,note+" via "+next);
                walk(member,layer,next,valid,note,depth+1,budget,seen);
            }catch(ReflectiveOperationException ignored){}
        } else for(Class<?> contract:interfaces(type))for(Method method:contract.getMethods()) {
            String key=layer+"|"+contract.getName()+"|getters|"+method.getName();
            if(method.getParameterTypes().length!=0||!catalog.members.containsKey(key)||budget[0]--<=0)continue;
            try {Object member=method.invoke(value);String next=path+"."+method.getName();
                observed(layer,contract.getName(),"getters",method.getName(),summary(member),valid,note+" via "+next);
                walk(member,layer,next,valid,note,depth+1,budget,seen);
            }catch(ReflectiveOperationException ignored){}
        }
    }
    private static Set<Class<?>> interfaces(Class<?> type) {
        Set<Class<?>> result=new LinkedHashSet<Class<?>>();
        for(Class<?> current=type;current!=null;current=current.getSuperclass())for(Class<?> contract:current.getInterfaces()){result.add(contract);result.addAll(interfaces(contract));}
        return result;
    }
    private static Object summary(Object value) {
        if(value==null||value instanceof Number||value instanceof Boolean)return value;
        if(value instanceof String){String text=(String)value;return text.length()>160?text.substring(0,160)+"...":text;}
        if(value.getClass().isArray()){StringBuilder out=new StringBuilder("[");int count=Math.min(8,Array.getLength(value));
            for(int i=0;i<count;i++){if(i>0)out.append(',');Object member=Array.get(value,i);out.append(member==null||member instanceof Number||member instanceof Boolean||member instanceof String?String.valueOf(member):member.getClass().getSimpleName());if(out.length()>160)break;}
            return out.append(" ... length=").append(Array.getLength(value)).append(']').toString();}
        return value.getClass().getSimpleName()+(value.getClass().isArray()?" length="+Array.getLength(value):" (container)");
    }
}
