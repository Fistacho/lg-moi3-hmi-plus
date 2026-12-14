package moi3.performance;

import java.io.BufferedReader;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;

/** Read-only Linux head-unit readings. One sampler owns the CPU counters and history. */
final class HmiMonitorReadings {
    static final int HISTORY_LENGTH = 60;
    static final Snapshot EMPTY = new Snapshot(-1, Double.NaN, Double.NaN, Double.NaN, Double.NaN,
        new double[0]);

    private final Path proc;
    private final Path storage;
    private final double[] history = new double[HISTORY_LENGTH];
    private int historyLength;
    private CpuCounters previousCpu;

    HmiMonitorReadings(Path proc, Path storage) {
        this.proc = proc;
        this.storage = storage;
    }

    Snapshot sample() {
        long uptime = -1;
        try (BufferedReader source = reader("uptime")) {
            uptime = uptimeSeconds(source.readLine());
        } catch (IOException | SecurityException unavailable) { }

        CpuCounters counters = null;
        try (BufferedReader source = reader("stat")) {
            counters = CpuCounters.parse(source.readLine());
        } catch (IOException | SecurityException unavailable) { }
        double cpu = CpuCounters.usage(previousCpu, counters);
        previousCpu = counters;
        if (historyLength == history.length) {
            System.arraycopy(history, 1, history, 0, history.length - 1);
        } else {
            historyLength++;
        }
        history[historyLength - 1] = cpu;

        double memory = Double.NaN;
        try (BufferedReader source = reader("meminfo")) {
            memory = memoryPercent(source);
        } catch (IOException | SecurityException unavailable) { }

        double disk = Double.NaN;
        try {
            java.nio.file.FileStore filesystem = Files.getFileStore(storage);
            disk = usedPercent(filesystem.getTotalSpace(), filesystem.getUnallocatedSpace());
        } catch (IOException | SecurityException unavailable) { }

        Runtime jvm = Runtime.getRuntime();
        double heap = usedPercent(jvm.maxMemory(), jvm.maxMemory() - (jvm.totalMemory() - jvm.freeMemory()));
        return new Snapshot(uptime, cpu, memory, disk, heap, Arrays.copyOf(history, historyLength));
    }

    private BufferedReader reader(String name) throws IOException {
        return Files.newBufferedReader(proc.resolve(name), StandardCharsets.US_ASCII);
    }

    static long uptimeSeconds(String line) {
        if (line == null || line.isEmpty()) return -1;
        try {
            double seconds = Double.parseDouble(line.trim().split("\\s+", 2)[0]);
            return Double.isFinite(seconds) && seconds >= 0 && seconds < Long.MAX_VALUE ? (long) seconds : -1;
        } catch (NumberFormatException unavailable) {
            return -1;
        }
    }

    static double memoryPercent(BufferedReader source) throws IOException {
        long total = -1;
        long available = -1;
        String line;
        while ((line = source.readLine()) != null) {
            if (line.startsWith("MemTotal:")) total = memoryKib(line);
            if (line.startsWith("MemAvailable:")) available = memoryKib(line);
            if (total >= 0 && available >= 0) break;
        }
        return usedPercent(total, available);
    }

    private static long memoryKib(String line) {
        String[] parts = line.trim().split("\\s+");
        if (parts.length != 3 || !"kB".equals(parts[2])) return -1;
        try {
            return Long.parseLong(parts[1]);
        } catch (NumberFormatException unavailable) {
            return -1;
        }
    }

    static double usedPercent(long total, long available) {
        return total > 0 && available >= 0 && available <= total ? (total - available) * 100.0 / total : Double.NaN;
    }

    static final class CpuCounters {
        private final long[] fields;

        private CpuCounters(long[] fields) {
            this.fields = fields;
        }

        static CpuCounters parse(String line) {
            if (line == null) return null;
            String[] parts = line.trim().split("\\s+");
            if (parts.length < 5 || !"cpu".equals(parts[0])) return null;
            // Guest counters are already included in user/nice; omitted fields can be zero.
            long[] fields = new long[8];
            try {
                for (int i = 0; i < fields.length && i + 1 < parts.length; i++) {
                    fields[i] = Long.parseLong(parts[i + 1]);
                    if (fields[i] < 0) return null;
                }
                return new CpuCounters(fields);
            } catch (NumberFormatException unavailable) {
                return null;
            }
        }

        static double usage(CpuCounters previous, CpuCounters current) {
            if (previous == null || current == null) return Double.NaN;
            double busy = 0;
            double total = 0;
            for (int i = 0; i < current.fields.length; i++) {
                long delta = current.fields[i] - previous.fields[i];
                if (delta < 0) return Double.NaN;
                total += delta;
                if (i != 3 && i != 4) busy += delta;
            }
            return total > 0 ? 100 * busy / total : Double.NaN;
        }
    }

    static final class Snapshot {
        final long uptimeSeconds;
        final double cpu, memory, storage, heap;
        final double[] cpuHistory;

        private Snapshot(long uptimeSeconds, double cpu, double memory, double storage, double heap,
                         double[] cpuHistory) {
            this.uptimeSeconds = uptimeSeconds;
            this.cpu = cpu;
            this.memory = memory;
            this.storage = storage;
            this.heap = heap;
            this.cpuHistory = cpuHistory;
        }
    }
}
