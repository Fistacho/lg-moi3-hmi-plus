package moi3.sportmonitor;

import java.util.Map;
import java.math.BigDecimal;
import java.math.RoundingMode;
import moi3.datamonitor.DisplayUnits;

/** Only verified vehicle-origin measurements may move a pointer. No boost inference. */
final class MonitorReadings {
    final String text,unit;final double number,minimum,maximum;double angle;
    MonitorReadings(String text,String unit,double number,double minimum,double maximum){this.text=text;this.unit=unit;this.number=number;this.minimum=minimum;this.maximum=maximum;}
    boolean pointer(){return Double.isFinite(number)&&number>=minimum&&number<=maximum;}
    /** VALID, or LAST KNOWN (held by TileFeed: stale or briefly invalid, shown as the last real value). */
    private static boolean isHeld(String state){return "STALE".equals(state)||"LAST KNOWN".equals(state);}
    private static boolean usableState(String state){return "VALID".equals(state)||"LAST KNOWN".equals(state);}
    private static String get(Map<?,?> data,String key){Object value=data.get(key);return value instanceof String?(String)value:"";}
    static boolean stale(Map<?,?> data,int kind){
        if(kind==1)return isHeld(get(data,"accel.lateral.state"))||isHeld(get(data,"accel.longitudinal.state"));
        String id=kind==2?"coolant":kind==4?"oil":kind==3?"sport.power":kind==0?"sport.pressure":"";
        return isHeld(get(data,id+".state"));
    }
    private static double acceleration(Map<?,?> data,String id){
        if(!usableState(get(data,id+".state"))||!"true".equals(get(data,id+".valid"))||!"true".equals(get(data,id+".supported"))||Long.parseLong(get(data,id+".count"))<1)throw new NumberFormatException();
        double n=Double.parseDouble(get(data,id+".raw"));String u=get(data,id+".unit");
        if(!Double.isFinite(n)||!(u.equals("g")||u.equals("m/s^2")))throw new NumberFormatException();return u.equals("g")?n:n/9.80665;
    }
    static MonitorReadings read(Map<?,?> data,int kind){
        String id=kind==2?"coolant":kind==4?"oil":kind==3?"sport.power":kind==0?"sport.pressure":kind==1?"accel.lateral":"";
        boolean temperature=kind==2||kind==4;
        String preference=get(data,"temperature.preference");
        String pressureUnit=DisplayUnits.pressureUnit(get(data,"pressure.preference"),"bar");
        String unit=temperature?("C".equals(preference)?"°C":"F".equals(preference)?"°F":""):kind==1?"g":kind==0?pressureUnit:"";
        double minimum=temperature?("F".equals(preference)?122:50):0;
        double maximum=temperature?("F".equals(preference)?302:150):kind==0?DisplayUnits.pressure(3,"bar",pressureUnit):kind==1?1:300;
        // Donor boost uses absolute charge-air pressure directly.
        if(id.isEmpty()||!"1".equals(get(data,"schema"))||!"HMI".equals(get(data,"origin")))
            return new MonitorReadings("--",unit,Double.NaN,minimum,maximum);
        String source=get(data,id+".unit");
        if(temperature){if(source.equals("enum:0"))source="C";if(source.equals("enum:1"))source="F";}
        else if(source.equals("kW")||source.equals("PS")||source.equals("hp")){unit=source;maximum=source.equals("kW")?300:400;}
        if(!usableState(get(data,id+".state"))||!"true".equals(get(data,id+".valid"))||!"true".equals(get(data,id+".supported")))
            return new MonitorReadings("--",unit,Double.NaN,minimum,maximum);
        try{
            if(Long.parseLong(get(data,id+".count"))<1)throw new NumberFormatException();
            double number=Double.parseDouble(get(data,id+".raw"));
            if(!Double.isFinite(number))throw new NumberFormatException();
            if(temperature){
                if(!(source.equals("C")||source.equals("F"))||!(preference.equals("C")||preference.equals("F")))throw new NumberFormatException();
                if(!source.equals(preference))number=preference.equals("F")?number*1.8+32:(number-32)/1.8;
            }else if(kind==0){if(!(source.equals("bar")||source.equals("psi")||source.equals("kPa")))throw new NumberFormatException();number=DisplayUnits.pressure(number,source,pressureUnit);}
            else if(kind==1){
                double lateral=acceleration(data,"accel.lateral"),longitudinal=acceleration(data,"accel.longitudinal");
                number=Math.hypot(lateral,longitudinal);
                MonitorReadings result=new MonitorReadings(BigDecimal.valueOf(number).setScale(2,RoundingMode.HALF_UP).stripTrailingZeros().toPlainString(),"g",number,0,1);
                result.angle=Math.toDegrees(Math.atan2(-lateral,longitudinal));return result;
            }else if(unit.isEmpty())throw new NumberFormatException();
            String text=BigDecimal.valueOf(number).setScale(temperature||kind==0?1:0,RoundingMode.HALF_UP).stripTrailingZeros().toPlainString();
            return new MonitorReadings(text,unit,number,minimum,maximum);
        }catch(RuntimeException unavailable){return new MonitorReadings("--",unit,Double.NaN,minimum,maximum);}
    }
}
