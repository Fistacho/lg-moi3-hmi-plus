package moi3.performance;

import java.util.Objects;

/** Monotonic, bounded history for one visible scope channel. */
final class SignalScopeHistory {
    static final int MAX_SECONDS = 120;
    static final int PERIOD_MS = 100;
    static final int CAPACITY = MAX_SECONDS * 1000 / PERIOD_MS + 1;
    private static final long BREAK_AFTER_MS = 3 * PERIOD_MS;

    private long[] times;
    private double[] values;
    private int start, size;
    private String signalId, source, unit;

    synchronized void sample(String id, SignalScopeReadings.Reading reading, long now) {
        if (!Objects.equals(id, signalId)) {
            clear();
            signalId = id;
        }
        if (reading != null && (!reading.source.equals(source) || !reading.unit.equals(unit))) {
            clear();
            source = reading.source;
            unit = reading.unit;
        }
        if (size != 0 && now < times[index(size - 1)]) clear();
        if (size != 0) {
            int last = index(size - 1);
            if (reading == null && Double.isNaN(values[last])) return;
            if (Math.floorDiv(now, PERIOD_MS) == Math.floorDiv(times[last], PERIOD_MS)) {
                if (reading == null) values[last] = Double.NaN;
                return;
            }
        } else if (reading == null) return;
        if (times == null) {
            times = new long[CAPACITY];
            values = new double[CAPACITY];
        }
        if (size == CAPACITY) {
            start = index(1);
            size--;
        }
        int next = index(size++);
        times[next] = now;
        values[next] = reading == null ? Double.NaN : reading.value;
    }

    synchronized void pause() {
        clear();
        times = null;
        values = null;
        signalId = source = unit = null;
    }

    synchronized int visibleSamples(long now, int seconds) {
        long cutoff = now - seconds * 1000L;
        int samples = 0;
        for (int i = 0; i < size; i++) {
            int point = index(i);
            if (times[point] >= cutoff && times[point] <= now && Double.isFinite(values[point])) samples++;
        }
        return samples;
    }

    private void clear() { start = size = 0; }
    private int index(int offset) { return (start + offset) % CAPACITY; }

    /**
     * Projects samples into the selected time window. The caller supplies capacity for the
     * bounded result; a NaN x coordinate separates segments interrupted by missing data.
     */
    synchronized int project(long now, int seconds, int pixels, float[] xs, float[] ys) {
        long span = Math.max(1, Math.min(MAX_SECONDS, seconds)) * 1000L;
        long cutoff = now - span;
        double low = Double.POSITIVE_INFINITY, high = Double.NEGATIVE_INFINITY;
        for (int i = 0; i < size; i++) {
            int point = index(i);
            if (times[point] < cutoff || times[point] > now || Double.isNaN(values[point])) continue;
            low = Math.min(low, values[point]);
            high = Math.max(high, values[point]);
        }
        int used = 0, lastColumn = -1, columnStart = 0;
        long lastValid = 0;
        boolean broken = false;
        for (int i = 0; i < size; i++) {
            int point = index(i);
            long time = times[point];
            if (time < cutoff || time > now) continue;
            double value = values[point];
            if (Double.isNaN(value)) {
                broken = true;
                continue;
            }
            float x = (float) (time - cutoff) / span;
            int column = Math.round(x * pixels);
            if (used > 0 && (broken || time - lastValid > BREAK_AFTER_MS)) {
                xs[used++] = Float.NaN;
                lastColumn = -1;
            }
            float y = high > low ? (float) ((value - low) / (high - low)) : 0.5f;
            if (column != lastColumn) {
                columnStart = used;
                xs[used] = x;
                ys[used++] = y;
            } else if (used == columnStart + 1) {
                if (y != ys[columnStart]) {
                    xs[used] = x;
                    ys[used++] = y;
                } else xs[columnStart] = x;
            } else {
                // Retain both extrema, in time order, even when a short spike shares a pixel.
                int last = used - 1;
                float earlier = ys[columnStart], later = ys[last];
                boolean newLow = y < Math.min(earlier, later);
                boolean newHigh = y > Math.max(earlier, later);
                if (newLow || newHigh) {
                    if (newLow && later > earlier || newHigh && later < earlier) {
                        xs[columnStart] = xs[last];
                        ys[columnStart] = later;
                    }
                    xs[last] = x;
                    ys[last] = y;
                }
            }
            lastValid = time;
            lastColumn = column;
            broken = false;
        }
        return used;
    }
}
