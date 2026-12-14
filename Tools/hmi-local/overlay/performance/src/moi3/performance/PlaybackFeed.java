package moi3.performance;

import java.io.BufferedReader;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.TimeUnit;

/** One native capture owner even when the desktop has multiple media tiles. */
final class PlaybackFeed {
    private static final String READER = "/moi3/performance/playback-reader.js";
    private static Session owner;
    private static boolean visible;
    private static long retryAt;

    static synchronized void visible(boolean wanted) {
        if (!wanted) {
            if (visible && owner != null && consumers == 0) owner.stop();
            retryAt = 0;
        } else if (owner == null && System.nanoTime() >= retryAt) {
            acquire();
            retryAt = System.nanoTime() + TimeUnit.SECONDS.toNanos(2);
        }
        visible = wanted;
    }

    static synchronized boolean acquire() {
        if (owner != null && !owner.stopping) return true;
        if (owner != null || !available()) return false;
        owner = new Session();
        Thread worker = new Thread(owner, "moi3-playback-analysis");
        worker.setDaemon(true);
        worker.start();
        return true;
    }

    static boolean available() {
        return PlaybackFeed.class.getResource(READER) != null;
    }

    private static String readerScript() throws IOException {
        try (InputStream input = PlaybackFeed.class.getResourceAsStream(READER)) {
            if (input == null) throw new IOException("Missing playback reader");
            ByteArrayOutputStream output = new ByteArrayOutputStream();
            byte[] buffer = new byte[4096];
            int count;
            while ((count = input.read(buffer)) != -1) output.write(buffer, 0, count);
            return output.toString("UTF-8");
        }
    }

    private static int consumers;
    static synchronized boolean attach() {
        if (!acquire()) return false;
        consumers++;
        return true;
    }

    static synchronized void detach() {
        if (--consumers <= 0) {
            consumers = 0;
            if (owner != null && !visible) owner.stop();
        }
    }

    static synchronized double[] latest() {
        Frame frame = owner == null ? null : owner.frame;
        return frame == null || System.nanoTime() - frame.received > 600_000_000L ? null : frame.values;
    }

    private static final class Frame {
        final double[] values;
        final long received = System.nanoTime();
        Frame(double[] values) { this.values = values; }
    }

    private static final class Session implements Runnable {
        volatile Frame frame;
        volatile boolean stopping;
        private Process process;

        synchronized void stop() {
            stopping = true;
            frame = null;
            if (process != null) {
                try { process.getOutputStream().close(); }
                catch (IOException ignored) { process.destroy(); }
            }
        }

        @Override public void run() {
            try {
                synchronized (this) {
                    if (stopping) return;
                    ProcessBuilder command = new ProcessBuilder("/usr/bin/node", "-e", readerScript());
                    command.environment().put("LD_LIBRARY_PATH", "/lge/app_ro/lib64:/usr/lib64");
                    command.redirectError(ProcessBuilder.Redirect.INHERIT);
                    process = command.start();
                }
                try (BufferedReader input = new BufferedReader(new InputStreamReader(process.getInputStream(), StandardCharsets.US_ASCII))) {
                    String line;
                    while (!stopping && (line = input.readLine()) != null) {
                        double[] values = decode(line);
                        if (values != null && !stopping) frame = new Frame(values);
                    }
                }
            } catch (IOException unavailable) {
                System.err.println("[AUDIO] Playback reader unavailable: " + unavailable);
            } finally {
                stop();
                if (process != null) {
                    try {
                        if (!process.waitFor(2, TimeUnit.SECONDS)) process.destroy();
                    } catch (InterruptedException interrupted) {
                        Thread.currentThread().interrupt();
                        process.destroy();
                    }
                }
                synchronized (PlaybackFeed.class) { if (owner == this) owner = null; }
            }
        }

        private static double[] decode(String line) {
            String[] fields = line.split(" ");
            if (fields.length != 14) return null;
            double[] values = new double[fields.length];
            try {
                for (int i = 0; i < fields.length; i++) {
                    values[i] = Double.parseDouble(fields[i]);
                    if (!Double.isFinite(values[i]) || values[i] < -100 || values[i] > 3) return null;
                }
                return values;
            } catch (NumberFormatException malformed) { return null; }
        }
    }
}
