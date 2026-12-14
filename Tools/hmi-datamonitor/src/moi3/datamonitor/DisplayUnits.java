package moi3.datamonitor;

/** Physical values are converted only after their source unit is verified. */
public final class DisplayUnits {
    private DisplayUnits(){}
    public static String pressureUnit(String preference,String source){
        return "bar".equals(preference)||"psi".equals(preference)||"kPa".equals(preference)?preference:source;
    }
    public static double pressure(double value,String source,String target){
        if(source.equals(target))return value;
        double bar="bar".equals(source)?value:"psi".equals(source)?value/14.5:"kPa".equals(source)?value/100:Double.NaN;
        if(!Double.isFinite(bar))return Double.NaN;
        return "bar".equals(target)?bar:"psi".equals(target)?bar*14.5:"kPa".equals(target)?bar*100:Double.NaN;
    }
    public static String altitudeUnit(String preference,String source){
        return "km".equals(preference)?"m":"miles".equals(preference)?"ft":source;
    }
    public static double altitude(double value,String source,String target){
        if(source.equals(target))return value;
        if("m".equals(source)&&"ft".equals(target))return value*3.280839895013123;
        if("ft".equals(source)&&"m".equals(target))return value/3.280839895013123;
        return Double.NaN;
    }
    public static String speedUnit(String preference,String source){
        return "kmPerHour".equals(preference)?"km/h":"milesPerHour".equals(preference)?"mph":source;
    }
    public static double speed(double value,String source,String target){
        if(source.equals(target))return value;
        if("km/h".equals(source)&&"mph".equals(target))return value/1.609344;
        if("mph".equals(source)&&"km/h".equals(target))return value*1.609344;
        return Double.NaN;
    }
}
