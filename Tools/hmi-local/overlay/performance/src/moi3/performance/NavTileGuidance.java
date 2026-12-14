package moi3.performance;

import de.vw.mib.appadapter.seat_navtile.dependencies.DependencyProvider;
import de.vw.mib.asl.ASLTimeAndDateServiceTarget;
import de.vw.mib.asl.framework.api.framework.ASLFrameworkFactory;
import de.vw.mib.properties.values.ResourceDescriptor;
import generated.de.vw.mib.appadapter.seatnavtile.GuidanceModelApiCallback;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.dsi.ifc.global.ResourceLocator;
import org.osgi.framework.BundleContext;
import org.osgi.framework.ServiceReference;

/** Feeds the existing factory Navigation tile model while its map is projected. */
public final class NavTileGuidance {
    static final String STATE_FILE = "moi3-aa-cluster-navigation.state";
    private static final int SNAPSHOT_BYTES = 88;
    private static final int MAGIC = 0x314e4141;
    private static final long MAX_AGE = 120000;
    private static final Pattern CLOCK = Pattern.compile("([0-9]{1,2}):([0-5][0-9])(?: ([AP]M))?");
    private static final Map<DependencyProvider, Binding> bindings = new WeakHashMap<>();
    private static volatile Snapshot latest;

    private NavTileGuidance() {}

    public static synchronized GuidanceModelApiCallback onFactoryCallback(DependencyProvider provider) {
        Binding binding = bindings.get(provider);
        if (binding == null) {
            binding = new Binding(provider.guidanceCallback());
            bindings.put(provider, binding);
        }
        return binding;
    }

    public static synchronized boolean projected(DependencyProvider provider) {
        Binding binding = bindings.get(provider);
        return binding != null && binding.projected;
    }

    static void refresh(Path directory) {
        try {
            latest = Snapshot.decode(NavTileMapBinding.bounded(directory.resolve(STATE_FILE), SNAPSHOT_BYTES));
        } catch (IOException ignored) {
            latest = null;
        }
    }

    static void clear() { latest = null; }

    static boolean tick(boolean projected) {
        List<Binding> current;
        synchronized (NavTileGuidance.class) { current = new ArrayList<>(bindings.values()); }
        long now = System.currentTimeMillis();
        Snapshot snapshot = latest;
        boolean ownsTile = projected && snapshot != null && !current.isEmpty();
        Snapshot active = snapshot != null && snapshot.active && fresh(snapshot.sampled, now) ? snapshot : null;
        for (Binding binding : current) binding.apply(ownsTile, active, now);
        return ownsTile;
    }

    private static boolean fresh(long sample, long now) {
        return sample > 0 && sample <= now && now - sample < MAX_AGE;
    }

    static final class Snapshot {
        final long sampled, estimated;
        final int duration, distance, maneuver;
        final int arrivalSecond;
        final boolean active;

        Snapshot(long sampled, long estimated, int duration, int distance, int maneuver, boolean active, int arrivalSecond) {
            this.sampled = sampled;
            this.estimated = estimated;
            this.duration = duration;
            this.distance = distance;
            this.maneuver = maneuver;
            this.active = active;
            this.arrivalSecond = arrivalSecond;
        }

        static Snapshot decode(byte[] bytes) {
            if (bytes.length != SNAPSHOT_BYTES) return null;
            ByteBuffer data = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN);
            long sampled = data.getLong(), estimate = data.getLong();
            if (data.getInt() != MAGIC) return null;
            int active = data.getInt();
            if ((active != 0 && active != 1) || data.getShort(42) <= 0) return null;
            int duration = data.getInt();
            data.getInt(); // Destination distance belongs to the cluster estimate.
            int step = data.getInt(), type = data.getInt();
            if (sampled < 0 || (active == 1 && sampled == 0) || estimate < 0 || estimate > sampled || duration < -1 || duration > 604800 ||
                step < -1 || step > 20000000 || type < 0 || type > 50) return null;
            int end = 44;
            while (end < 56 && bytes[end] != 0) end++;
            int arrival = clockSecond(new String(bytes, 44, end - 44, StandardCharsets.US_ASCII));
            return new Snapshot(sampled, estimate, duration, step, type, active == 1, arrival);
        }

