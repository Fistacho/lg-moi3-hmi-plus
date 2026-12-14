package moi3.performance;

import moi3.i18n.HmiLanguage;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.function.Supplier;

/** The scalar vehicle readings displayed by the supported custom tile pages. */
final class SignalScopeReadings {
    static final String DEFAULT_FIRST = "engine-speed";
    static final String DEFAULT_SECOND = "boost-pressure";
    private static final String[] WHEELS = {"fl", "fr", "rl", "rr"};
    private static final String[] LOCATIONS = {"frontLeft", "frontRight", "rearLeft", "rearRight"};
    private static final List<Signal> CATALOG = catalog();
    private static final Map<String, Signal> BY_ID = byId();

    private SignalScopeReadings() {}

    static int size() { return CATALOG.size(); }
    static Signal at(int index) { return CATALOG.get(index); }
    static Signal find(String id) { return BY_ID.get(id); }
    static int index(String id) { return CATALOG.indexOf(find(id)); }

    static Set<String> demand(String first, String second) {
        Set<String> ids = new LinkedHashSet<>();
        for (String id : new String[]{first, second}) {
            Signal signal = find(id);
            if (signal != null) ids.addAll(signal.feedIds);
        }
        return ids;
    }

    private static Map<String, Signal> byId() {
        Map<String, Signal> signals = new LinkedHashMap<>();
        for (Signal signal : CATALOG) signals.put(signal.id, signal);
        return signals;
    }

    private static List<Signal> catalog() {
        List<Signal> signals = new ArrayList<>();
        signals.add(vehicle(DEFAULT_FIRST, "engineSpeed", VehicleReadings.ENGINE_SPEED,
            Collections.singletonList("rpm"), feed -> "rpm"));
        signals.add(sport(DEFAULT_SECOND, "boost", 7, "sport.pressure"));
        signals.add(sport("g-meter", "gMeter", 8, "accel.lateral", "accel.longitudinal"));
        signals.add(sport("power", "power", 9, "sport.power"));
        signals.add(vehicle("brake-pressure", "brakePressure", VehicleReadings.BRAKE));
        signals.add(vehicle("accelerator", "accelerator", VehicleReadings.ACCELERATOR));
        signals.add(vehicle("relative-boost", "relativeBoost", VehicleReadings.RSI_REL_BOOST));
        signals.add(vehicle("engine-power", "enginePower", VehicleReadings.RSI_POWER));
        signals.add(vehicle("absolute-boost", "absoluteBoost", VehicleReadings.RSI_ABS_BOOST));

        signals.add(vehicle("battery-voltage", "batteryVoltage", 1,
            VehicleReadings.demand(1), VehicleReadings::voltageSignal));
        signals.add(vehicle("hv-battery", "hvBattery", VehicleReadings.SOC));
        signals.add(vehicle("electric-energy", "electricEnergy", VehicleReadings.ELECTRIC));

        for (int wheel = 0; wheel < WHEELS.length; wheel++) {
            signals.add(tyrePressure(wheel));
            signals.add(tyreTarget(wheel));
            signals.add(temperature("tyre-temperature-" + WHEELS[wheel],
                wheelLabel(wheel, () -> TileText.text("tile.page.tyreTemperatures")), "t" + WHEELS[wheel]));
        }
        signals.add(temperature("gearbox-oil", pageLabel("gearboxOil"), "gearbox"));
        signals.add(temperature("coolant", pageLabel("coolant"), "coolant"));
        signals.add(temperature("oil", pageLabel("oil"), "oil"));

        signals.add(sport("altitude", "altitude", 10, "altitude"));
        signals.add(sport("steering-angle", "steering", 11, "steeringWheelAngle"));
        signals.add(sport("heading", "compass", 12, "heading"));
        signals.add(vehicle("yaw-rate", "yaw", VehicleReadings.YAW));
        signals.add(vehicle("wheel-angle", "wheelAngle", VehicleReadings.WHEEL));

        signals.add(new Signal("fuel-level", pageLabel("fuelLevel"), Collections.singletonList("fuel"), feed -> {
            Double value = fresh(feed, "fuel") ? VehicleReadings.percentage(feed, "fuel") : null;
            return value == null ? null : new Reading("fuel", Long.toString(Math.round(value)), "%", value);
        }));
        signals.add(remaining(0, "fuel-remaining", "fuel.remaining", "L", "Remaining fuel"));
        signals.add(remaining(1, "battery-remaining", "battery.remainingEnergy", "kWh", "Remaining battery energy"));
        signals.add(vehicle("road-speed", "realSpeed", VehicleReadings.REAL_SPEED));
        signals.add(vehicle("drive-torque", "torque", VehicleReadings.CAR_TORQUE,
            VehicleReadings.demand(VehicleReadings.CAR_TORQUE), VehicleReadings::torqueSignal));
        signals.add(vehicle("fuel-short-term", "shortConsumptionPrimary", VehicleReadings.SHORT_CONSUMPTION_PRIMARY));
        signals.add(vehicle("battery-short-term", "shortConsumptionSecondary", VehicleReadings.SHORT_CONSUMPTION_SECONDARY));
        signals.add(vehicle("fuel-long-term", "longConsumptionPrimary", VehicleReadings.LONG_CONSUMPTION_PRIMARY));
        signals.add(vehicle("battery-long-term", "longConsumptionSecondary", VehicleReadings.LONG_CONSUMPTION_SECONDARY));
        return Collections.unmodifiableList(signals);
    }

