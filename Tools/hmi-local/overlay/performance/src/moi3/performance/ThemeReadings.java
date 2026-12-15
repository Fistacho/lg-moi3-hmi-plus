package moi3.performance;

import java.util.Map;

/**
 * Fills a ThemeData from the same sources the standard pages read (the tile feed, PerformanceValues, the audio and
 * monitor samplers), so a themed page always shows what its standard page would show, in the same units. Nothing
 * here touches a widget.
 */
final class ThemeReadings {
    /** Temperature axes and ideal bands in degrees C: engine oil, coolant, gearbox oil. */
    static final double[][] TEMP_AXIS = {{20, 140}, {20, 130}, {20, 130}};
    static final double[][] TEMP_IDEAL = {{90, 110}, {85, 105}, {75, 100}};
    /** One short word per signal (the three mini rings side by side are narrow), so the captions keep a readable size. */
    private static final String[] TEMP_NAMES = {"theme.oilShort", "theme.coolantShort", "instrument.gearboxShort"};
    private static final String[] TEMP_SIGNALS = {"oil", "coolant", "gearbox"};
    /** Top of the rev axis in thousand rpm, formatted once. */
    private static final String RPM_TOP = Integer.toString(VehicleReadings.RPM_MAX / 1000);
    /** Catalogue keys of the tyre captions and of the monitor gauges, spelled out once instead of joined on every refresh. */
    private static final String[] TYRE_KEYS = {"tile.position.frontLeft", "tile.position.frontRight", "tile.position.rearLeft", "tile.position.rearRight"};
    private static final String[] MONITOR_KEYS = {"tile.monitor.cpu", "tile.monitor.memory", "tile.monitor.storage", "tile.monitor.heap"};
    private static final String[] COMPASS_WORDS = {"N", "NE", "E", "SE", "S", "SW", "W", "NW"};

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
            case ThemeData.TEMPERATURE: temperature(kind, data, words, palette); return true;
            case ThemeData.ROWS3: temperatures(data, words, palette); return true;
            case ThemeData.ROWS2: levels(feed, data, words); return true;
            case ThemeData.TYRES: tyres(data, words); return true;
            case ThemeData.GMETER: gmeter(feed, data, state, now); return true;
            case ThemeData.COMPASS: compass(feed, data); return true;
            case ThemeData.ALTITUDE: altitude(feed, data); return true;
            case ThemeData.SHIFT: shift(feed, item, data, words); return true;
            case ThemeData.CLOCK: clock(data, state, now); return true;
            case ThemeData.VU: vu(data, words); return true;
            case ThemeData.SPECTRUM: spectrum(data, words); return true;
            case ThemeData.MONITOR: monitor(data, words); return true;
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

    private static int tempState(double value, double low, double high, double margin) {
        if (!Double.isFinite(value)) return -1;
        if (value < low) return 0;
        if (value <= high) return 1;
        return value <= high + margin ? 2 : 3;
    }

    private static int stateColor(int state, ThemePalette palette) {
        return state == 0 ? ThemePalette.COOL : state == 1 ? ThemePalette.OK : state == 2 ? ThemePalette.WARN : state == 3 ? ThemePalette.HOT : ThemePalette.DIM;
    }

    private static String stateKey(int state) {
        return state == 0 ? "instrument.cold" : state == 1 ? "instrument.ideal" : state == 2 ? "instrument.hot" : state == 3 ? "instrument.excessive" : "instrument.waiting";
    }

    private static double toUnit(double celsius, boolean fahrenheit) {
        return fahrenheit ? celsius * 1.8 + 32 : celsius;
    }

