package moi3.datamonitor;

import com.lge.mib3oi.dsi.base.ServiceManager;
import de.vw.mib.asl.clientapi.*;
import de.vw.mib.asl.framework.api.dsiproxy.DSIProxyFactory;
import java.lang.invoke.MethodType;
import java.lang.reflect.*;
import java.util.*;
import java.util.concurrent.atomic.AtomicReference;
import org.osgi.framework.ServiceReference;

/** One explicit call per Execute; no polling, replay, background commands or automatic retries. */
final class SetterExecutor {
    private volatile String result="No command executed";
    private volatile String command="";
    private volatile boolean pending,dispatching;private long sent;private volatile long sequence;
    private static final class Command {final SetterCatalog.Entry entry;final String json;final long at=System.nanoTime()/1000000;Command(SetterCatalog.Entry entry,String json){this.entry=entry;this.json=json;}}
    private final AtomicReference<Command> queued=new AtomicReference<Command>();
    String result(){if(pending&&System.nanoTime()/1000000-sent>10000){pending=false;result="No callback within 10 s; request may have executed. No retry sent.";}return command.isEmpty()?result:command+": "+result;}
    boolean busy(){result();return pending||dispatching||queued.get()!=null;}
    void queue(SetterCatalog.Entry entry,String json) {
        if(busy())return;
        if(queued.compareAndSet(null,new Command(entry,json))){command=entry.shortOwner()+"."+entry.name;result="Queued for framework thread";}
    }
    void cancelQueued(){if(queued.getAndSet(null)!=null)result="Cancelled before dispatch";}
    void pump() {
        dispatching=true;
        try {
            Command request=queued.getAndSet(null);if(request==null)return;
            if(System.nanoTime()/1000000-request.at>3000){result="Not dispatched: queued command expired";return;}
            execute(request.entry,request.json);
        }finally{dispatching=false;}
    }
    private static Class<?>[] types(SetterCatalog.Entry entry){return MethodType.fromMethodDescriptorString(entry.descriptor,SetterExecutor.class.getClassLoader()).parameterArray();}
    String describe(SetterCatalog.Entry entry) {
        try {
            StringBuilder out=new StringBuilder(SetterPolicy.hint(entry));
            for(Class<?> type:types(entry))if(type.isEnum())out.append(" | ").append(type.getSimpleName()).append(": ").append(Arrays.toString(type.getEnumConstants()));
            return out.toString();
        }catch(LinkageError|RuntimeException missing){return "Type unavailable: "+missing.getClass().getSimpleName();}
    }
    void execute(SetterCatalog.Entry entry,String json) {
        if(pending){result="Previous command still awaiting response";return;}
        command=entry.shortOwner()+"."+entry.name;
        try {
            String blocked=SetterPolicy.blocked(entry);if(!blocked.isEmpty())throw new IllegalArgumentException(blocked);
            List<?> values=ControlJson.arguments(json);Class<?> owner=Class.forName(entry.owner,false,getClass().getClassLoader());
            Object target,factory=null;
            if("ASL".equals(entry.layer)) {
                ServiceReference reference=ServiceManager.bundleContext.getServiceReference(ASLClientAPIRegistry.class.getName());
                if(reference==null)throw new IllegalStateException("ASL registry unavailable");
                ASLClientAPIRegistry registry=(ASLClientAPIRegistry)ServiceManager.bundleContext.getService(reference);
                Object api=registry.getAPI((Class)owner,0);if(api==null)throw new IllegalStateException("API unavailable");
                target=owner.getMethod("requests").invoke(api);factory=owner.getMethod("factory").invoke(api);
            }else target=null;
            invoke(entry,values,target,factory);
        }catch(Exception|LinkageError error){pending=false;result="ERROR: "+message(error);}
    }
    void invoke(SetterCatalog.Entry entry,List<?> values,Object target,Object factory)throws Exception {
        if(pending)throw new IllegalStateException("Previous command still awaiting response");
        String blocked=SetterPolicy.blocked(entry);if(!blocked.isEmpty())throw new IllegalArgumentException(blocked);
        command=entry.shortOwner()+"."+entry.name;
        Class<?>[] parameters=types(entry);Object[] arguments=new Object[parameters.length];int user=0;long call=++sequence;
        for(int i=0;i<parameters.length;i++) {
            Class<?> type=parameters[i];
            if(ASLClientAPIResponse.class.isAssignableFrom(type))arguments[i]=Proxy.newProxyInstance(type.getClassLoader(),new Class<?>[]{type},(proxy,method,args)->{
                if(method.getDeclaringClass()==Object.class){if(method.getName().equals("toString"))return "ExtendedControlPanelResponse";if(method.getName().equals("hashCode"))return System.identityHashCode(proxy);return proxy==args[0];}
                Integer code=null;if(method.getName().equals("request_finished")&&args!=null&&args.length==1&&args[0] instanceof Number)code=((Number)args[0]).intValue();
                if(method.getName().equals("request_finished_ok"))code=0;if(method.getName().equals("request_finished_error"))code=1;
                if(code!=null&&call==sequence){pending=false;result=response(code);}return null;
            });
            else {if(user>=values.size())throw new IllegalArgumentException("Not enough arguments; expected: "+entry.parameters());arguments[i]=SetterArguments.convert(values.get(user++),type,factory);}
        }
        if(user!=values.size())throw new IllegalArgumentException("Too many arguments; expected: "+entry.parameters());
        SetterPolicy.validate(entry,arguments);
        Class<?> owner=Class.forName(entry.owner,false,getClass().getClassLoader());
        Class<?> contract="ASL".equals(entry.layer)?Class.forName(entry.owner+"$Requests",false,getClass().getClassLoader()):owner;
        Method method=contract.getMethod(entry.name,parameters);
        if("DSI".equals(entry.layer)&&target==null)target=DSIProxyFactory.getDSIProxyAPI().getDSIProxy().getService(null,owner,0);
        if(target==null)throw new IllegalStateException("Setter service unavailable");
        sent=System.nanoTime()/1000000;pending="ASL".equals(entry.layer);result=pending?"Request sent; awaiting API response":"DSI dispatched; state change not confirmed";
        try{method.invoke(target,arguments);}catch(Exception error){pending=false;throw error;}
    }
    private static String response(int code){String[] values={"OK","ERROR","NOT READY","NOT IMPLEMENTED","REJECTED","TIMEOUT","QUEUE FULL"};return "API result: "+(code>=0&&code<values.length?values[code]:"UNKNOWN")+" ("+code+")";}
    private static String message(Throwable error){while(error instanceof InvocationTargetException&&error.getCause()!=null)error=error.getCause();String text=error.getMessage();return text==null?error.getClass().getSimpleName():text;}
}