    private static Supplier<String> pageLabel(String key) {
        return () -> TileText.text("tile.page." + key);
    }

    private static Supplier<String> wheelLabel(int wheel, Supplier<String> label) {
        return () -> label.get() + " · " + TileText.text("tile.position." + LOCATIONS[wheel]);
    }

    private static Signal vehicle(String id, String label, int kind) {
        List<String> ids = VehicleReadings.demand(kind);
        return vehicle(id, label, kind, ids, feed -> ids.get(0));
    }

    private static Signal vehicle(String id, String label, int kind, List<String> ids,
                                  Function<Map<?, ?>, String> source) {
        return new Signal(id, pageLabel(label), ids, feed -> {
            String feedId = source.apply(feed);
            if (!fresh(feed, feedId)) return null;
            VehicleReadings.Dial reading = VehicleReadings.dial(feed, kind);
            if (!reading.valid) return null;
            String unit = reading.unit;
            if ("Normalized".equals(unit)) unit = TileText.text("tile.vehicle.normalized");
            else if ("Norm. sample".equals(unit)) unit = TileText.text("tile.vehicle.normalizedSample");
            return new Reading(feedId, reading.text, unit, reading.value);
        });
    }

    private static Signal sport(String id, String label, int kind, String... ids) {
        return new Signal(id, pageLabel(label), Arrays.asList(ids), feed -> {
            for (String feedId : ids) if (!fresh(feed, feedId)) return null;
            DialTileReadings reading = DialTileReadings.read(feed, kind, false);
            return reading.valid && (kind != 11 || Math.abs(reading.value) <= 800)
                ? new Reading(ids[0], reading.text, reading.unit, reading.value) : null;
        });
    }

    private static Signal temperature(String id, Supplier<String> label, String feedId) {
        return new Signal(id, label, Collections.singletonList(feedId), feed ->
            fresh(feed, feedId) ? Reading.parse(feedId, PerformanceValues.temperature(feed, feedId),
                PerformanceValues.temperatureUnit(feed)) : null);
    }

    private static Signal tyrePressure(int wheel) {
        String feedId = WHEELS[wheel];
        return new Signal("tyre-pressure-" + feedId, wheelLabel(wheel, () -> TileText.text("tile.page.tyrePressures")),
            Collections.singletonList(feedId), feed -> {
                if (!fresh(feed, feedId)) return null;
                String unit = field(feed, feedId + ".unit"), preference = field(feed, "pressure.preference");
                return Reading.parse(feedId, TyrePressure.reading(field(feed, feedId + ".raw"), unit, preference),
                    DisplayUnits.pressureUnit(preference, TyrePressure.unit(unit)));
            });
    }

    private static Signal tyreTarget(int wheel) {
        String prefix = "tyre.target.";
        String wheelId = WHEELS[wheel];
        return new Signal("tyre-target-" + wheelId, wheelLabel(wheel, () -> text("scope.tyreTarget", "Target tyre pressure")),
            Arrays.asList(prefix + wheelId, prefix + WHEELS[wheel ^ 1]), feed -> {
                int source = PerformanceValues.axleTargetWheel(feed, wheel);
                if (source < 0) return null;
                String feedId = prefix + WHEELS[source];
                if (!fresh(feed, feedId)) return null;
                String unit = TyrePressure.unit(field(feed, feedId + ".unit"));
                return Reading.parse(feedId, PerformanceValues.wheelTarget(feed, source),
                    DisplayUnits.pressureUnit(field(feed, "pressure.preference"), unit));
            });
    }

    private static Signal remaining(int index, String id, String feedId, String unit, String label) {
        return new Signal(id, () -> text("scope." + id, label), Collections.singletonList(feedId), feed -> {
            Double value = VehicleReadings.remainingAmount(feed, index);
            return value == null ? null : new Reading(feedId,
                BigDecimal.valueOf(value).setScale(2, RoundingMode.HALF_UP).toPlainString(), unit, value);
        });
    }

    static String text(String key, String fallback) {
        return HmiLanguage.text(TileText.MODULE, key, fallback);
    }

    private static String field(Map<?, ?> feed, String key) {
        Object value = feed.get(key);
        return value instanceof String ? (String) value : "";
    }

    private static boolean fresh(Map<?, ?> feed, String id) {
        return id != null && "VALID".equals(field(feed, id + ".state")) && VehicleReadings.usable(feed, id) != null;
    }

    static final class Signal {
        final String id;
        private final Supplier<String> label;
        private final List<String> feedIds;
        private final Function<Map<?, ?>, Reading> reader;

        private Signal(String id, Supplier<String> label, List<String> feedIds, Function<Map<?, ?>, Reading> reader) {
            this.id = id;
            this.label = label;
            this.feedIds = feedIds;
            this.reader = reader;
        }

        String label() { return label.get(); }
        Reading read(Map<?, ?> feed) { return reader.apply(feed); }
    }

    static final class Reading {
        final String source, text, unit;
        final double value;

        private Reading(String source, String text, String unit, double value) {
            this.source = source;
            this.text = text;
            this.unit = unit;
            this.value = value;
        }

        String display() { return unit.isEmpty() ? text : text + " " + unit; }

        static Reading parse(String source, String text, String unit) {
            try {
                double value = Double.parseDouble(text);
                return Double.isFinite(value) ? new Reading(source, text, unit, value) : null;
            } catch (NumberFormatException unavailable) {
                return null;
            }
        }
    }
}
