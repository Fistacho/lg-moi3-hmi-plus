package moi3.datamonitor;

import de.vw.mib.rsi.RsiSubscription;
import de.vw.mib.rsi.framework.lowlevel.*;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;

/** Read-only RSI subscriptions, one name-filtered resource per visible temperature. */
final class ScreenSignals {
    private static final Map<String,String> NAMES=new HashMap<String,String>();
    static {NAMES.put("sport.power","primaryEngineCurrentOutputPowerIndication");NAMES.put("sport.pressure","primaryEngineAbsChargingAirPressureIndication");NAMES.put("accel.lateral","lateralAccelerationIndication");NAMES.put("accel.longitudinal","longitudinalAccelerationIndication");NAMES.put("frontWheelAngle","frontWheelAngleIndication");NAMES.put("steeringWheelAngle","steeringWheelAngleIndication");NAMES.put("brakePressure","brakePressureIndication");NAMES.put("acceleratorPosition","acceleratorPositionIndication");}
    /** Push interval per signal in ms (single place to tune; ids missing here would fail fast). */
    static final Map<String,Integer> INTERVAL_MS=new HashMap<String,Integer>();
    static {INTERVAL_MS.put("accel.lateral",100);INTERVAL_MS.put("accel.longitudinal",100);INTERVAL_MS.put("frontWheelAngle",100);INTERVAL_MS.put("steeringWheelAngle",100);INTERVAL_MS.put("brakePressure",100);INTERVAL_MS.put("acceleratorPosition",100);INTERVAL_MS.put("sport.pressure",250);INTERVAL_MS.put("sport.power",250);}
    private static final java.util.concurrent.atomic.AtomicInteger CALL_IDS=new java.util.concurrent.atomic.AtomicInteger(900000000);
    static int nextCallId(){return CALL_IDS.incrementAndGet();}
    static String service(String id){return id.startsWith("sport.")?"propulsion":"drivingstate";}
    static String unitKey(String id){return id.equals("sport.power")?"unitPower":(id.equals("sport.pressure")||id.equals("brakePressure"))?"unitPressure":id.equals("acceleratorPosition")?"unitPercent":(id.equals("frontWheelAngle")||id.equals("steeringWheelAngle"))?"unitAngle":"unitAcceleration";}
    static boolean knownUnit(String id,Object unit){return id.equals("sport.power")?"kW".equals(unit):(id.equals("sport.pressure")||id.equals("brakePressure"))?"bar".equals(unit):id.equals("acceleratorPosition")?"percent".equals(unit):(id.equals("frontWheelAngle")||id.equals("steeringWheelAngle"))?"degree".equals(unit):"g".equals(unit)||"m/s^2".equals(unit);}
    private final SignalBook book;private final Supplier<RsiAccess> access;
    private final Map<String,Binding> bindings=new ConcurrentHashMap<String,Binding>();
    private final Map<String,Long> retry=new HashMap<String,Long>();
    ScreenSignals(SignalBook book){this(book,()->(RsiAccess)DataMonitor.service(RsiAccess.class.getName()));}
    ScreenSignals(SignalBook book,Supplier<RsiAccess> access){this.book=book;this.access=access;for(String id:NAMES.keySet())book.define(id,NAMES.get(id),"RSI."+service(id)+"."+NAMES.get(id));}
    void reconcile(Set<String> demand) {
        for(String id:new ArrayList<String>(bindings.keySet()))if(!demand.contains(id)){
            Binding binding=bindings.remove(id);binding.close();book.pause(id);retry.remove(id);
        }
        long now=VehicleSources.now();
        for(String id:NAMES.keySet())if(demand.contains(id)&&!bindings.containsKey(id)&&now>=retry.getOrDefault(id,0L)){
            retry.put(id,now+5000);Binding binding=new Binding(id);bindings.put(id,binding);book.waiting(id,"RSI propulsion; awaiting value");
            try{binding.open();}catch(Exception|LinkageError unavailable){binding.close();bindings.remove(id,binding);book.note(id,"RSI unavailable: "+unavailable.getClass().getSimpleName());}
        }
    }
    private final class Binding {
        final String id;volatile boolean active=true;boolean reported,subscribedValue;RsiSubscription<RsiResource> subscription;
        Binding(String id){this.id=id;}
        boolean live(){return active&&bindings.get(id)==this;}
        void open(){
            RsiAccess api=access.get();if(api==null)throw new IllegalStateException("RSI service unavailable");
            // Unique call ids: concurrent requests sharing id 0 are dropped by the RSI HTTP client ("already enqueued").
            RsiParams params=new RsiParamsCreator().setPropertySearch("name="+NAMES.get(id)).setLimit(1).setCallId(nextCallId()).create();
            // Periodic push: an on-change subscription is silent while the value is constant (steering straight, G at rest),
            // which let the signal age to STALE after 10 s. The interval keeps freshness meaningful and the rate high.
            RsiParams pushed=new RsiParamsCreator().setPropertySearch("name="+NAMES.get(id)).setLimit(1).setCallId(nextCallId()).setInterval(INTERVAL_MS.get(id)).create();
            subscription=api.subscribeToResource(service(id),"valueIndications",pushed);
            subscription.thenAccept(rows->accept(rows,false));
            subscription.onError(error->{synchronized(this){if(live())book.note(id,"RSI reconnect: "+error.getClass().getSimpleName());}});
            // One initial read per visible binding; never overwrite a later subscription update.
            api.readResource(service(id),"valueIndications",params).thenAccept(rows->accept(rows,true));
        }
        synchronized void accept(RsiResource rows,boolean initial){if(!live()||rows==null||initial&&subscribedValue)return;for(Map<String,Object> row:rows)if(NAMES.get(id).equals(row.get("name"))){if(!initial)subscribedValue=true;observe(id,row);if(!reported){SignalBook.Signal sample=book.signal(id);System.err.println("[SCREEN SIGNAL] "+id+" value="+sample.raw+" unit="+sample.unit+" valid="+sample.valid);reported=true;}break;}}
        void close(){synchronized(this){active=false;}if(subscription!=null)try{subscription.unsubscribe();}catch(RuntimeException failure){System.err.println("[SCREEN SIGNAL] unsubscribe: "+failure.getClass().getSimpleName());}}
    }
    void observe(String id,Map<String,Object> row){
        Object raw=row.get("currentValue"),unit=row.get(unitKey(id)),state=row.get("specialState");
        if(state==RsiHelper.UNDEFINED)state=null;
        boolean valid=raw instanceof Number&&Double.isFinite(((Number)raw).doubleValue())&&knownUnit(id,unit);
        if(state!=null&&!state.toString().isEmpty()&&!Arrays.asList("valid","normal","ok").contains(state.toString()))valid=false;
        if(valid&&id.equals("acceleratorPosition")){double n=((Number)raw).doubleValue();valid=n>=0&&n<=101.6;}
        if(valid&&id.equals("brakePressure"))valid=((Number)raw).doubleValue()>=-30&&((Number)raw).doubleValue()<=276.6;
        if(valid){double n=((Number)raw).doubleValue();Object min=row.get("minValue"),max=row.get("maxValue");if(min instanceof Number&&n<((Number)min).doubleValue()||max instanceof Number&&n>((Number)max).doubleValue())valid=false;}
        book.bounds(id,row.get("minValue"),row.get("maxValue"),unit instanceof String?(String)unit:"");
        book.observe(id,raw,unit instanceof String?(String)unit:"?",valid,true,"RSI screen/"+NAMES.get(id)+" specialState="+String.valueOf(state),VehicleSources.now());
    }
}
