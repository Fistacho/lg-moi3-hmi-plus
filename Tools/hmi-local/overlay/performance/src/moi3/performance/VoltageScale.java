package moi3.performance;

/** Display axis only; 0..16 V is not a diagnostic limit or a charging target. */
public final class VoltageScale {
    public static final double MIN=0,MAX=16;
    public static double needleAngle(String text){double a=angle(text);return Double.isFinite(a)?a:135;}
    public static double angle(String text) {
        try {
            double value=Double.parseDouble(text);
            return Double.isFinite(value)?135+270*(Math.max(MIN,Math.min(MAX,value))-MIN)/(MAX-MIN):Double.NaN;
        }catch(RuntimeException error){return Double.NaN;}
    }
}
