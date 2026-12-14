package moi3.datamonitor;

import de.vw.mib.rsi.RsiSubscription;
import de.vw.mib.rsi.framework.lowlevel.*;
import java.net.URI;
import java.math.BigDecimal;
import java.util.*;
import java.util.function.Supplier;

/** Temporary, read-only RSI probe. No requests/subscriptions exist while hidden. */
final class RsiProbe {
    static final String[] RESOURCES={"propulsion/engines","propulsion/valueIndications","energystorage/batteries","energystorage/valueIndications",
        "drivingstate/vehicleDynamics","drivingstate/vehicleDrivings","drivingstate/valueIndications","maintenance/fluids","maintenance/valueIndications"};
    static final String[] ENGINE_FIELDS={"absChargingAirPressure","relChargingAirPressure","currentOutputPower","currentTorque","powermeter"};
    static final String[] LABELS={"Absolute charge-air pressure","Relative charge-air pressure","Current output power","Current torque","Power meter",
        "HV battery voltage","12 V battery voltage","Lateral acceleration","Longitudinal acceleration","Oil level","Front-wheel angle",
        "Engine speed","Coolant temperature","Oil temperature","Maximum output power","HV battery state of charge",
        "Steering-wheel angle","Yaw rate","Brake pressure","Accelerator position"};
    static final class Reading {
        final String value,unit,detail,label;
        Reading(String value,String unit,String detail){this(value,unit,detail,"");}
        Reading(String value,String unit,String detail,String label){this.value=value;this.unit=unit;this.detail=detail;this.label=label;}
    }
    private final Supplier<RsiAccess> access;
    private final Map<String,Binding> bindings=new LinkedHashMap<String,Binding>();
    private int engineIndex;private long retryAt;private boolean visible;
    RsiProbe(){this(()->(RsiAccess)DataMonitor.service(RsiAccess.class.getName()));}
    RsiProbe(Supplier<RsiAccess> access){this.access=access;}
    synchronized void reconcile(boolean show){
        visible=show;
        if(!show){for(Binding b:bindings.values())b.close();bindings.clear();retryAt=0;return;}
        long now=System.nanoTime()/1000000;if(now<retryAt)return;retryAt=now+5000;
        RsiAccess api=access.get();if(api==null)return;
        for(String resource:RESOURCES)if(!bindings.containsKey(resource)){
            Binding b=new Binding(resource);bindings.put(resource,b);
            try{b.open(api);}catch(Exception|LinkageError failure){b.close();bindings.remove(resource);}
        }
    }
    private final class Binding {
        final String resource;boolean active=true,changed,reported;String error="Awaiting resource";
        List<Map<String,Object>> rows=Collections.emptyList();RsiSubscription<RsiResource> subscription;
        Binding(String resource){this.resource=resource;}
        void open(RsiAccess api){
            String[] path=resource.split("/");RsiParams params=new RsiParamsCreator().setLimit(64).create();
            subscription=api.subscribeToResource(path[0],path[1],params);
            subscription.thenAccept(data->accept(data,false));subscription.onError(e->note(e));
            api.readResource(path[0],path[1],params).thenAccept(data->accept(data,true)).onError(e->note(e));
        }
        void note(Throwable error){synchronized(RsiProbe.this){if(live()){String next=error.getClass().getSimpleName()+": "+String.valueOf(error.getMessage());if(!next.equals(this.error))System.err.println("[RSI PROBE ERROR] "+resource+" "+next);this.error=next;}}}
        boolean live(){return visible&&active&&bindings.get(resource)==this;}
        void accept(RsiResource data,boolean initial){synchronized(RsiProbe.this){
            if(!live()||data==null||initial&&changed)return;
            List<Map<String,Object>> copy=new ArrayList<Map<String,Object>>();
            for(Map<String,Object> row:data){if(copy.size()>=64)break;copy.add(new HashMap<String,Object>(row));}
            rows=copy;error=copy.size()==64?"Resource capped at 64 elements":"";if(!initial)changed=true;
            if(!reported){reported=true;System.err.println("[RSI PROBE] "+resource+" rows="+copy.size()+" via="+(initial?"read":"subscription")+" firstKeys="+(copy.isEmpty()?"[]":new TreeSet<String>(copy.get(0).keySet())));
                if(resource.endsWith("/valueIndications"))for(Map<String,Object> value:copy){Object raw=present(value.get("currentValue"));System.err.println("[RSI PROBE VALUE] "+resource+" name="+present(value.get("name"))+" uri="+present(value.get("uri"))+" value="+raw+" type="+(raw==null?"null":raw.getClass().getSimpleName()));}}
        }}
        void close(){active=false;if(subscription!=null)try{subscription.unsubscribe();}catch(RuntimeException ignored){}}
    }
    static Object present(Object value){return value==RsiHelper.UNDEFINED?null:value;}
    private List<Map<String,Object>> rows(String resource){Binding b=bindings.get(resource);return b==null?Collections.<Map<String,Object>>emptyList():b.rows;}
    private String status(String resource){Binding b=bindings.get(resource);return b==null?"RSI service unavailable":b.error;}
    private List<Map<String,Object>> engines(){List<Map<String,Object>> result=new ArrayList<Map<String,Object>>(rows("propulsion/engines"));
        Collections.sort(result,(a,b)->String.valueOf(a.get("type")).compareTo(String.valueOf(b.get("type"))));return result;}
    synchronized void nextEngine(){engineIndex++;}
    synchronized String engineLabel(){List<Map<String,Object>> list=engines();if(list.isEmpty())return "Engine: --";
        Map<String,Object> engine=list.get(engineIndex%list.size());return "Engine: "+String.valueOf(present(engine.get("type")))+" / "+String.valueOf(present(engine.get("name")));}
    synchronized List<Reading> readings(){
        List<Reading> result=new ArrayList<Reading>();List<Map<String,Object>> engines=engines();Map<String,Object> engine=engines.isEmpty()?null:engines.get(engineIndex%engines.size());
        String[] names={"AbsChargingAirPressure","RelChargingAirPressure","CurrentOutputPower","CurrentTorque","Powermeter"};
        for(int i=0;i<ENGINE_FIELDS.length;i++)result.add(engineRead(engine,ENGINE_FIELDS[i],names[i],""));
        result.add(read("energystorage/batteries",battery("highVoltage"),"voltage","V"));
        result.add(namedRead("energystorage/batteries",battery("lowVoltage"),"voltage","V","boardnetBatteryVoltageIndication"));
        Map<String,Object> dynamics=first("drivingstate/vehicleDynamics"),fluids=first("maintenance/fluids");
        result.add(namedRead("drivingstate/vehicleDynamics",dynamics,"lateralAcceleration","","lateralAccelerationIndication"));
        result.add(namedRead("drivingstate/vehicleDynamics",dynamics,"longitudinalAcceleration","","longitudinalAccelerationIndication"));
        result.add(namedRead("maintenance/fluids",fluids,"oil","","fluidOillevelIndication"));
        result.add(namedRead("drivingstate/vehicleDrivings",first("drivingstate/vehicleDrivings"),"frontWheelAngle","","frontWheelAngleIndication"));
        result.add(engineRead(engine,"engineSpeed","Speed","1/min"));
        result.add(engineRead(engine,"coolantTemperature","CoolantTemperature","C"));
        result.add(engineRead(engine,"oilTemperature","OilTemperature","C"));
        result.add(engineRead(engine,"maxOutputPower","MaxOutputPower","kW"));
        result.add(namedRead("energystorage/batteries",battery("highVoltage"),"stateOfCharge","percent","secondaryEngineBatteryStateOfChargeIndication"));
        Map<String,Object> drivings=first("drivingstate/vehicleDrivings");
        result.add(namedRead("drivingstate/vehicleDrivings",drivings,"steeringWheelAngle","","steeringWheelAngleIndication"));
        result.add(namedRead("drivingstate/vehicleDynamics",dynamics,"yawRate","","yawRateIndication"));
        result.add(namedRead("drivingstate/vehicleDrivings",drivings,"brakePressure","","brakePressureIndication"));
        result.add(namedRead("drivingstate/vehicleDrivings",drivings,"acceleratorPosition","","acceleratorPositionIndication"));
        List<Map<String,Object>> indications=new ArrayList<Map<String,Object>>(rows("propulsion/valueIndications"));
        Collections.sort(indications,(a,b)->{String left=path(String.valueOf(a.get("uri"))),right=path(String.valueOf(b.get("uri")));return String.valueOf(left).compareTo(String.valueOf(right));});
        if(indications.isEmpty())result.add(new Reading("--","","/propulsion/valueIndications.specialState | "+status("propulsion/valueIndications"),"Propulsion special states"));
        boolean anyState=false;
        for(Map<String,Object> indication:indications){Object state=present(indication.get("specialState"));if(state==null)continue;anyState=true;
            result.add(new Reading(String.valueOf(state),"","/propulsion/valueIndications.specialState | name="+present(indication.get("name"))+" | uri="+present(indication.get("uri")),"State: "+String.valueOf(present(indication.get("name")))));}
        if(!indications.isEmpty()&&!anyState)result.add(new Reading("None reported","","Optional specialState is absent on "+indications.size()+" records; numeric readings are separate.","Propulsion special states"));
        return result;
    }
    private Reading engineRead(Map<String,Object> engine,String field,String suffix,String unit){
        // The live primary engine exposes these exact indication names. Resolve the
        // measurement collection directly as well as following the parent link.
        // Never borrow combustion readings for the selected electric engine.
        if(engine==null||"primary".equals(engine.get("type")))for(Map<String,Object> value:rows("propulsion/valueIndications"))
            if(("primaryEngine"+suffix+"Indication").equals(value.get("name")))
                return read("propulsion/valueIndications",Collections.<String,Object>singletonMap(field,value),field,unit);
        return read("propulsion/engines",engine,field,unit);
    }
    private Map<String,Object> first(String resource){List<Map<String,Object>> list=rows(resource);return list.isEmpty()?null:list.get(0);}
    private Map<String,Object> battery(String type){for(Map<String,Object> row:rows("energystorage/batteries"))if(type.equals(row.get("type")))return row;return null;}
    private Reading namedRead(String resource,Map<String,Object> parent,String field,String unit,String name){
        String values=resource.substring(0,resource.indexOf('/'))+"/valueIndications";
        for(Map<String,Object> value:rows(values))if(name.equals(value.get("name")))
            return read(values,Collections.<String,Object>singletonMap(field,value),field,unit);
        return read(resource,parent,field,unit);
    }
    private Reading read(String resource,Map<String,Object> parent,String field,String fallbackUnit){
        String source="/"+resource+"."+field;
        if(parent==null)return new Reading("--","",source+" | no parent element; "+status(resource));
        Object link=present(parent.get(field));if(link==null)return new Reading("Not exposed","",source+" | link not provided by selected parent");
        Map<?,?> value=link instanceof Map?(Map<?,?>)link:null;
        String uri=value==null?String.valueOf(link):String.valueOf(present(value.get("uri")));
        if(value==null||present(value.get("currentValue"))==null){
            String path=path(uri);Map<String,Object> resolved=null;
            for(Binding b:bindings.values())for(Map<String,Object> candidate:b.rows)if(path!=null&&path.equals(path(String.valueOf(candidate.get("uri")))))resolved=candidate;
            if(resolved!=null)value=resolved;
        }
        if(value==null)return new Reading("--","",source+" -> "+uri+" | linked value unavailable");
        Object raw=present(value.get("currentValue")),state=present(value.get("specialState")),restriction=present(value.get("restrictionReason"));
        String unit=fallbackUnit;
        for(String key:new TreeSet<String>(Arrays.asList("unit","unitPressure","unitPercent","unitPower","unitTorque","unitAcceleration","unitAngle","unitTemperature","unitRevolution","unitAngularSpeed"))){Object u=present(value.get(key));if(u instanceof String&&!((String)u).isEmpty()){unit=(String)u;break;}}
        String display="--";
        if(raw instanceof Number&&Double.isFinite(((Number)raw).doubleValue()))display=new BigDecimal(raw.toString()).stripTrailingZeros().toPlainString();
        else if(state!=null)display=String.valueOf(state);
        else display="No reading";
        String values=resource.substring(0,resource.indexOf('/'))+"/valueIndications";
        String detail=source+" -> "+uri+" | name="+present(value.get("name"))+" | specialState="+state+" | restriction="+restriction+" | type="+(raw==null?"null":raw.getClass().getSimpleName())+" | valueRows="+rows(values).size()+" "+status(values);
        // Diagnostic view deliberately shows the received number alongside its reported state,
        // rather than silently accepting/rejecting undocumented service-specific states.
        return new Reading(display,unit,detail);
    }
    private static String path(String uri){try{String result=URI.create(uri).getPath();return result!=null&&result.startsWith("/")?result:null;}catch(IllegalArgumentException invalid){return null;}}
}
