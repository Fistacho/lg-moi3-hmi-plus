package moi3.oncar;

import de.vw.mib.MIBMain;
import java.util.Timer;
import java.util.TimerTask;
import java.nio.file.Paths;

/** Experimental bootstrap: retain supplier main, add an opt-in event-thread pump. */
public final class OnCarMain {
    private OnCarMain() {}
    public static void main(String[] args) throws Exception {
        if(args.length==4&&"--discover".equals(args[0])) {
            ModuleDiscovery.main(new String[]{args[1],args[2],args[3]});return;
        }
        if(args.length==1 && "--self-test".equals(args[0])) {
            ClassLoader loader=OnCarMain.class.getClassLoader();
            ModuleRegistry.load(Paths.get(System.getProperty("moi3.oncar.modules")));
            String[] types={"de.vw.mib.event.dispatcher.FrameworkEventDispatcher"};
            for(String name:types) {
                Class<?> type=Class.forName(name,false,loader);
                System.out.println("[ONCAR SELFTEST] "+name+" "+type.getResource("/"+name.replace('.','/')+".class"));
            }
            System.out.println("[ONCAR SELFTEST] Java="+System.getProperty("java.version")+
                " arch="+System.getProperty("os.arch")+"; no HMI started or vehicle data requested");
            return;
        }
        // Preserve the factory startup and arguments. MIBMain starts MAIN_THREAD and returns.
        MIBMain.main(args);
        if(!Boolean.getBoolean("moi3.oncar.enabled"))return;
        try {
            System.setProperty("moi3.oncar","true");
            final OnCarPump pump=new OnCarPump(ModuleRegistry.load(Paths.get(System.getProperty("moi3.oncar.modules"))));
            Timer timer=new Timer("MOI3-oncar-extension",true);
            timer.schedule(new TimerTask(){public void run(){pump.tick();}},1000L,1000L);
            System.err.println("[ONCAR] Factory main delegated; extension pump enabled");
        } catch(Throwable error) {
            System.err.println("[ONCAR] Extension bootstrap disabled: "+error);
        }
    }
}
