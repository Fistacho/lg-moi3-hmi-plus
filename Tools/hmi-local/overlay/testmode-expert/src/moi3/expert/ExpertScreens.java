package moi3.expert;

import com.lge.mib3oi.dsi.base.ServiceManager;
import de.vw.mib.cio.*;
import de.vw.mib.event.*;
import de.vw.mib.animation.control.AnimatedPropertiesAccessor;
import de.vw.mib.viewmanager.internal.ViewHandler;
import de.vw.mib.widgets.*;
import de.vw.mib.widgets.models.*;
import de.vw.mib.widgets.params.ContainerParams;
import java.lang.reflect.*;
import java.nio.file.*;
import java.util.*;
import org.osgi.framework.ServiceReference;

/** Local Testmode integration. Supplier flags, coding and original menus remain intact. */
public final class ExpertScreens {
    private static final boolean FLOATING_LAUNCHER=Boolean.getBoolean("moi3.expert.floatingLauncher");
    static final Set<Handler> handlers=Collections.newSetFromMap(new WeakHashMap<Handler,Boolean>());
    static volatile String requested;
    static Handler active;
    static String provider="";
    static boolean dispatched;
    static long requestedAt;
    public static Object service(String name){ServiceReference reference=ServiceManager.bundleContext.getServiceReference(name);return reference==null?null:ServiceManager.bundleContext.getService(reference);}
    public static void open(String group){requested=group;requestedAt=System.currentTimeMillis();dispatched=false;}
    public static void machine(de.vw.mib.sm.internal.statemachine.TopStatemachine machine){FactoryPages.machine(machine);}
    public static ViewHandler wrap(ViewHandler original,String pkg,String name){
        if(original instanceof Handler)return original;
        return wrapPanel(moi3.ambient.IndividualColor.wrap(original,pkg,name),pkg,name);
    }
    public static ViewHandler wrapPanel(ViewHandler original,String pkg,String name){
        if(original==null||original instanceof Handler)return original;
        String base=name==null?"":name.split("@",2)[0];
        boolean test="generated.de.vw.mib.appui.testmode.internal.view".equals(pkg)&&("Tm".equals(base)||"TESTMODE_MAIN".equals(base));
        boolean systemPackage="generated.de.vw.mib.appui.systemsettings.internal.view".equals(pkg);
        boolean system=systemPackage&&("Ssm".equals(base)||"SYSTEM_SETUP_MAIN".equals(base));
        boolean display=systemPackage&&("Ssd".equals(base)||"SYSTEM_SETUP_DISPLAY".equals(base));
        if(!test&&!system&&!display)return original;
        return new Handler(original,test?"TestMode":"SystemSettings",FLOATING_LAUNCHER&&!display);
    }
    static String provider(String group){return group.equals("ambience")?"moi3.expert.ambience.AmbienceControls":group.equals("cockpit")?"moi3.expert.cockpit.CockpitControls":group.equals("navigation")?"moi3.expert.navigation.NavigationControls":group.equals("screens")?"moi3.expert.screens.ScreenControls":group.startsWith("catalogue.")?"moi3.expert.catalogue.MissingControls":group.startsWith("dsi")?"moi3.expert.dsi.DsiCatalogueControls":"moi3.expert.vehicle.VehicleControls";}
    @SuppressWarnings("unchecked") static List<Control> controls(String group){
        try{
            provider=provider(group);Class<?> type=Class.forName(provider);
            try{type.getMethod("activate",String.class).invoke(null,group);}catch(NoSuchMethodException ignored){}
            if(group.equals("dsi"))return (List<Control>)type.getMethod("sections").invoke(null);
            if(group.startsWith("dsi."))return (List<Control>)type.getMethod("controls",String.class).invoke(null,group.substring(4));
            if(group.startsWith("catalogue."))return (List<Control>)type.getMethod("controls",String.class).invoke(null,group.substring(10));
            List<Control> all=(List<Control>)type.getMethod("controls").invoke(null);List<Control> chosen=new ArrayList<>();
            for(Control control:all)if(group.equals("cockpit")||group.equals("navigation")||group.equals("dsi")||control.id().startsWith(group+"."))chosen.add(control);
            return chosen;
        }catch(Exception failure){System.err.println("[EXPERT SETTINGS] Controls unavailable: "+failure);return Collections.emptyList();}
    }
    static void closeProviders(){if(provider.isEmpty())return;try{Class.forName(provider).getMethod("close").invoke(null);}catch(Exception ignored){}provider="";}
    static void providerTick(){if(provider.isEmpty())return;try{Class.forName(provider).getMethod("tick").invoke(null);}catch(NoSuchMethodException ignored){}catch(Exception e){System.err.println("[EXPERT SETTINGS] "+e);}}
    public static void tick(){
        try{
            FactoryPages.tick();
            if(requested!=null){
                if(active!=null&&active.live){String group=requested;requested=null;active.panel.set_visible(true);active.panel.showGroup(group);}
                else if(!dispatched){CioDictionary dictionary=(CioDictionary)service(CioDictionary.class.getName());CioDispatcher dispatcher=(CioDispatcher)service(CioDispatcher.class.getName());
                    if(dictionary!=null&&dispatcher!=null){CioIntent intent=dictionary.getCioIntent("ShowContent","HMI_TESTMODE");if(intent!=null&&intent.getCioIntentId()!=0){dispatcher.dispatch(intent,null);dispatched=true;}}
                }else FactoryPages.showTestMenu();
                if(System.currentTimeMillis()-requestedAt>90000){System.err.println("[EXPERT SETTINGS] Testmode did not become ready");requested=null;}
            }
            if(active!=null&&active.live){active.backdrop.set_visible(active.panel.is_visible());if(active.panel.is_visible()){providerTick();active.panel.refresh();}}
            // Local preview evidence/request files are never polled or written on the car.
            if(!Boolean.getBoolean("moi3.oncar"))status();
        }catch(Exception error){System.err.println("[EXPERT SETTINGS] "+error);error.printStackTrace();}
    }
    static void status()throws Exception{
        Properties p=new Properties();p.setProperty("visible",Boolean.toString(active!=null&&active.live&&active.panel!=null&&active.panel.is_visible()));
        p.setProperty("host",active==null?"":active.appName);
        if(active!=null&&active.panel!=null){ExpertPanel panel=active.panel;p.setProperty("group",panel.group);p.setProperty("count",Integer.toString(panel.controls.size()));p.setProperty("selected",panel.selected==null?"":panel.selected.id());
            for(Control c:panel.controls){p.setProperty("control."+c.id()+".available",Boolean.toString(c.available()));p.setProperty("control."+c.id()+".status",String.valueOf(c.status()));}}
        p.setProperty("factory",FactoryPages.current());
        Path path=Paths.get(System.getProperty("moi3.local.root","")+"/tmp/expert-settings-status.properties");try(java.io.OutputStream out=Files.newOutputStream(path)){p.store(out,"Local expert settings");}
        Path request=path.resolveSibling("expert-settings-request.properties");
        if(Files.isRegularFile(request)){
            Properties r=new Properties();try(java.io.InputStream in=Files.newInputStream(request)){r.load(in);}Files.delete(request);
            String action=r.getProperty("action","open");
            if(action.equals("open"))open(r.getProperty("group",""));
            else if(action.equals("close")&&active!=null){active.panel.set_visible(false);closeProviders();}
            else if(action.equals("select")&&active!=null&&active.panel.is_visible()){
                String id=r.getProperty("id");int index=Integer.parseInt(r.getProperty("index"));for(Control c:active.panel.controls)if(c.id().equals(id)&&c.available())c.select(index);
            }
        }
    }
    static final class Handler implements ViewHandler {
        final ViewHandler delegate;final String appName;final boolean floatingLauncher;ExpertPanel panel;Container launcher,backdrop;boolean live;
        Handler(ViewHandler delegate,String appName,boolean floatingLauncher){this.delegate=delegate;this.appName=appName;this.floatingLauncher=floatingLauncher;handlers.add(this);}
        public String getName(){return delegate.getName();}public ViewModel getView(){return delegate.getView();}
        public void create(){delegate.create();}
        public void setup(){delegate.setup();panel=new ExpertPanel(()->{panel.set_visible(false);closeProviders();});panel.set_visible(false);
            ContainerParams background=new ContainerParams();background.x=0;background.y=65;background.width=190;background.height=520;background.layoutable=false;
            backdrop=new Container();backdrop.init(background,"ExpertSettingsLeftBackground",0);backdrop.setUI(new ExpertPanel.UI());backdrop.setChildren(new WidgetModel[0]);backdrop.set_visible(false);
            ViewModel view=getView();WidgetModel[] original=view.getChildren(),next=Arrays.copyOf(original,original.length+(floatingLauncher?3:2));
            int first=original.length;
            if(floatingLauncher){
                ContainerParams p=new ContainerParams();p.x=1180;p.y=65;p.width=360;p.height=55;p.layoutable=false;
                launcher=new Container();launcher.init(p,"TestmodeExpertSettingsLink",0);launcher.setUI(new ExpertPanel.UI());launcher.setChildren(new WidgetModel[]{ExpertPanel.text("Launch","Expert settings",12,6,335,45,26)});
                next[first++]=launcher;
            }
            next[first]=backdrop;next[first+1]=panel;view.setChildren(next);
        }
        public void init(boolean reset){delegate.init(reset);}
        public void activate(){delegate.activate();live=true;active=this;}
        public void deactivate(){live=false;if(panel!=null){panel.set_visible(false);panel.menu();}if(backdrop!=null)backdrop.set_visible(false);closeProviders();if(active==this)active=null;delegate.deactivate();}
        public void deinit(){delegate.deinit();}public void teardown(){delegate.teardown();panel=null;launcher=null;backdrop=null;}
        public void destroy(){handlers.remove(this);delegate.destroy();}
        public boolean consumeEvent(HMIEvent event){return delegate.consumeEvent(event);}
        public boolean consumeEvent(TouchEvent event){
            if(live&&panel!=null&&panel.is_visible()){if(event.getType()==TouchEvent.DRAG)panel.slider(event.getX()-190,event.getY()-65);if(event.getType()==TouchEvent.CLICK){if(event.getX()<190&&event.getY()>=65&&event.getY()<185)panel.action(1200,15);else panel.action(event.getX()-190,event.getY()-65);}return true;}
            if(floatingLauncher&&live&&event.getX()>=1180&&event.getY()>=65&&event.getY()<120){if(event.getType()==TouchEvent.CLICK){panel.menu();panel.set_visible(true);backdrop.set_visible(true);}return true;}
            return delegate.consumeEvent(event);
        }
        public boolean isFastAccessible(){return delegate.isFastAccessible();}public AnimatedPropertiesAccessor getAnimatedPropertiesAccessor(){return delegate.getAnimatedPropertiesAccessor();}
    }
}
