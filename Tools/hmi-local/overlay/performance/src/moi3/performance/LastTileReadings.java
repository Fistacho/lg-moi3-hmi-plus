package moi3.performance;

import java.util.*;

/** Presentation-only history for this JVM. Never renews subscriptions or alters source freshness. */
final class LastTileReadings {
    private static final String[] IDS={"rpm","power","gearbox","voltage","boardnet.voltage","oil","coolant","tfl","tfr","trl","trr","fl","fr","rl","rr","sport.pressure","sport.power","accel.lateral","accel.longitudinal","altitude","outside.temperature","frontWheelAngle","steeringWheelAngle","brakePressure","acceleratorPosition","heading","soc","elec","yaw","fuel","lights","doors","climate","gear.current","gear.mode","gear.reverse","recuperation"};
    private static final String[] FIELDS={"raw","unit","received","count","valid","supported","minimum","maximum","scale.min","scale.max","scale.unit"};
    private final Map<String,String> retained=new HashMap<String,String>();
    Map<String,String> present(Map<?,?> feed) {
        Map<String,String> out=new HashMap<String,String>();
        for(Map.Entry<?,?> entry:feed.entrySet())if(entry.getKey() instanceof String&&entry.getValue() instanceof String)
            out.put((String)entry.getKey(),(String)entry.getValue());
        if(!"HMI".equals(out.get("origin"))||!"1".equals(out.get("schema")))return out;
        for(String id:IDS) {
            String key=id+".",state=out.get(key+"state");
            boolean usable=("VALID".equals(state)||"LAST KNOWN".equals(state)||"STALE".equals(state)&&"true".equals(out.get(key+"valid")))&&!"false".equals(out.get(key+"valid"))&&!"false".equals(out.get(key+"supported"));
            String raw=out.get(key+"raw"),unit=out.get(key+"unit");
            if(usable&&readable(id,raw,unit)) {
                for(String field:FIELDS){retained.remove(key+field);if(out.get(key+field)!=null)retained.put(key+field,out.get(key+field));}
                if("STALE".equals(state))out.put(key+"state","LAST KNOWN");
            } else if(id.equals("recuperation")&&state!=null&&!"NOT SUBSCRIBED".equals(state)&&!"WAITING".equals(state)) {
                // An explicit noPresentation or invalid level clears this indication, unlike a paused subscription.
                for(String field:FIELDS)retained.remove(key+field);
            } else if(retained.containsKey(key+"raw")&&!"UNSUPPORTED".equals(state)&&!"false".equals(out.get(key+"supported"))) {
                for(String field:FIELDS){if(retained.containsKey(key+field))out.put(key+field,retained.get(key+field));else out.remove(key+field);}
                out.put(key+"state","LAST KNOWN");
            }
        }
        return out;
    }
    private static boolean readable(String id,String raw,String unit) {
        if(id.equals("lights")||id.equals("doors")||id.equals("gear.mode")||id.equals("gear.reverse")||id.equals("climate"))
            return (id.equals("climate")?"percent":"-").equals(unit)&&raw!=null&&!raw.isEmpty()&&!"--".equals(raw)&&!"null".equals(raw);
        if(id.equals("gear.current")||id.equals("recuperation")) {
            if(!"-".equals(unit))return false;
            try{double value=Double.parseDouble(raw);return value==Math.rint(value)&&value>=(id.equals("recuperation")?0:1)&&value<=(id.equals("recuperation")?5:10);}catch(RuntimeException invalid){return false;}
        }
        if(id.equals("boardnet.voltage")||id.equals("voltage")) {
            if(!"V".equals(unit)&&!(id.equals("voltage")&&(unit==null||"?".equals(unit))))return false;
            try{double value=Double.parseDouble(raw);return Double.isFinite(value)&&value>0;}
            catch(RuntimeException invalid){return false;}
        }
        if((id.equals("soc")||id.equals("fuel")||id.equals("acceleratorPosition"))&&!"percent".equals(unit))return false;
        if(id.equals("outside.temperature")&&!"C".equals(unit))return false;
        if(id.equals("yaw")&&!"degree/s".equals(unit))return false;
        if((id.equals("oil")||id.equals("coolant")||id.startsWith("t"))&&!("enum:0".equals(unit)||"enum:1".equals(unit)||"C".equals(unit)||"F".equals(unit)))return false;
        if(id.equals("fl")||id.equals("fr")||id.equals("rl")||id.equals("rr"))return !"--".equals(TyrePressure.reading(raw,unit));
        try{double value=Double.parseDouble(raw);return Double.isFinite(value)&&(!(id.equals("soc")||id.equals("fuel")||id.equals("acceleratorPosition"))||value>=0&&value<=(id.equals("acceleratorPosition")?101.6:100));}catch(RuntimeException invalid){return false;}
    }
}
