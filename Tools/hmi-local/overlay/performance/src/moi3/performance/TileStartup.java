package moi3.performance;

import java.util.Collection;
import java.util.Map;

/** Loading is per hosted page and survives the FlowList replacing its painted clone. */
final class TileStartup {
    static final long WAIT_MS=10000;
    enum State { LOADING, READY, UNAVAILABLE }

    private State state=State.LOADING;
    private long deadline=-1;

    State state(){return state;}

    void observe(boolean ready,boolean canWait,long paintedAt){
        if(ready){state=State.READY;return;}
        if(state!=State.LOADING)return;
        if(!canWait){state=State.UNAVAILABLE;return;}
        // Setup can use cached data. Only a genuinely visible page starts the wait.
        if(paintedAt<0)return;
        if(deadline<0)deadline=paintedAt+WAIT_MS;
        if(paintedAt>=deadline)state=State.UNAVAILABLE;
    }

    static boolean canWait(Map<?,?> feed,Collection<String> primary,boolean requireAll){
        for(String id:primary){
            boolean supported=!"UNSUPPORTED".equals(feed.get(id+".state"))&&
                !"false".equals(feed.get(id+".supported"));
            if(supported!=requireAll)return supported;
        }
        return requireAll;
    }

    static boolean waiting(Map<?,?> feed,Collection<String> primary){
        if(primary.isEmpty())return false;
        for(String id:primary){
            Object state=feed.get(id+".state");
            if(state!=null&&!"WAITING".equals(state)&&!"NOT SUBSCRIBED".equals(state))return false;
        }
        return true;
    }
}
