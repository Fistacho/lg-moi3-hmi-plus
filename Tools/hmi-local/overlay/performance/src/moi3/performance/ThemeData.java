package moi3.performance;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * One reading prepared for the themed layouts (reused between refreshes). Texts are already formatted and localised;
 * numbers drive the geometry. Unavailable values are NaN and show "--" like the standard pages.
 */
final class ThemeData {
    // Layout ids. They are also the index into ThemeProfile.
    static final int SCALAR = 0, TEMPERATURE = 1, ROWS2 = 2, ROWS3 = 3, ROWS4 = 4, TYRES = 5, GMETER = 6, COMPASS = 7,
        ALTITUDE = 8, CLOCK = 9, VU = 10, SPECTRUM = 11, SHIFT = 12, MONITOR = 13;
    static final int LAYOUTS = 14;
    static final int BANDS_COUNT = 12;

    /** Words of the tile-runtime catalogue (the car uses TileText, the preview a loaded catalogue). */
    interface Words {
        String text(String key);
    }

    /** One gauge: a caption, a figure with its unit, a position on an axis and optional marks. */
    static final class Cell {
        String label = "", text = "--", unit = "", note = "", tag = "";
        double value = Double.NaN, min, max = 1, peak = Double.NaN, mark = Double.NaN, idealLow = Double.NaN, idealHigh = Double.NaN;
        boolean signed, reversed;
        /** The gauge has a state (tyre pressure, level, temperature): its target mark and fill never use the accent colour. */
        boolean state;
        /** State colour of the fill (0 = the normal accent ramp) and of the tag text. */
        int color, tagColor;
        String minText = "", maxText = "";

        void clear() {
            label = text = unit = note = tag = minText = maxText = "";
            text = "--";
            value = peak = mark = idealLow = idealHigh = Double.NaN;
            min = 0;
            max = 1;
            signed = reversed = state = false;
            color = tagColor = 0;
        }

        long signature() {
            long h = label.hashCode();
            h = h * 31 + text.hashCode();
            h = h * 31 + unit.hashCode();
            h = h * 31 + note.hashCode();
            h = h * 31 + tag.hashCode();
            h = h * 31 + minText.hashCode();
            h = h * 31 + maxText.hashCode();
            h = h * 31 + Double.hashCode(value);
            h = h * 31 + Double.hashCode(min);
            h = h * 31 + Double.hashCode(max);
            h = h * 31 + Double.hashCode(peak);
            h = h * 31 + Double.hashCode(mark);
            h = h * 31 + Double.hashCode(idealLow);
            h = h * 31 + Double.hashCode(idealHigh);
            h = h * 31 + (signed ? 1 : 0) + (reversed ? 2 : 0) + (state ? 4 : 0);
            h = h * 31 + color;
            h = h * 31 + tagColor;
            return h;
        }

        boolean present() {
            return Double.isFinite(value);
        }
    }

    int layout;
    final Cell[] cells = {new Cell(), new Cell(), new Cell(), new Cell()};
    int cellCount;
    boolean showScale = true, showMax = true;
    /** Line under the gauges (uptime, common unit). */
    String footer = "";
    // G-meter: lateral (right positive on screen), longitudinal (acceleration positive), peaks to either side.
    double lateral = Double.NaN, longitudinal = Double.NaN, peakLeft, peakRight;
    String lateralText = "--", longitudinalText = "--", steeringText = "";
    // Compass heading in degrees (0 = north) and its readout.
    double heading = Double.NaN;
    String headingText = "--", headingWord = "";
    // Clock: seconds of the day, -1 when unknown.
    int clockSecond = -1;
    String clockText = "--:--", clockSeconds = "";
    // Spectrum bands 0..1, Shift light: speed readout and redline fraction.
    final double[] bands = new double[BANDS_COUNT];
    boolean bandsValid;
    String speedText = "--", speedUnit = "";
    double redline = 0.8125;
    /** 0 normal, 1 warning, 2 red (shift light). */
    int stage;
    boolean available = true;
    /** Shift light: the cue word shown at the red stage. */
    String cue = "";

    /** A hash of everything the layouts read: equal data gives an equal value, so an unchanged tick can skip the rebuild. */
    long signature() {
        long h = layout;
        h = h * 31 + cellCount;
        for (int i = 0; i < cellCount; i++) h = h * 31 + cells[i].signature();
        h = h * 31 + (showScale ? 1 : 0) + (showMax ? 2 : 0) + (bandsValid ? 4 : 0) + (available ? 8 : 0);
        h = h * 31 + footer.hashCode();
        h = h * 31 + Double.hashCode(lateral);
        h = h * 31 + Double.hashCode(longitudinal);
        h = h * 31 + Double.hashCode(peakLeft);
        h = h * 31 + Double.hashCode(peakRight);
        h = h * 31 + lateralText.hashCode();
        h = h * 31 + longitudinalText.hashCode();
        h = h * 31 + steeringText.hashCode();
        h = h * 31 + Double.hashCode(heading);
        h = h * 31 + headingText.hashCode();
        h = h * 31 + headingWord.hashCode();
        h = h * 31 + clockSecond;
        h = h * 31 + clockText.hashCode();
        h = h * 31 + clockSeconds.hashCode();
        for (int i = 0; i < BANDS_COUNT; i++) h = h * 31 + Double.hashCode(bands[i]);
        h = h * 31 + speedText.hashCode();
        h = h * 31 + speedUnit.hashCode();
        h = h * 31 + Double.hashCode(redline);
        h = h * 31 + stage;
        h = h * 31 + cue.hashCode();
        return h;
    }

    Cell cell(int index) {
        return cells[index];
    }

    /** Resets the data for a new layout with n gauges (all cleared). */
    void begin(int layout, int count) {
        this.layout = layout;
        cellCount = count;
        for (Cell cell : cells) cell.clear();
        footer = "";
        lateral = longitudinal = heading = Double.NaN;
        lateralText = longitudinalText = headingText = "--";
        steeringText = headingWord = "";
        clockSecond = -1;
        clockText = "--:--";
        clockSeconds = "";
        bandsValid = false;
        java.util.Arrays.fill(bands, 0);
        speedText = "--";
        speedUnit = "";
        stage = 0;
        cue = "";
        available = true;
        peakLeft = peakRight = 0;
    }

    static String fixed(double value, int decimals, String separator) {
        if (!Double.isFinite(value)) return "--";
        String text = BigDecimal.valueOf(value).setScale(decimals, RoundingMode.HALF_UP).toPlainString();
        if (text.startsWith("-") && Double.parseDouble(text) == 0.0) text = text.substring(1);
        return ".".equals(separator) ? text : text.replace(".", separator);
    }
}
