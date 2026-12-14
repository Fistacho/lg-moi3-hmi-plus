package moi3.performance;

import java.math.BigDecimal;
import java.math.RoundingMode;

/** Matches .153 RDKTiresHelper and CarTires.RDKWheelPressureUnit. */
public final class TyrePressure {
    private TyrePressure(){}
    public static String unit(String source) {
        if("enum:0".equals(source))return "bar";
        if("enum:1".equals(source))return "psi";
        if("enum:2".equals(source))return "kPa";
        return "";
    }
    public static String reading(String raw,String source) {
        try {
            int pressure=new BigDecimal(raw).intValueExact();
            // Factory rejects 255 and above; negative values are not valid unsigned pressures.
            if(pressure<0||pressure>=255)return "--";
            if("enum:0".equals(source))return pressure/10+"."+pressure%10;
            if("enum:1".equals(source))return Integer.toString(pressure/2);
            if("enum:2".equals(source))return Integer.toString(pressure*10);
        }catch(RuntimeException invalid){}
        return "--";
    }
    public static String reading(String raw,String source,String preference){
        String target=DisplayUnits.pressureUnit(preference,unit(source));
        if(target.equals(unit(source)))return reading(raw,source);
        String original=reading(raw,source);
        if("--".equals(original))return original;
        double value=DisplayUnits.pressure(Double.parseDouble(original),unit(source),target);
        if(!Double.isFinite(value))return "--";
        return BigDecimal.valueOf(value).setScale("bar".equals(target)?1:0,RoundingMode.HALF_UP).toPlainString();
    }
}
