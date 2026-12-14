package moi3.datamonitor;

import de.vw.mib.rsi.RsiSubscription;
import de.vw.mib.rsi.framework.lowlevel.*;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;
import moi3.datamonitor.RsiVehicleDecoder.Decoded;
import moi3.datamonitor.RsiVehicleDecoder.Spec;
import static moi3.datamonitor.RsiVehicleDecoder.SPECS;
import static moi3.datamonitor.RsiVehicleDecoder.decode;

/** Visible-only RSI bindings for the {@link RsiVehicleDecoder} ids: one subscription per demanded id, one initial read, no polling. */
final class RsiVehicleSources {
    static final String[] IDS=RsiVehicleDecoder.IDS;
    // ---- subscriptions ---------------------------------------------------------------------------------------------
    private final SignalBook book;private final Supplier<RsiAccess> access;
    private final Map<String,Binding> bindings=new ConcurrentHashMap<String,Binding>();
    private final Map<String,Long> retry=new HashMap<String,Long>();
    RsiVehicleSources(SignalBook book){this(book,()->(RsiAccess)DataMonitor.service(RsiAccess.class.getName()));}
    RsiVehicleSources(SignalBook book,Supplier<RsiAccess> access){
        this.book=book;this.access=access;
        for(Spec s:SPECS)book.define(s.id,s.note,"RSI."+s.service+"."+s.collection+(s.name==null?"":"."+s.name));
    }
    void reconcile(Set<String> demand){
        for(String id:new ArrayList<String>(bindings.keySet()))if(!demand.contains(id)){
            Binding binding=bindings.remove(id);binding.close();book.pause(id);retry.remove(id);
        }
        long now=VehicleSources.now();
        for(Spec spec:SPECS)if(demand.contains(spec.id)&&!bindings.containsKey(spec.id)&&now>=retry.getOrDefault(spec.id,0L)){
            retry.put(spec.id,now+5000);Binding binding=new Binding(spec);bindings.put(spec.id,binding);book.waiting(spec.id,"RSI "+spec.service+"; awaiting value");
            try{binding.open();}catch(Exception|LinkageError unavailable){
                binding.close();bindings.remove(spec.id,binding);
                String note="RSI unavailable: "+unavailable.getClass().getSimpleName();
                if(spec.currentIndication()){book.pause(spec.id);book.waiting(spec.id,note);}
                else book.note(spec.id,note);
            }
        }
    }
    private final class Binding {
        final Spec spec;volatile boolean active=true;boolean subscribedValue;RsiSubscription<RsiResource> subscription;
        Binding(Spec spec){this.spec=spec;}
        boolean live(){return active&&bindings.get(spec.id)==this;}
        void open(){
            RsiAccess api=access.get();if(api==null)throw new IllegalStateException("RSI service unavailable");
            RsiParamsCreator creator=new RsiParamsCreator().setLimit(spec.limit);
            if(spec.name!=null)creator.setPropertySearch("name="+spec.name);
            RsiParams params=creator.create();
            subscription=api.subscribeToResource(spec.service,spec.collection,params);
            subscription.thenAccept(rows->accept(rows,false));
            subscription.onError(error->disconnected(error));
            // One initial read per visible binding; never overwrite a later subscription update.
            api.readResource(spec.service,spec.collection,params).thenAccept(rows->accept(rows,true));
        }
        synchronized void accept(RsiResource rows,boolean initial){
            if(!live()||rows==null||initial&&subscribedValue)return;
            if(!initial)subscribedValue=true;
            Decoded d=decode(spec,rows,RsiHelper.UNDEFINED);
            if(spec.currentIndication())book.observeSubscription(spec.id,d.raw,d.unit,d.valid,d.flags,VehicleSources.now());
            else book.observe(spec.id,d.raw,d.unit,d.valid,true,d.flags,VehicleSources.now());
        }
        synchronized void disconnected(Throwable error){
            if(!live())return;
            String note="RSI reconnect: "+error.getClass().getSimpleName();
            if(spec.currentIndication()){
                subscribedValue=true; // An initial GET in flight before the error cannot repopulate this binding.
                book.pause(spec.id);
                book.waiting(spec.id,note);
            }else book.note(spec.id,note);
        }
        void close(){synchronized(this){active=false;}if(subscription!=null)try{subscription.unsubscribe();}catch(RuntimeException failure){System.err.println("[RSI VEHICLE] unsubscribe: "+failure.getClass().getSimpleName());}}
    }
}
