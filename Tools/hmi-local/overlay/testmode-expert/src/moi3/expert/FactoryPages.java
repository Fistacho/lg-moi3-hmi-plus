package moi3.expert;

import de.vw.mib.cio.*;
import de.vw.mib.sm.internal.statemachine.*;
import de.vw.mib.widgets.models.*;
import java.lang.reflect.*;
import java.util.*;

/** Routes the three shipped preview pages through Testmode without enabling their feature flags. */
final class FactoryPages {
    static final Map<String,TopStatemachine> machines=new HashMap<>();
    static String pending="",shown="";static int targetState;
    static Object host,sourceUi;static String hostArea;
    static boolean bound,carStarted,testRequested,sawFactoryView;static long deadline,lastShow;
    static void machine(TopStatemachine m){if(m.isKind(1)&&m.getEnvironment()!=null)machines.put(m.getEnvironment().getAppInstance().getAppName(),m);}
    static Field field(Class<?> type,String name)throws Exception{for(Class<?> c=type;c!=null;c=c.getSuperclass())try{Field f=c.getDeclaredField(name);f.setAccessible(true);return f;}catch(NoSuchFieldException ignored){}throw new NoSuchFieldException(name);}
    static Method method(Class<?> type,String name,Class<?>... arguments)throws Exception{for(Class<?> c=type;c!=null;c=c.getSuperclass())try{Method m=c.getDeclaredMethod(name,arguments);m.setAccessible(true);return m;}catch(NoSuchMethodException ignored){}throw new NoSuchMethodException(name);}
    static void dispatch(String content){CioDictionary d=(CioDictionary)ExpertScreens.service(CioDictionary.class.getName());CioDispatcher out=(CioDispatcher)ExpertScreens.service(CioDispatcher.class.getName());if(d!=null&&out!=null){CioIntent i=d.getCioIntent("ShowContent",content);if(i!=null&&i.getCioIntentId()!=0)out.dispatch(i,null);}}
    static void open(String page){
        pending=page;shown="";deadline=System.currentTimeMillis()+90000;bound=carStarted=testRequested=sawFactoryView=false;
        if(ExpertScreens.active!=null)ExpertScreens.active.panel.set_visible(false);ExpertScreens.closeProviders();
    }
    static void showTestMenu()throws Exception{
        TopStatemachine m=machines.get("TestMode");if(m==null||System.currentTimeMillis()-lastShow<3000)return;
        Object ui=m.getEnvironment().getUiService();Object areas=field(ui.getClass(),"hostScreenAreaController").get(ui);
        if(!(Boolean)method(areas.getClass(),"isVisibilityGranted",String.class).invoke(areas,"Main"))return;
        Object env=m.getEnvironment();List<?> views=(List<?>)field(env.getClass(),"longViewNames").get(env);int index=views.indexOf("TESTMODE_MAIN");
        if(index>=0){m.getEnvironment().showView(m.getId(),index,true,de.vw.mib.sm.DdpHandler.noLocalDdpHandling());lastShow=System.currentTimeMillis();}
    }
    static void tick()throws Exception{
        TopStatemachine car=machines.get("CarSetup");
        if(!shown.isEmpty()){
            String view=current();if(view.startsWith("CARSETUP_")&&!view.equals("CARSETUP_MAIN_V2"))sawFactoryView=true;
            if(sawFactoryView&&view.equals("CARSETUP_MAIN_V2")){restore();return;}
        }
        if(pending.isEmpty())return;
        if(System.currentTimeMillis()>deadline){System.err.println("[EXPERT FACTORY] Page unavailable: "+pending);pending="";return;}
        if(car==null){if(!carStarted){dispatch("HMI_CAR");carStarted=true;}return;}
        if(!testRequested){dispatch("HMI_TESTMODE");testRequested=true;return;}
        TopStatemachine test=machines.get("TestMode");if(test==null)return;
        if(!bound){
            sourceUi=test.getEnvironment().getUiService();Object target=car.getEnvironment().getUiService();
            host=field(sourceUi.getClass(),"hostAppUIController").get(sourceUi);if(host==null)return;
            Object areas=field(sourceUi.getClass(),"hostScreenAreaController").get(sourceUi);
            hostArea=(String)method(areas.getClass(),"getHostScreenAreaForLayerLabel",String.class).invoke(areas,"Main");
            method(host.getClass(),"bindHostedAppToScreenArea",String.class,String.class,target.getClass()).invoke(host,"Main",hostArea,target);bound=true;return;
        }
        targetState=pending.equals("smartlight")?33:pending.equals("roof")?40:41;
        StatemachineDataAccess data=car.getStatemachineDataAccess();short root=data.getTopStatemachines_SsmPathRoot()[car.getId()],path=-1;
        for(short p=0;p<data.getSsmPaths_size();p++){if(data.getSubIds()[data.getSsmPaths_SubIdx()[p]]!=0)continue;for(short a=p;a>=0;a=data.getSsmPaths_Parent()[a])if(a==root){path=p;break;}if(path>=0)break;}
        if(path<0)throw new IllegalStateException("CarSetup page state machine is absent");
        String requested=pending;pending="";car.restoreState(path,(short)targetState);shown=requested;
        System.err.println("[EXPERT FACTORY] Open "+requested+" state="+car.getCurrentState());
    }
    static void restore()throws Exception{
        shown="";pending="";
        if(host!=null&&sourceUi!=null)method(host.getClass(),"bindHostedAppToScreenArea",String.class,String.class,sourceUi.getClass()).invoke(host,"Main",hostArea,sourceUi);
        bound=false;lastShow=0;showTestMenu();ExpertScreens.open("");
    }
    static String current(){
        try{Object desktop=ExpertScreens.service("de.vw.mib.desktop.DesktopManager");if(desktop==null)return "";Method screen=method(desktop.getClass(),"getScreen");return find(screen.invoke(desktop));}catch(Exception e){return "";}
    }
    static String find(Object widget){
        if(widget instanceof WidgetModel){String n=((WidgetModel)widget).get_name();if(n.equals("CARSETUP_MAIN_V2")||n.equals("CARSETUP_SMARTLIGHT")||n.equals("CARSETUP_ROOF")||n.equals("CARSETUP_SEATS_VIEW"))return n;}
        if(widget instanceof ContainerModel)for(Object child:((ContainerModel)widget).getChildren()){String n=find(child);if(!n.isEmpty())return n;}return "";
    }
}