    /** One temperature cell: axis and ideal band of the signal (index into TEMP_*), reading as the standard page formats it. */
    static void temperatureCell(ThemeData.Cell cell, int index, boolean fahrenheit, String reading, String unit, ThemeData.Words words, ThemePalette palette, boolean band) {
        cell.value = number(reading);
        cell.text = reading;
        cell.unit = unit;
        cell.min = toUnit(TEMP_AXIS[index][0], fahrenheit);
        cell.max = toUnit(TEMP_AXIS[index][1], fahrenheit);
        double low = toUnit(TEMP_IDEAL[index][0], fahrenheit), high = toUnit(TEMP_IDEAL[index][1], fahrenheit);
        if (band) {
            cell.idealLow = low;
            cell.idealHigh = high;
        }
        int state = tempState(cell.value, low, high, fahrenheit ? 18 : 10);
        cell.color = state < 0 ? 0 : stateColor(state, palette);
        cell.tag = state < 0 ? "" : ThemeKit.up(words, stateKey(state));
        cell.tagColor = state < 0 ? ThemePalette.DIM : stateColor(state, palette);
        cell.minText = ThemeKit.scaleLabel(cell.min, ".");
        cell.maxText = ThemeKit.scaleLabel(cell.max, ".");
    }

    private static void temperature(int kind, ThemeData data, ThemeData.Words words, ThemePalette palette) {
        data.begin(ThemeData.TEMPERATURE, 1);
        String signal = new String[] {"gearbox", "coolant", "oil"}[kind - 3];
        int index = signal.equals("oil") ? 0 : signal.equals("coolant") ? 1 : 2;
        String unit = PerformancePage.values.temperatureUnit();
        temperatureCell(data.cell(0), index, "\u00b0F".equals(unit), PerformancePage.values.temperature(signal), unit, words, palette, true);
    }

    private static void temperatures(ThemeData data, ThemeData.Words words, ThemePalette palette) {
        data.begin(ThemeData.ROWS3, 3);
        String unit = PerformancePage.values.temperatureUnit();
        String[] order = {"gearbox", "oil", "coolant"};
        int[] index = {2, 0, 1};
        for (int i = 0; i < 3; i++) {
            ThemeData.Cell cell = data.cell(i);
            temperatureCell(cell, index[i], "\u00b0F".equals(unit), PerformancePage.values.temperature(order[i]), unit, words, palette, false);
            cell.label = ThemeKit.up(words, TEMP_NAMES[index[i]]);
            cell.note = cell.tag;
        }
    }

    // ---- levels, tyres ------------------------------------------------------------------------------------------

    private static void levels(Map<?, ?> feed, ThemeData data, ThemeData.Words words) {
        Double[] levels = {VehicleReadings.percentage(feed, "fuel"), VehicleReadings.percentage(feed, "soc")};
        String[] amounts = {VehicleReadings.remaining(feed, 0), VehicleReadings.remaining(feed, 1)};
        boolean second = levels[1] != null || !"--".equals(amounts[1]);
        data.begin(second ? ThemeData.ROWS2 : ThemeData.SCALAR, second ? 2 : 1);
        for (int i = 0; i < (second ? 2 : 1); i++) {
            ThemeData.Cell cell = data.cell(i);
            Double level = levels[i];
            cell.label = ThemeKit.up(words, i == 0 ? "tile.fuel" : "tile.battery");
            cell.value = level == null ? Double.NaN : level;
            cell.text = level == null ? "--" : Long.toString(Math.round(level));
            cell.unit = level == null ? "" : "%";
            cell.min = 0;
            cell.max = 100;
            boolean amount = !"--".equals(amounts[i]);
            cell.note = amount ? amounts[i] : "";
            if (!second) cell.tag = cell.note;
            if (level != null && level <= 15) cell.color = level <= 8 ? ThemePalette.HOT : ThemePalette.WARN;
            cell.minText = "0";
            cell.maxText = "100";
            ThemeKit.normal(cell);
        }
    }

    private static void tyres(ThemeData data, ThemeData.Words words) {
        data.begin(ThemeData.TYRES, 4);
        PerformanceValues values = PerformancePage.values;
        for (int i = 0; i < 4; i++) {
            ThemeData.Cell cell = data.cell(i);
            String measured = values.tyre(i), target = values.tyreTarget(i);
            cell.label = ThemeKit.up(words, TYRE_KEYS[i]);
            cell.text = measured;
            cell.value = number(measured);
            double goal = number(target);
            cell.min = 0;
            cell.max = Double.isFinite(goal) && goal > 0 ? goal * 1.4 : Math.max(1, Double.isFinite(cell.value) ? cell.value * 1.4 : 1);
            if (Double.isFinite(goal) && goal > 0) cell.mark = goal;
            // Target as a small suffix after the figure ("2.1 / 2.4"); the unit stays next to the figure.
            boolean known = Double.isFinite(goal) && goal > 0 && !"--".equals(measured);
            cell.unit = "--".equals(measured) ? "" : values.tyreUnit(i);
            cell.note = known ? "/ " + target : "";
            if (values.tyrePressureWarning(i)) cell.color = ThemePalette.WARN;
            ThemeKit.normal(cell);
        }
        data.footer = "";
    }

