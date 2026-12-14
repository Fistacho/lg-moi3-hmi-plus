package moi3.offroadmonitor;

import com.lge.mib3oi.dsi.base.ServiceManager;
import de.vw.mib.event.dispatcher.FrameworkEventDispatcher;
import java.util.Timer;
import java.util.TimerTask;
import java.util.concurrent.atomic.AtomicBoolean;
import org.osgi.framework.ServiceReference;

/** ~10 Hz screen refresh while the monitor is visible; the 1 s module tick stays the slow path. A failure disables only this path. */
final class FastTick {
    static final long PERIOD_MS=100;
    private static final AtomicBoolean queued=new AtomicBoolean();
    private static Timer timer;
    private static volatile boolean disabled;
    private static volatile Runnable work;
    private FastTick(){}
    static synchronized void want(boolean wanted,Runnable task) {
        work=task;
        if(disabled)wanted=false;
        if(wanted&&timer==null){timer=new Timer("moi3-monitor-fast",true);timer.schedule(new TimerTask(){public void run(){post();}},PERIOD_MS,PERIOD_MS);}
        else if(!wanted&&timer!=null){timer.cancel();timer=null;}
    }
    static synchronized boolean running(){return timer!=null;}
    private static void post() {
        if(disabled||queued.get())return;
        try {
            if(ServiceManager.bundleContext==null)return;
            ServiceReference reference=ServiceManager.bundleContext.getServiceReference(FrameworkEventDispatcher.class.getName());
            if(reference==null)return;
            FrameworkEventDispatcher dispatcher=(FrameworkEventDispatcher)ServiceManager.bundleContext.getService(reference);
            if(dispatcher==null||!queued.compareAndSet(false,true))return;
            dispatcher.invoke(new Runnable(){public void run(){
                try{Runnable task=work;if(task!=null)task.run();}
                catch(Throwable error){fail(error);}
                finally{queued.set(false);}
            }});
        } catch(Throwable error){queued.set(false);fail(error);}
    }
    private static void fail(Throwable error) {
        disabled=true;
        System.err.println("[MONITOR] fast refresh disabled (1 Hz tick continues): "+error);
        want(false,null);
    }
}
