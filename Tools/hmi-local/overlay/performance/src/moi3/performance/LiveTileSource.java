package moi3.performance;

import java.lang.reflect.Method;
import java.util.Map;

/** Optional module integration: no dependency, new subscriptions, files or control calls. */
final class LiveTileSource {
    static final boolean PRESENT=LiveTileSource.class.getResource("/moi3/datamonitor/TileFeed.class")!=null;
    private static Method snapshot;
    static volatile Map<?,?> dialFeed=java.util.Collections.emptyMap();
    private static Method request;
    private static long retry;
    private static final LastTileReadings history=new LastTileReadings();
    private LiveTileSource(){}
    static void visible(java.util.Set<String> ids) {
        if(!PRESENT)return;
        try {
            if(request==null)request=Class.forName("moi3.datamonitor.TileFeed").getMethod("request",String.class,String[].class);
            request.invoke(null,"tiles",ids.toArray(new String[ids.size()]));
        }catch(Exception ignored){}catch(LinkageError ignored){}
    }
    /** Refresh cached readings on the fast path. The slow path binds TileFeed. */
    static void refreshDial() {
        Method method=snapshot;
        if(method==null)return;
        try {
            Object value=method.invoke(null);
            if(value instanceof Map)dialFeed=history.present((Map<?,?>)value);
        }catch(Exception ignored){}catch(LinkageError ignored){}
    }
    static PerformanceValues read(boolean onCar) {
        if(!PRESENT)return PerformanceValues.unavailable("Data unavailable");
        try {
            if(snapshot==null) {
                long now=System.nanoTime()/1000000;
                if(now<retry)return PerformanceValues.unavailable("Data unavailable");
                retry=now+5000;
                snapshot=Class.forName("moi3.datamonitor.TileFeed").getMethod("snapshot");
            }
            Object value=snapshot.invoke(null);
            if(value instanceof Map)dialFeed=history.present((Map<?,?>)value);
        }catch(Exception | LinkageError ignored){}
        return PerformanceValues.fromFeed(dialFeed,onCar);
    }
}