    // ---- g-meter, compass, altitude ----------------------------------------------------------------------------

    private static void gmeter(Map<?, ?> feed, ThemeData data, State state, long now) {
        data.begin(ThemeData.GMETER, 1);
        DialTileReadings reading = DialTileReadings.read(feed, 8);
        ThemeData.Cell cell = data.cell(0);
        cell.text = reading.valid ? reading.text : "--";
        cell.unit = reading.valid ? "g" : "";
        cell.value = reading.valid ? reading.value : Double.NaN;
        if (reading.valid) {
            // The standard dial turns its pointer by the angle, positive to the right, 0 at the top (acceleration).
            double a = Math.toRadians(reading.angle);
            data.lateral = reading.value * Math.sin(a);
            data.longitudinal = reading.value * Math.cos(a);
            data.lateralText = ThemeData.fixed(data.lateral, 2, ".");
            data.longitudinalText = ThemeData.fixed(data.longitudinal, 2, ".");
            if (-data.lateral >= state.peakLeft || now - state.peakLeftAt > 2000) {
                state.peakLeft = Math.max(0, -data.lateral);
                state.peakLeftAt = now;
            }
            if (data.lateral >= state.peakRight || now - state.peakRightAt > 2000) {
                state.peakRight = Math.max(0, data.lateral);
                state.peakRightAt = now;
            }
        }
        // Peaks belong to a reading: after the signal is lost there is nothing to hold (no data, no marks).
        data.peakLeft = reading.valid ? state.peakLeft : 0;
        data.peakRight = reading.valid ? state.peakRight : 0;
    }

    private static void compass(Map<?, ?> feed, ThemeData data) {
        data.begin(ThemeData.COMPASS, 1);
        DialTileReadings reading = DialTileReadings.read(feed, 12);
        if (!reading.valid) return;
        double heading = ((reading.value % 360) + 360) % 360;
        data.heading = heading;
        data.headingText = reading.text;
        data.headingWord = COMPASS_WORDS[(int) Math.floor((heading + 22.5) / 45) % 8];
    }

    private static void altitude(Map<?, ?> feed, ThemeData data) {
        data.begin(ThemeData.ALTITUDE, 1);
        DialTileReadings reading = DialTileReadings.read(feed, 10);
        ThemeData.Cell cell = data.cell(0);
        cell.value = reading.valid ? reading.value : Double.NaN;
        cell.text = reading.valid ? reading.text : "--";
        cell.unit = reading.valid ? reading.unit : "";
    }

    // ---- shift light, clock, audio, monitor --------------------------------------------------------------------

    private static void shift(Map<?, ?> feed, PerformancePage.PerformanceItem item, ThemeData data, ThemeData.Words words) {
        data.begin(ThemeData.SHIFT, 1);
        VehicleReadings.Dial rpm = VehicleReadings.dial(feed, VehicleReadings.ENGINE_SPEED);
        VehicleReadings.Dial speed = VehicleReadings.dial(feed, VehicleReadings.REAL_SPEED);
        ThemeData.Cell cell = data.cell(0);
        cell.value = rpm.valid ? rpm.value : Double.NaN;
        cell.text = rpm.valid ? rpm.text : "--";
        cell.unit = rpm.valid ? "rpm" : "";
        cell.min = 0;
        cell.max = VehicleReadings.RPM_MAX;
        cell.minText = "0";
        cell.maxText = RPM_TOP;
        data.speedText = speed.valid ? speed.text : "--";
        data.speedUnit = speed.valid ? speed.unit : "";
        data.redline = (double) VehicleReadings.RPM_REDLINE / VehicleReadings.RPM_MAX;
        data.stage = item.shiftStage == ShiftCue.Stage.RED ? 2 : item.shiftStage == ShiftCue.Stage.YELLOW ? 1 : 0;
        if (data.stage == 2) data.cue = words.text("theme.shift");
    }

