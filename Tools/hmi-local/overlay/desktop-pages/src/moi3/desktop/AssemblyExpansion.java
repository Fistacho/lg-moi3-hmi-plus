package moi3.desktop;

import de.vw.mib.app.framework.assembly.*;
import de.vw.mib.configuration.internal.CioIntentDataImpl;
import java.lang.reflect.*;
import java.util.*;

/** Expand app metadata before the framework constructs any app instances. */
public final class AssemblyExpansion {
    private static Field field(Class<?> type,String name)throws Exception{for(Class<?> c=type;c!=null;c=c.getSuperclass())try{Field f=c.getDeclaredField(name);f.setAccessible(true);return f;}catch(NoSuchFieldException ignored){}throw new NoSuchFieldException(name);}
    public static void expand(Object provider){
        try{
            Map<String,AppDefinitionData> apps=(Map<String,AppDefinitionData>)field(provider.getClass(),"appIdentifier2AppDefinitionDataImpl").get(provider);
            List<String> keys=new ArrayList<String>(apps.keySet());Collections.sort(keys);
            Map<AppDefinitionData,List<AppDefinitionData>> extra=new IdentityHashMap<AppDefinitionData,List<AppDefinitionData>>();
            Set<Integer> ids=new HashSet<Integer>();for(AppDefinitionData app:apps.values())collectIds(app,ids);
            Map<String,AppDefinitionData> additions=new LinkedHashMap<String,AppDefinitionData>();
            for(String key:keys){AppDefinitionData app=apps.get(key);
                if(!"HostedApp".equals(app.getAppType())||!app.getAppName().startsWith("SEAT-")||!app.getAppName().endsWith("Tile")||!app.getAppInstanceName().endsWith("_5"))continue;
                List<AppDefinitionData> clones=new ArrayList<AppDefinitionData>();
                for(int slot=6;slot<9;slot++){AppDefinitionData copy=copy(app,slot,true,new IdentityHashMap<AppDefinitionData,AppDefinitionData>(),ids);clones.add(copy);additions.put(key.substring(0,key.length()-1)+slot,copy);}
                extra.put(app,clones);
            }
            if(extra.isEmpty())throw new IllegalStateException("Factory tile templates missing");
            int attached=0;
            for(String key:keys){AppDefinitionData app=apps.get(key);for(String name:new String[]{"mandatoryHostedApps","optionalHostedApps","managedHostedApps"}){
                Field f=field(app.getClass(),name);AppDefinitionData[] original=(AppDefinitionData[])f.get(app);if(original==null)continue;
                List<AppDefinitionData> expanded=new ArrayList<AppDefinitionData>(Arrays.asList(original));
                for(AppDefinitionData hosted:original)if(extra.containsKey(hosted)){expanded.addAll(extra.get(hosted));attached+=extra.get(hosted).size();}
                if(expanded.size()!=original.length)f.set(app,expanded.toArray(new AppDefinitionData[expanded.size()]));
            }}
            if(attached==0)throw new IllegalStateException("Factory hosting references missing");
            apps.putAll(additions);moi3.ui.TileSlots.enableNineSlots();System.err.println("[TILE EXTENDER] Added "+additions.size()+" independent hosted app definitions for slots 6..8");
        }catch(Exception failure){throw new IllegalStateException("Nine-slot assembly expansion failed",failure);}
    }
    private static void collectIds(AppDefinitionData app,Set<Integer> ids){if(app==null)return;ids.add(app.getUniqueId());for(IncludeAppDefinitionData child:app.getIncludeApps())collectIds(child,ids);}
    private static AppDefinitionData copy(final AppDefinitionData original,final int slot,final boolean root,final Map<AppDefinitionData,AppDefinitionData> cache,Set<Integer> ids){
        if(cache.containsKey(original))return cache.get(original);
        final int uid=("moi3:desktop9:"+original.getUniqueId()+":"+slot).hashCode();if(!ids.add(uid))throw new IllegalArgumentException("App identity collision: "+uid);
        Class<?> contract=original instanceof IncludeAppDefinitionData?IncludeAppDefinitionData.class:AppDefinitionData.class;
        final String[] start={original.getStartCondition()};
        AppDefinitionData proxy=(AppDefinitionData)Proxy.newProxyInstance(AppDefinitionData.class.getClassLoader(),new Class<?>[]{contract},(self,method,args)->{
            String name=method.getName();
            if(name.equals("getUniqueId"))return uid;
            if(name.equals("hashCode"))return System.identityHashCode(self);
            if(name.equals("equals"))return self==args[0];
            if(name.equals("getAppInstanceId")&&root)return slot;
            if(name.equals("getAppInstanceName")&&root)return original.getAppInstanceName().replaceFirst("_5$","_"+slot);
            if(name.equals("getStartCondition"))return start[0];
            if(name.equals("setStartCondition")){start[0]=(String)args[0];return null;}
            if(name.equals("getIncludeApps")){IncludeAppDefinitionData[] children=original.getIncludeApps(),result=new IncludeAppDefinitionData[children.length];for(int i=0;i<children.length;i++)result[i]=(IncludeAppDefinitionData)copy(children[i],slot,false,cache,ids);return result;}
            if(name.equals("getCioIntents")){
                CioIntentData[] source=original.getCioIntents(),result=new CioIntentData[source.length];
                for(int i=0;i<source.length;i++){CioIntentData c=source[i];if(c==null)continue;String intent=c.getIntentName();if(intent!=null)intent=intent.replaceFirst("_5$","_"+slot);
                    result[i]=new CioIntentDataImpl((AppDefinitionData)self,c.getActionId(),c.getCioName(),c.getCioIntentClass(),c.getCioVisualizations(),intent,c.getFeatureFlagId(),c.getRank(),c.getUsage(),c.getForwardedCioIntentClassName(),c.getForwardedUsageName());}
                return result;
            }
            try{return method.invoke(original,args);}catch(InvocationTargetException failure){throw failure.getCause();}
        });cache.put(original,proxy);return proxy;
    }
}
