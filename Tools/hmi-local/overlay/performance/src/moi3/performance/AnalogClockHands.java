package moi3.performance;

/** Local-time hand positions in degrees clockwise from 12 o'clock. */
final class AnalogClockHands {
    private AnalogClockHands(){}
    static float hourDegrees(int second){return (second%43200)/120f;}
    static float minuteDegrees(int second){return (second%3600)/10f;}
    static float secondDegrees(int second){return (second%60)*6f;}
}
