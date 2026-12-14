package moi3.datamonitor;

import java.util.*;

/**
 * The one table that decides where each sport/offroad tile quantity comes from.
 * Primary source is the RSI value indication (unit and range come from the car); the DSI High-frequency sibling
 * is a fallback or a diagnostic. Read-only: nothing here subscribes or writes.
 * Change a row here after live confirmation; nothing else needs to know about it.
 */
final class SportSources {
    /** DSI ids fed by VehicleSources from the DynamicVehicleInfoHighFrequent callback (rpm/power/etc. already work). */
    static final String[] DSI_IDS={"rpm","power","pressure","voltage","gearbox","dsi.power.kw","dsi.pedal","dsi.accel.lateral","dsi.accel.longitudinal","dsi.wheelAngle"};
    /**
     * tile: id the dials read. fallback: SignalBook id of the DSI sibling. unit/scale: canonical unit and factor applied to the
     * raw DSI number (assumption, flagged in the flags text). min/max: physical plausibility of the CANONICAL value; applied to
     * the RSI value too, so an ECU placeholder (for example absolute pressure 0 bar) is shown as unavailable, not as a reading.
     * enabled=false keeps the DSI sibling as a diagnostic only (unit not yet confirmed on the car).
     * zeroUnderLoad: a 0 reading while engine speed and pedal prove load is a missing signal, not a measurement.
     */
    static final class Row {
        final String tile,fallback,unit,note;final double scale,min,max;final boolean enabled,zeroUnderLoad;
        Row(String tile,String fallback,String unit,double scale,double min,double max,boolean enabled,boolean zeroUnderLoad,String note){
            this.tile=tile;this.fallback=fallback;this.unit=unit;this.scale=scale;this.min=min;this.max=max;this.enabled=enabled;this.zeroUnderLoad=zeroUnderLoad;this.note=note;
        }
    }
    static final Row[] TABLE={
        // Absolute charge-air pressure cannot physically be below ~0.3 bar; RSI reports 0 at speed on this car.
        new Row("sport.pressure","pressure","bar",1,0.3,6.3,true,false,"DSI absChargingAirPressure, unit assumed bar"),
        // RSI kW is 0 while the pedal is pressed (CAN Motor_29 raw power 0); DSI sibling may be the same zero.
        new Row("sport.power","dsi.power.kw","kW",1,0,1227,true,true,"DSI currentOutputPower, unit assumed kW"),
        // Fast DSI siblings, disabled until the live session confirms unit and scale against RSI (RSI: lateral g, longitudinal m/s^2).
        new Row("accel.lateral","dsi.accel.lateral","g",1,-1.27,1.27,false,false,"DSI lateralAcceleration, g assumed (donor ASLTargetSportHmi treats lateral as g, longitudinal as m/s^2)"),
        new Row("accel.longitudinal","dsi.accel.longitudinal","m/s^2",1,-16,16,false,false,"DSI longitudinalAcceleration, m/s^2 assumed"),
        new Row("frontWheelAngle","dsi.wheelAngle","degree",1,-54,54,false,false,"DSI wheelAngle, front-wheel degrees assumed")
    };
    static final double LOAD_RPM=1200,LOAD_PEDAL=40;
    private SportSources(){}
    /** Native demand: tile ids plus the DSI siblings and load witnesses they need. */
    static Set<String> expand(Collection<String> demand){
        Set<String> out=new HashSet<String>(demand);
        for(Row row:TABLE)if(demand.contains(row.tile)){
            out.add(row.fallback);
            if(row.zeroUnderLoad){out.add("rpm");out.add("dsi.pedal");}
        }
        return out;
    }
    /** Rewrites tile keys in the snapshot. Pure function of the signals and the clock. */
    static void apply(Map<String,String> out,Map<String,SignalBook.Signal> signals,long now){
        for(Row row:TABLE){
            if(!row.enabled)continue;
            SignalBook.Signal rsi=signals.get(row.tile),dsi=signals.get(row.fallback);
            // DSI sibling remains usable when RSI is absent or rejected; this is the live-data path on some cars.
            if(rsi==null&&dsi==null)continue;
            boolean loaded=row.zeroUnderLoad&&underLoad(signals,now);
            String why=rsi==null?"not available":trusted(rsi,1,row.unit,row,now,loaded);
            if(why.isEmpty())continue;
            if(dsi!=null&&trustedDsi(dsi,row,now,loaded).isEmpty()){
                String key=row.tile+".";double value=Double.parseDouble(dsi.raw)*row.scale;
                out.put(key+"raw",Double.toString(value));out.put(key+"unit",row.unit);out.put(key+"state",dsi.state(now));
                out.put(key+"valid","true");out.put(key+"supported","true");out.put(key+"count",Long.toString(dsi.count));out.put(key+"received",Long.toString(dsi.received));
                out.remove(key+"minimum");out.remove(key+"maximum");
                if(dsi.minimum!=null)out.put(key+"minimum",Double.toString(dsi.minimum*row.scale));
                if(dsi.maximum!=null)out.put(key+"maximum",Double.toString(dsi.maximum*row.scale));
                out.put(key+"flags","fallback "+row.note+"; RSI "+why);
            }else if(rsi!=null&&rsi.received>=0&&"true".equals(out.get(row.tile+".valid"))&&!why.startsWith("not ")){
                out.put(row.tile+".valid","false");out.put(row.tile+".flags","RSI "+why);
            }
        }
    }
    private static String trustedDsi(SignalBook.Signal s,Row row,long now,boolean loaded){
        String state=s.state(now);if(!s.valid||!s.supported||s.count<1||!"VALID".equals(state))return "not valid ("+state+")";
        double v;try{v=Double.parseDouble(s.raw)*row.scale;}catch(RuntimeException bad){return "not numeric";}
        if(!Double.isFinite(v)||v<row.min||v>row.max)return "implausible "+v+" "+row.unit;
        if(loaded&&v==0)return "implausible 0 "+row.unit+" under load";
        return "";
    }
    /** Empty string when the signal is usable; otherwise the reason. */
    private static String trusted(SignalBook.Signal s,double scale,String sourceUnit,Row row,long now,boolean loaded){
        String state=s.state(now);
        if(!s.valid||!s.supported||s.count<1||!"VALID".equals(state))return "not valid ("+state+")";
        double v;try{v=Double.parseDouble(s.raw)*scale;}catch(RuntimeException bad){return "not numeric";}
        if(!Double.isFinite(v))return "not finite";
        if(!sourceUnit.equals(s.unit))return "not unit "+sourceUnit;
        if(v<row.min||v>row.max)return "implausible "+v+" "+row.unit;
        if(loaded&&v==0)return "implausible 0 "+row.unit+" under load";
        return "";
    }
    private static boolean underLoad(Map<String,SignalBook.Signal> signals,long now){
        return atLeast(signals.get("rpm"),LOAD_RPM,now)&&atLeast(signals.get("dsi.pedal"),LOAD_PEDAL,now);
    }
    private static boolean atLeast(SignalBook.Signal s,double minimum,long now){
        if(s==null||!s.valid||!"VALID".equals(s.state(now)))return false;
        try{return Double.parseDouble(s.raw)>=minimum;}catch(RuntimeException bad){return false;}
    }
}
