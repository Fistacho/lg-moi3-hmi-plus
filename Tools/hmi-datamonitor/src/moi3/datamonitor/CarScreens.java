package moi3.datamonitor;
import de.vw.mib.app.framework.assembly.*;
import de.vw.mib.configuration.internal.CioIntentDataImpl;
import java.lang.reflect.*;
import java.util.*;
import java.io.*;

/** Assembly metadata and native CarDesktop routing for separately installed screens. */
public final class CarScreens {
 private static final Map<String,NativeCarScreenGate> gates=new HashMap<String,NativeCarScreenGate>();
 private static final Set<Integer> slots=new HashSet<Integer>();
 private static Object router;private static int lastSlot=-1;
 static Field field(Class<?> c,String name)throws Exception{for(;c!=null;c=c.getSuperclass())try{Field f=c.getDeclaredField(name);f.setAccessible(true);return f;}catch(NoSuchFieldException e){}throw new NoSuchFieldException(name);}
 public static void expand(Object provider){try{
  Map<String,AppDefinitionData> apps=(Map<String,AppDefinitionData>)field(provider.getClass(),"appIdentifier2AppDefinitionDataImpl").get(provider);
  AppDefinitionData host=null,template=null;Set<Integer> ids=new HashSet<Integer>();
  for(AppDefinitionData a:apps.values()){ids.add(a.getUniqueId());if(a.getAppName().equals("CarDesktop"))host=a;if(a.getAppName().equals("CarBoardComputer"))template=a;}
  if(host==null||template==null)throw new IllegalStateException("CarDesktop templates missing");
  List<AppDefinitionData> added=new ArrayList<AppDefinitionData>();
  for(String resource:new String[]{"moi3/sportmonitor/car-screen.properties","moi3/offroadmonitor/car-screen.properties"}){
   Properties p=new Properties();try(InputStream in=ClassLoader.getSystemResourceAsStream(resource)){if(in==null)continue;p.load(in);}
   final String name=p.getProperty("app");final int uid=("moi3:car-screen:"+name).hashCode();if(!ids.add(uid))throw new IllegalStateException("Screen identity collision");
   final AppDefinitionData original=template;final String[] condition={"guiReady"};
   AppDefinitionData app=(AppDefinitionData)Proxy.newProxyInstance(AppDefinitionData.class.getClassLoader(),new Class<?>[]{AppDefinitionData.class},(self,m,args)->{
    String n=m.getName();
    if(n.equals("hashCode"))return System.identityHashCode(self);if(n.equals("equals"))return self==args[0];
    if(n.equals("getAppName")||n.equals("getAppInstanceName"))return name;
    if(n.equals("getUniqueId"))return uid;if(n.equals("getAppInstanceId"))return 0;
    if(n.equals("getAppAdapterClassName"))return "moi3.datamonitor.NativeCarScreenAdapter";
    if(n.equals("getFeatureFlagId"))return -1;
    if(n.equals("getStartCondition"))return condition[0];if(n.equals("setStartCondition")){condition[0]=(String)args[0];return null;}
    if(n.equals("getCioIntents")){
     for(CioIntentData c:original.getCioIntents())if("BindHostedApp".equals(c.getCioIntentClass().getName()))
      return new CioIntentData[]{new CioIntentDataImpl((AppDefinitionData)self,c.getActionId(),c.getCioName(),c.getCioIntentClass(),c.getCioVisualizations(),c.getIntentName(),-1,c.getRank(),c.getUsage(),c.getForwardedCioIntentClassName(),c.getForwardedUsageName())};
     throw new IllegalStateException("Factory BindHostedApp template missing");
    }
    if(n.equals("getIncludeApps"))return new IncludeAppDefinitionData[0];
    if(n.equals("getMandatoryHostedApps")||n.equals("getOptionalHostedApps")||n.equals("getManagedHostedApps"))return new AppDefinitionData[0];
    if(n.equals("getProvidedContent"))return Collections.singletonMap("Main",p.getProperty("content"));
    if(n.equals("getProvidedScreenAreas")||n.equals("getProvidedScreenAreasWithLifecycleLinkedToVisibility")||n.equals("getPopupContexts")||n.equals("getPopupEsamExclusions"))return new String[0];
    if(n.equals("getUsedScreenAreas"))return Collections.singletonMap("Main","ScreenArea_CarDesktopMain");
    try{return m.invoke(original,args);}catch(InvocationTargetException e){throw e.getCause();}
   });
   added.add(app);slots.add(Integer.parseInt(p.getProperty("slot")));System.err.println("[CAR SCREENS] Added hosted app "+name);
  }
  if(!added.isEmpty()){Field f=field(host.getClass(),"optionalHostedApps");AppDefinitionData[] old=(AppDefinitionData[])f.get(host);List<AppDefinitionData> next=new ArrayList<AppDefinitionData>(Arrays.asList(old));next.addAll(added);f.set(host,next.toArray(new AppDefinitionData[next.size()]));}
 }catch(Exception e){throw new IllegalStateException("Native car screen assembly failed",e);}}
 public static boolean onPressed(Object handler,int index){router=handler;if(!slots.contains(index)){if(index>=0)lastSlot=-1;return false;}lastSlot=index;try{
  Method m=handler.getClass().getDeclaredMethod("requestCarDesktopChildApp",int.class);m.setAccessible(true);m.invoke(handler,index);return true;
 }catch(Exception e){throw new IllegalStateException("Native screen routing failed",e);}}
 public static boolean onEntry(Object handler){if(!slots.contains(lastSlot))return false;return onPressed(handler,lastSlot);}
 public static void drivingData(){if(router!=null)try{router.getClass().getMethod("_mda_setPressedButtonIndex",int.class).invoke(router,0);}catch(Exception e){throw new IllegalStateException(e);}}
 static void register(String name,NativeCarScreenGate gate){gates.put(name,gate);}
 public static NativeCarScreenGate gate(String name){return gates.get(name);}
 public static boolean visible(String name){NativeCarScreenGate g=gates.get(name);return g!=null&&g.visible();}
}
