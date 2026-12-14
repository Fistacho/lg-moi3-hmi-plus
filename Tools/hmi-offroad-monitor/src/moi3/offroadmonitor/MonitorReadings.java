package moi3.offroadmonitor;

import java.util.Map;
import java.math.BigDecimal;
import java.math.RoundingMode;
import moi3.datamonitor.DisplayUnits;

/** Only verified vehicle-origin temperatures may move a pointer. */
final class MonitorReadings {
    final String text,unit;final double number,minimum,maximum;
    MonitorReadings(String text,String unit,double number,double minimum,double maximum){this.text=text;this.unit=unit;this.number=number;this.minimum=minimum;this.maximum=maximum;}
    int dialValue(int kind){return (int)Math.round((kind==0?(360-number)%360/360:(number-minimum)/(maximum-minimum))*1000);}
    boolean pointer(){return Double.isFinite(number)&&number>=minimum&&number<=maximum;}
    /** VALID, or LAST KNOWN (held by TileFeed: stale or briefly invalid, shown as the last real value). */
    private static boolean isHeld(String state){return "STALE".equals(state)||"LAST KNOWN".equals(state);}
    private static boolean usableState(String state){return "VALID".equals(state)||"LAST KNOWN".equals(state);}
    private static String get(Map<?,?> data,String key){Object value=data.get(key);return value instanceof String?(String)value:"";}
    static boolean stale(Map<?,?> data,int kind){
        String id=kind==2?"coolant":kind==3?"oil":kind==4?"frontWheelAngle":kind==0?"heading":kind==1?"altitude":"";
        return isHeld(get(data,id+".state"));
    }
    static MonitorReadings read(Map<?,?> data,int kind){
        String id=kind==2?"coolant":kind==3?"oil":kind==4?"frontWheelAngle":kind==0?"heading":kind==1?"altitude":"";
        boolean temperature=kind==2||kind==3;
        String preference=get(data,"temperature.preference");
        String altitudeUnit=DisplayUnits.altitudeUnit(get(data,"distance.preference"),"m");
        String unit=temperature?("C".equals(preference)?"°C":"F".equals(preference)?"°F":""):kind==1?altitudeUnit:kind==0||kind==4?"°":"";
        double minimum=temperature?("F".equals(preference)?122:50):kind==4?-54:0;
        double maximum=temperature?("F".equals(preference)?302:150):kind==4?54:kind==0?360:DisplayUnits.altitude(10000,"m",altitudeUnit);
        // Navigation values retain their explicit units and validity.
        if(id.isEmpty()||!"1".equals(get(data,"schema"))||!"HMI".equals(get(data,"origin")))
            return new MonitorReadings("--",unit,Double.NaN,minimum,maximum);
        String source=get(data,id+".unit");
        if(temperature){if(source.equals("enum:0"))source="C";if(source.equals("enum:1"))source="F";}
        if(!usableState(get(data,id+".state"))||!"true".equals(get(data,id+".valid"))||!"true".equals(get(data,id+".supported")))
            return new MonitorReadings("--",unit,Double.NaN,minimum,maximum);
        try{
            if(Long.parseLong(get(data,id+".count"))<1)throw new NumberFormatException();
            double number=Double.parseDouble(get(data,id+".raw"));
            if(!Double.isFinite(number))throw new NumberFormatException();
            if(temperature){
                if(!(source.equals("C")||source.equals("F"))||!(preference.equals("C")||preference.equals("F")))throw new NumberFormatException();
                if(!source.equals(preference))number=preference.equals("F")?number*1.8+32:(number-32)/1.8;
            }else if(kind==4||kind==0){if(!source.equals("degree"))throw new NumberFormatException();}else if(kind==1){if(!(source.equals("m")||source.equals("ft")))throw new NumberFormatException();number=DisplayUnits.altitude(number,source,altitudeUnit);}else if(unit.isEmpty())throw new NumberFormatException();
            String text=BigDecimal.valueOf(number).setScale(temperature?1:0,RoundingMode.HALF_UP).stripTrailingZeros().toPlainString();
            return new MonitorReadings(text,unit,number,minimum,maximum);
        }catch(RuntimeException unavailable){return new MonitorReadings("--",unit,Double.NaN,minimum,maximum);}
    }
}
