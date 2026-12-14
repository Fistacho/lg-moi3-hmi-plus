package moi3.oncar;

import com.lge.mib3oi.dsi.base.ServiceManager;
import de.vw.mib.event.dispatcher.FrameworkEventDispatcher;
import java.util.concurrent.atomic.AtomicBoolean;
import org.osgi.framework.ServiceReference;

/** Poll readiness off-thread; perform all extension/widget work on the HMI event thread. */
final class OnCarPump {
    private final AtomicBoolean queued=new AtomicBoolean();
    private volatile boolean disabled;
    private final ModuleRegistry modules;
    OnCarPump(ModuleRegistry modules){this.modules=modules;}
    private void fail(Throwable error) {
        disabled=true;
        System.err.println("[ONCAR] Further extension ticks disabled: "+error);
        error.printStackTrace();
    }
    void tick() {
        if(disabled || queued.get())return;
        try {
            if(ServiceManager.bundleContext==null)return;
            ServiceReference reference=ServiceManager.bundleContext.getServiceReference(FrameworkEventDispatcher.class.getName());
            if(reference==null)return;
            FrameworkEventDispatcher dispatcher=(FrameworkEventDispatcher)ServiceManager.bundleContext.getService(reference);
            if(dispatcher==null || !queued.compareAndSet(false,true))return;
            dispatcher.invoke(()->{
                try {modules.tick();}
                catch(Throwable error){fail(error);}
                finally {queued.set(false);}
            });
        } catch(Throwable error) {queued.set(false);fail(error);}
    }
}