    private static void clock(ThemeData data, State state, long now) {
        data.begin(ThemeData.CLOCK, 0);
        if (state.clockPoll < 0 || now - state.clockPoll >= 1000) {
            state.clockPoll = now;
            state.clockSecond = NavTileGuidance.carClockSecond();
        }
        int second = state.clockSecond;
        if (second != state.cachedSecond) {
            applyClock(data, second);
            state.cachedSecond = second;
            state.cachedText = data.clockText;
            state.cachedSeconds = data.clockSeconds;
        } else {
            data.clockSecond = second;
            data.clockText = state.cachedText;
            data.clockSeconds = state.cachedSeconds;
        }
    }

    static void applyClock(ThemeData data, int second) {
        data.clockSecond = second;
        if (second < 0) return;
        data.clockText = String.format(java.util.Locale.ROOT, "%02d:%02d", second / 3600 % 24, second / 60 % 60);
        data.clockSeconds = String.format(java.util.Locale.ROOT, "%02d", second % 60);
    }

    private static void vu(ThemeData data, ThemeData.Words words) {
        data.begin(ThemeData.VU, 2);
        double[] samples = PlaybackFeed.latest();
        data.available = samples != null;
        applyVu(data, samples, words);
    }

    static void applyVu(ThemeData data, double[] samples, ThemeData.Words words) {
        data.available = samples != null;
        for (int i = 0; i < 2; i++) {
            ThemeData.Cell cell = data.cell(i);
            cell.label = i == 0 ? "L" : "R";
            cell.min = -40;
            cell.max = 0;
            cell.value = samples == null || !Double.isFinite(samples[i]) ? Double.NaN : Math.max(-40, Math.min(0, samples[i]));
            cell.text = "";
        }
        data.footer = samples == null ? words.text("theme.noSignal") : "";
    }

    private static void spectrum(ThemeData data, ThemeData.Words words) {
        data.begin(ThemeData.SPECTRUM, 0);
        applySpectrum(data, PlaybackFeed.latest(), words);
    }

    static void applySpectrum(ThemeData data, double[] samples, ThemeData.Words words) {
        data.bandsValid = samples != null && samples.length >= 2 + ThemeData.BANDS_COUNT;
        for (int i = 0; i < ThemeData.BANDS_COUNT; i++)
            data.bands[i] = data.bandsValid ? Math.max(0, Math.min(1, (samples[i + 2] + 65) / 65)) : 0;
        data.footer = data.bandsValid ? "" : words.text("theme.noSignal");
    }

    private static void monitor(ThemeData data, ThemeData.Words words) {
        data.begin(ThemeData.MONITOR, 4);
        applyMonitor(data, HmiMonitorPage.latestSnapshot(), words);
    }

    static void applyMonitor(ThemeData data, HmiMonitorReadings.Snapshot snapshot, ThemeData.Words words) {
        double[] values = {snapshot.cpu, snapshot.memory, snapshot.storage, snapshot.heap};
        for (int i = 0; i < 4; i++) {
            ThemeData.Cell cell = data.cell(i);
            cell.label = ThemeKit.up(words, MONITOR_KEYS[i]);
            cell.value = Double.isFinite(values[i]) ? values[i] : Double.NaN;
            cell.text = Double.isFinite(values[i]) ? Long.toString(Math.round(values[i])) : "--";
            cell.unit = Double.isFinite(values[i]) ? "%" : "";
            cell.min = 0;
            cell.max = 100;
            if (Double.isFinite(values[i]) && values[i] >= 90) cell.color = ThemePalette.HOT;
            else if (Double.isFinite(values[i]) && values[i] >= 75) cell.color = ThemePalette.WARN;
            ThemeKit.normal(cell);
        }
        long s = snapshot.uptimeSeconds;
        data.footer = s < 0 ? "" : words.text("tile.monitor.uptime") + "  " + String.format(java.util.Locale.ROOT, "%02d:%02d:%02d", s / 3600, s / 60 % 60, s % 60);
    }
}
