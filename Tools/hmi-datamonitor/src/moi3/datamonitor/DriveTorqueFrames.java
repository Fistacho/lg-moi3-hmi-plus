package moi3.datamonitor;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Map;
import java.util.Set;

/** Carries independently bounded torque and multiplier observations to the dial. */
final class DriveTorqueFrames {
    private static final String NM = "drive.torque";
    private static final String NORMALIZED = SignalBook.NORMALIZED_TORQUE;
    private static final Path DIRECTORY = Paths.get("/run/moi3-drive-torque");
    private static final Path BOOT = Paths.get("/proc/sys/kernel/random/boot_id");
    private static final Path UPTIME = Paths.get("/proc/uptime");
    private static final int LIMIT = 240;
    private static final long UPTIME_GRANULARITY = 10;
    private static final DriveTorqueFrames INPUT = new DriveTorqueFrames();

    private String boot;
    private SignalBook owner;
    private long nextPoll;
    private long lastPublication = -1;
    private long lastTorque = -1;

    private static boolean trusted(Path path, int type) throws IOException {
        Map<String, Object> meta = Files.readAttributes(path, "unix:mode,uid,size", LinkOption.NOFOLLOW_LINKS);
        int mode = ((Number) meta.get("mode")).intValue();
        return (mode & 0170000) == type && (mode & 0022) == 0
                && ((Number) meta.get("uid")).intValue() == 0
                && (type != 0100000 || ((Number) meta.get("size")).longValue() <= LIMIT);
    }

    private static String ascii(Path path) throws IOException {
        return new String(Files.readAllBytes(path), StandardCharsets.US_ASCII);
    }

    static void poll(long now) {
        INPUT.read(now);
    }

    private synchronized void read(long now) {
        if (now < nextPoll) return;
        nextPoll = now + 200;
        Set<String> demand = TileFeed.demand(now);
        if (!demand.contains(NM) && !demand.contains(NORMALIZED)) return;
        boolean onCar = Boolean.getBoolean("moi3.oncar");
        String root = System.getProperty("moi3.local.root", "");
        if (!onCar && (root.isEmpty() || !Boolean.getBoolean("moi3.sim.driveTorqueFrames"))) return;
        Path file = onCar ? DIRECTORY.resolve("frames.tsv") : Paths.get(root, "tmp", "drive-torque-frames.tsv");
        try {
            if (onCar && (!trusted(DIRECTORY, 0040000) || !trusted(file, 0100000))) return;
            if (!Files.isRegularFile(file, LinkOption.NOFOLLOW_LINKS) || Files.size(file) > LIMIT) return;
            if (boot == null) boot = ascii(BOOT).trim();
            String row = ascii(file);
            String uptime = ascii(UPTIME);
            long uptimeMs = (long) (Double.parseDouble(uptime.substring(0, uptime.indexOf(' '))) * 1000);
            accept(row, boot, uptimeMs, now);
        } catch (IOException | RuntimeException unavailable) {
            // A missing or unreadable publication cannot extend either deadline.
        }
    }

    boolean accept(String row, String expectedBoot, long uptime, long now) {
        SignalBook book = TileFeed.nativeBook();
        if (book == null || row.length() > LIMIT || !row.endsWith("\n")) return false;
        String[] parts = row.substring(0, row.length() - 1).split("\t", -1);
        if (parts.length != 9 || !"torque-frames-v1".equals(parts[0]) || !expectedBoot.equals(parts[1])) return false;
        if (owner != book) {
            owner = book;
            lastPublication = lastTorque = -1;
        }
        try {
            long published = Long.parseLong(parts[2]);
            if (published < 0 || published > uptime || published <= lastPublication
                    || uptime - published + UPTIME_GRANULARITY >= 1000) return false;
            Frame torque = parse(parts, 3, published, uptime);
            Frame factor = parse(parts, 6, published, uptime);
            lastPublication = published;
            if (torque == null || torque.age >= 1000 || (torque.bytes[0] & 4) != 0 || torqueRaw(torque) > 1018) {
                book.pause(NORMALIZED);
                book.pause(NM);
                return true;
            }
            int multiplier = factor == null ? 0 : (factor.bytes[1] >>> 4) & 3;
            boolean coherent = multiplier != 0 && factor.age < 5000 && factor.observed <= torque.observed
                    && factor.age >= torque.age;
            if (!coherent) book.pause(NM);
            if (torque.observed <= lastTorque) return true;
            lastTorque = torque.observed;
            String epoch = "carif." + expectedBoot;
            NativeTileSignals.canReceipt(epoch, torque.observed, 0x3ea, torque.bytes, true, true, torque.age, now);
            if (coherent) {
                NativeTileSignals.torqueReceipt(epoch, torque.observed, factor.observed, torque.age, factor.age,
                        torqueRaw(torque), multiplier, true, true, true, false, 1, -509, 1, 0, true, now);
            }
            return true;
        } catch (IllegalArgumentException invalid) {
            return false;
        }
    }

    private static int torqueRaw(Frame frame) {
        return ((frame.bytes[4] & 0xc0) >>> 6) | ((frame.bytes[5] & 255) << 2);
    }

    private static Frame parse(String[] parts, int first, long published, long uptime) {
        if ("-".equals(parts[first]) && "-".equals(parts[first + 1]) && "-".equals(parts[first + 2])) return null;
        long earliest = Long.parseLong(parts[first]);
        long observed = Long.parseLong(parts[first + 1]);
        String hex = parts[first + 2];
        if (earliest < 0 || observed <= earliest || observed > published || !hex.matches("[0-9a-f]{16}"))
            throw new IllegalArgumentException("Invalid torque observation");
        byte[] bytes = new byte[8];
        for (int i = 0; i < bytes.length; i++) {
            bytes[i] = (byte) Integer.parseInt(hex.substring(i * 2, i * 2 + 2), 16);
        }
        return new Frame(observed, uptime - earliest + UPTIME_GRANULARITY, bytes);
    }

    private static final class Frame {
        final long observed, age;
        final byte[] bytes;

        Frame(long observed, long age, byte[] bytes) {
            this.observed = observed;
            this.age = age;
            this.bytes = bytes;
        }
    }
}
