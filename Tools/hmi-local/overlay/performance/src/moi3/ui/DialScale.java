package moi3.ui;

/** Display range only; min/max are not diagnostic limits or operating targets. */
public final class DialScale {
    private DialScale(){}
    public static boolean hasValue(String text){try{return Double.isFinite(Double.parseDouble(text));}catch(RuntimeException missing){return false;}}
    public static double needleAngle(String text,double minimum,double maximum){
        if(!Double.isFinite(minimum)||!Double.isFinite(maximum)||maximum<=minimum)throw new IllegalArgumentException("Invalid dial range");
        try{double value=Double.parseDouble(text);if(Double.isFinite(value))return 135+270*(Math.max(minimum,Math.min(maximum,value))-minimum)/(maximum-minimum);}
        catch(RuntimeException missing){}
        return 135;
    }
}
