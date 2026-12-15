package moi3.performance;

import java.util.Map;

/**
 * Fills a ThemeData from the same sources the standard pages read (the tile feed, PerformanceValues, the audio and
 * monitor samplers), so a themed page always shows what its standard page would show, in the same units. Nothing
 * here touches a widget.
 */
final class ThemeReadings {
    /** Temperature axes and ideal bands in degrees C: engine oil, coolant, gearbox oil. */

    private ThemeReadings() {
    }

    /** Per-panel state the readings need between calls (peak hold, clock poll). */
    static final class State {
        double peakLeft, peakRight;
        long peakLeftAt, peakRightAt;
        long clockPoll = -1;
        int clockSecond = -1;
        /** The second the clock strings below were formatted for (formatted once per second, not per refresh). */
        int cachedSecond = Integer.MIN_VALUE;
        String cachedText = "--:--", cachedSeconds = "";
    }

    static boolean parse(String text, double[] out) {
        try {
            double value = Double.parseDouble(text.trim().replace(',', '.'));
            if (!Double.isFinite(value)) return false;
            out[0] = value;
            return true;
        } catch (RuntimeException notANumber) {
            return false;
        }
    }

    static double number(String text) {
        double[] value = new double[1];
        return parse(text, value) ? value[0] : Double.NaN;
    }

    private static int decimals(String text) {
        int dot = text.indexOf('.');
        return dot < 0 ? 0 : text.length() - dot - 1;
    }

    /** Fills data for the kind. now is System.nanoTime() / 1e6. Returns false when the kind has no themed layout. */
    static boolean fill(int kind, PerformancePage.PerformanceItem item, ThemeData data, ThemeData.Words words, ThemePalette palette, State state, long now) {
        Map<?, ?> feed = LiveTileSource.dialFeed;
        data.showScale = TileThemeSettings.showValues();
        data.showMax = TileThemeSettings.showMinMax();
        switch (ThemeLayouts.layoutOf(kind)) {
            case ThemeData.SCALAR: scalar(kind, feed, data); return true;
            default: return false;
        }
    }

    // ---- dials ---------------------------------------------------------------------------------------------------

    private static void scalar(int kind, Map<?, ?> feed, ThemeData data) {
        data.begin(ThemeData.SCALAR, 1);
        ThemeData.Cell cell = data.cell(0);
        if (kind == 7 || kind == 9 || kind == 11) {
            DialTileReadings reading = DialTileReadings.read(feed, kind);
            boolean usable = reading.valid && (kind != 11 || Math.abs(reading.value) <= 800);
            cell.value = usable ? reading.value : Double.NaN;
            cell.text = usable ? reading.text : "--";
            cell.unit = reading.unit.equals("degree") ? "\u00b0" : reading.unit;
            cell.min = kind == 11 ? -800 : 0;
            cell.max = kind == 7 ? DisplayUnits.pressure(3, "bar", reading.unit) : kind == 9 ? DialTileReadings.POWER_AXIS_MAX : 800;
            cell.signed = kind == 11;
            cell.reversed = kind == 11;
            // The standard pressure scale is labelled 0..3 in whatever unit is shown.
        } else {
            VehicleReadings.Dial dial = VehicleReadings.dial(feed, kind);
            cell.value = dial.valid ? dial.value : Double.NaN;
            cell.text = dial.valid ? dial.text : "--";
            String unit = dial.valid ? dial.unit : "";
            if ("Normalized".equals(unit)) unit = TileText.text("tile.vehicle.normalized");
            else if ("Norm. sample".equals(unit)) unit = TileText.text("tile.vehicle.normalizedSample");
            cell.unit = unit;
            cell.min = dial.axisMin;
            cell.max = dial.axisMax;
            cell.signed = dial.axisMin < 0;
        }
        if (cell.signed) {
            // Signed axes carry their sign at both ends; the zero in the middle is labelled by the layouts.
            cell.minText = ThemeKit.scaleLabel(cell.min, ".");
            cell.maxText = "+" + ThemeKit.scaleLabel(cell.max, ".");
        } else if (kind == VehicleReadings.ENGINE_SPEED) {
            cell.minText = "0";
            cell.maxText = ThemeKit.scaleLabel(cell.max / 1000, ".");
        } else {
            cell.minText = ThemeKit.scaleLabel(cell.min, ".");
            cell.maxText = ThemeKit.scaleLabel(cell.max, ".");
        }
        if (kind == VehicleReadings.ENGINE_SPEED) cell.unit = "rpm";
        // Session maximum, on the same axis as the value; only for plain scalar gauges.
        String gauge = ThemeRegistry.gauge(kind);
        if (!cell.signed && gauge != null && cell.present() && "scalar".equals(VectorDial.classOf(gauge))) {
            double[] extrema = VehicleReadings.drivingDial(kind) ? VehicleReadings.drivingExtrema(feed, kind) : GaugeExtrema.fractions(feed, gauge);
            if (extrema != null && extrema.length > 1 && Double.isFinite(extrema[1]) && extrema[1] > 0) {
                cell.mark = cell.min + extrema[1] * (cell.max - cell.min);
                cell.note = ThemeData.fixed(cell.mark, decimals(cell.text), ".");
            }
        }
    }

    // ---- levels, tyres ------------------------------------------------------------------------------------------

    // ---- g-meter, compass, altitude ----------------------------------------------------------------------------

    // ---- shift light, clock, audio, monitor --------------------------------------------------------------------
}