        long remaining(long now) {
            if (duration < 0 || !fresh(estimated, now)) return -1;
            return Math.max(0, duration * 1000L - (now - estimated));
        }
    }

    static int clockSecond(String value) {
        Matcher match = CLOCK.matcher(value);
        if (!match.matches()) return -1;
        int hour = Integer.parseInt(match.group(1));
        String period = match.group(3);
        if (period == null && hour > 23 || period != null && (hour < 1 || hour > 12)) return -1;
        if (period != null) hour = hour % 12 + ("PM".equals(period) ? 12 : 0);
        return (hour * 60 + Integer.parseInt(match.group(2))) * 60;
    }

    static int carClockSecond() {
        try {
            BundleContext context = ASLFrameworkFactory.getASLFrameworkAPI().getServices().getBundleContext();
            ServiceReference reference = context.getServiceReference(ASLTimeAndDateServiceTarget.class.getName());
            if (reference == null) return -1;
            try {
                ASLTimeAndDateServiceTarget clock = (ASLTimeAndDateServiceTarget)context.getService(reference);
                if (clock == null) return -1;
                int[] time = clock.getCurrentDateAndTimeAsIntArray();
                if (time == null || time.length < 6 || time[0] < 2000 || time[3] < 0 || time[3] > 23 ||
                    time[4] < 0 || time[4] > 59 || time[5] < 0 || time[5] > 59) return -1;
                return time[3] * 3600 + time[4] * 60 + time[5];
            } finally {
                context.ungetService(reference);
            }
        } catch (RuntimeException | LinkageError unavailable) {
            return -1;
        }
    }

    static long clockDeadline(Snapshot route, long now, int localSecond) {
        if (localSecond < 0 || route.arrivalSecond < 0 || !fresh(route.estimated, now)) return -1;
        long localAtEstimate = Math.floorMod(localSecond - (now - route.estimated) / 1000, 86400);
        long delta = Math.floorMod(route.arrivalSecond - localAtEstimate, 86400);
        if (delta >= 86341) delta = 0; // Minute-resolution ETA just passed.
        return delta <= 43200 ? route.estimated + delta * 1000 : -1;
    }

    static String arrow(int maneuver) {
        switch (maneuver) {
            case 1: case 2: case 36: return "straight";
            case 3: case 5: case 13: case 21: case 25: case 27: return "slight-left";
            case 4: case 6: case 14: case 22: case 26: case 28: return "slight-right";
            case 7: case 15: case 23: return "left";
            case 8: case 16: case 24: return "right";
            case 9: case 17: return "sharp-left";
            case 10: case 18: return "sharp-right";
            case 11: case 19: return "uturn-left";
            case 12: case 20: return "uturn-right";
            case 32: case 33: case 43: case 44: return "roundabout-cw";
            case 34: case 35: case 45: case 46: return "roundabout-ccw";
            case 39: case 40: case 41: case 42: return "destination";
            default: return null;
        }
    }

    static final class Binding implements GuidanceModelApiCallback {
        private final GuidanceModelApiCallback ui;
        volatile boolean projected;
        private boolean nativeRoute;
        private long nativeTime = -1;
        private int nativePercent = 100;
        private ResourceLocator nativeIcon;
        private String nativeDistance = "", nativeUnit = "";
        private boolean active;
        private long minute = Long.MIN_VALUE;
        private int maneuver = -1, distance = -2;
        private long estimatedClock, clockExpiry = -1;
        private int clockArrival = -1;

        Binding(GuidanceModelApiCallback ui) { this.ui = ui; }

        synchronized void apply(boolean showProjection, Snapshot route, long now) {
            if (!showProjection) {
                if (!projected) return;
                projected = false;
                clockArrival = -1;
                ui._update_getNextManeuverArrowIcon(nativeIcon);
                ui._update_getNextManeuverDistance(nativeDistance, nativeUnit);
                ui._update_getManeuverPercent(nativePercent);
                ui._update_getTravelInformationTime(nativeTime);
                ui._update_getRouteActive(nativeRoute);
                return;
            }
            boolean entering = !projected;
            projected = true;
            boolean routeActive = route != null;
            int turn = routeActive ? route.maneuver : 0;
            int meters = routeActive && turn != 0 ? route.distance : -1;
            long remaining = routeActive ? route.remaining(now) : -1;
            if (routeActive && remaining < 0 && route.duration < 0 && route.arrivalSecond >= 0 && fresh(route.estimated, now)) {
                if (clockArrival != route.arrivalSecond || clockExpiry < 0 && estimatedClock != route.estimated) {
                    clockArrival = route.arrivalSecond;
                    estimatedClock = route.estimated;
                    clockExpiry = clockDeadline(route, now, carClockSecond());
                }
                if (clockExpiry >= 0) remaining = Math.max(0, clockExpiry - now);
            } else clockArrival = -1;
            long rounded = remaining < 0 ? -1 : (remaining + 30000) / 60000;
            if (entering) ui._update_getManeuverPercent(100);
            if (entering || turn != maneuver) {
                String name = arrow(turn);
                String uri = name == null ? null : TileIcons.navigationUri(name);
                ui._update_getNextManeuverArrowIcon(uri == null ? null : new ResourceDescriptor(uri));
                maneuver = turn;
            }
            if (entering || meters != distance) {
                if (meters < 0) ui._update_getNextManeuverDistance("", "");
                else if (meters < 1000) ui._update_getNextManeuverDistance(Integer.toString(meters), "m");
                else ui._update_getNextManeuverDistance(String.format(Locale.getDefault(), "%.1f", meters / 1000.0), "km");
                distance = meters;
            }
            if (entering || rounded != minute) {
                ui._update_getTravelInformationTime(remaining);
                minute = rounded;
            }
            if (entering || routeActive != active) {
                ui._update_getRouteActive(routeActive);
                active = routeActive;
            }
        }

        @Override public synchronized void _update_getRouteActive(boolean value) {
            nativeRoute = value;
            if (!projected) ui._update_getRouteActive(value);
        }
        @Override public synchronized void _update_getTravelInformationTime(long value) {
            nativeTime = value;
            if (!projected) ui._update_getTravelInformationTime(value);
        }
        @Override public synchronized void _update_getManeuverPercent(int value) {
            nativePercent = value;
            if (!projected) ui._update_getManeuverPercent(value);
        }
        @Override public synchronized void _update_getNextManeuverArrowIcon(ResourceLocator value) {
            nativeIcon = value;
            if (!projected) ui._update_getNextManeuverArrowIcon(value);
        }
        @Override public synchronized void _update_getNextManeuverDistance(String value, String unit) {
            nativeDistance = value;
            nativeUnit = unit;
            if (!projected) ui._update_getNextManeuverDistance(value, unit);
        }
        @Override public void _update_isNextManeuverAvailable(boolean value) {
            ui._update_isNextManeuverAvailable(value);
        }
        @Override public void _update_getManeuversNames(String[] value) {
            ui._update_getManeuversNames(value);
        }
    }
}
