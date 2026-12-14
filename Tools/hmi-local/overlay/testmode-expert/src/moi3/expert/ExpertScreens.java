package moi3.expert;

import com.lge.mib3oi.dsi.base.ServiceManager;
import de.vw.mib.cio.CioDictionary;
import de.vw.mib.cio.CioDispatcher;
import de.vw.mib.cio.CioIntent;
import de.vw.mib.viewmanager.internal.ViewHandler;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Properties;
import moi3.performance.HmiPlusSettings;
import moi3.performance.NativeExpertMenu;
import org.osgi.framework.ServiceReference;

/** Optional Expert model and local preview routing into the native System Settings menu. */
public final class ExpertScreens {
    private static volatile String requested;
    private static long requestedAt;
    private static boolean dispatched,homeRequested;
    private static String provider="";
    static ExpertPanel active;

    public static Object service(String name) {
        if(ServiceManager.bundleContext==null)return null;
        ServiceReference reference=ServiceManager.bundleContext.getServiceReference(name);
        return reference==null?null:ServiceManager.bundleContext.getService(reference);
    }

    public static void open(String group) {
        requestedAt=System.currentTimeMillis();
        dispatched=false;
        homeRequested=false;
        requested=group;
    }

    public static NativeExpertMenu.Model createMenu(){return new ExpertPanel();}

    public static void machine(de.vw.mib.sm.internal.statemachine.TopStatemachine machine){FactoryPages.machine(machine);}

    public static ViewHandler wrap(ViewHandler original,String pkg,String name){return moi3.ambient.IndividualColor.wrap(original,pkg,name);}

    private static String provider(String group) {
        if(group.equals("ambience"))return "moi3.expert.ambience.AmbienceControls";
        if(group.equals("cockpit"))return "moi3.expert.cockpit.CockpitControls";
        if(group.equals("navigation"))return "moi3.expert.navigation.NavigationControls";
        if(group.equals("screens"))return "moi3.expert.screens.ScreenControls";
        if(group.startsWith("catalogue."))return "moi3.expert.catalogue.MissingControls";
        if(group.startsWith("dsi"))return "moi3.expert.dsi.DsiCatalogueControls";
        return "moi3.expert.vehicle.VehicleControls";
    }

    @SuppressWarnings("unchecked") static List<Control> controls(String group) {
        try {
            provider=provider(group);
            Class<?> type=Class.forName(provider);
            try{type.getMethod("activate",String.class).invoke(null,group);}catch(NoSuchMethodException ignored){}
            if(group.equals("dsi"))return (List<Control>)type.getMethod("sections").invoke(null);
            if(group.startsWith("dsi."))return (List<Control>)type.getMethod("controls",String.class).invoke(null,group.substring(4));
            if(group.startsWith("catalogue."))return (List<Control>)type.getMethod("controls",String.class).invoke(null,group.substring(10));
            List<Control> all=(List<Control>)type.getMethod("controls").invoke(null);
            if(group.equals("cockpit")||group.equals("navigation"))return all;
            List<Control> chosen=new ArrayList<>();
            for(Control control:all)if(control.id().startsWith(group+"."))chosen.add(control);
            return chosen;
        }catch(Exception failure){System.err.println("[EXPERT SETTINGS] Controls unavailable: "+failure);return Collections.emptyList();}
    }

    static void closeProviders() {
        if(provider.isEmpty())return;
        try{Class.forName(provider).getMethod("close").invoke(null);}catch(Exception ignored){}
        provider="";
    }

    private static void providerTick() {
        if(provider.isEmpty())return;
        try{Class.forName(provider).getMethod("tick").invoke(null);}
        catch(NoSuchMethodException ignored){}
        catch(Exception failure){System.err.println("[EXPERT SETTINGS] "+failure);}
    }

    public static void tick() {
        try {
            FactoryPages.tick();
            if(requested!=null)openRequested();
            if(active!=null){providerTick();active.refresh();}
            if(!Boolean.getBoolean("moi3.oncar"))status();
        }catch(Exception failure){System.err.println("[EXPERT SETTINGS] "+failure);failure.printStackTrace();}
    }

    private static void openRequested() {
        if(HmiPlusSettings.showExpertMenu(requested)){requested=null;return;}
        if(System.currentTimeMillis()-requestedAt>90000) {
            System.err.println("[EXPERT SETTINGS] System settings did not become ready");
            requested=null;
            return;
        }
        if(HmiPlusSettings.mainSettingsActive()) {
            if(!homeRequested)homeRequested=HmiPlusSettings.showHomeForExpert();
            return;
        }
        if(dispatched)return;
        CioDictionary dictionary=(CioDictionary)service(CioDictionary.class.getName());
        CioDispatcher dispatcher=(CioDispatcher)service(CioDispatcher.class.getName());
        if(dictionary==null||dispatcher==null)return;
        CioIntent intent=dictionary.getCioIntent("ShowContent","HMI_SYSTEMSETUP");
        if(intent!=null&&intent.getCioIntentId()!=0&&intent.isAvailable()) {
            dispatched=true;
            dispatcher.dispatch(intent,null);
        }
    }

    private static void status()throws Exception {
        Properties status=new Properties();
        status.setProperty("visible",Boolean.toString(active!=null));
        status.setProperty("host",HmiPlusSettings.systemSettingsActive()?"SystemSettings":"");
        if(active!=null) {
            status.setProperty("group",active.group);
            status.setProperty("count",Integer.toString(active.controls.size()));
            status.setProperty("selected",active.selected==null?"":active.selected.id());
            for(Control control:active.controls) {
                status.setProperty("control."+control.id()+".available",Boolean.toString(control.available()));
                status.setProperty("control."+control.id()+".status",String.valueOf(control.status()));
            }
        }
        status.setProperty("factory",FactoryPages.current());
        Path path=Paths.get(System.getProperty("moi3.local.root","")+"/tmp/expert-settings-status.properties");
        try(OutputStream out=Files.newOutputStream(path)){status.store(out,"Local expert settings");}
        Path request=path.resolveSibling("expert-settings-request.properties");
        if(!Files.isRegularFile(request))return;
        Properties command=new Properties();
        try(InputStream in=Files.newInputStream(request)){command.load(in);}
        Files.delete(request);
        String action=command.getProperty("action","open");
        if(action.equals("open"))open(command.getProperty("group",""));
        else if(action.equals("close"))HmiPlusSettings.closeExpertMenu();
        else if(action.equals("select")&&active!=null)active.previewDraft(command.getProperty("id"),Integer.parseInt(command.getProperty("index")));
    }
}
