package moi3.datamonitor;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.Map;

final class TelemetryFiles {
    private static final int TYPE_MASK = 0170000;
    private static final int NON_OWNER_WRITE = 0022;
    private static final int REGULAR_FILE = 0100000;

    private TelemetryFiles() {
    }

    static boolean trusted(Path path, int type, int maxBytes) throws IOException {
        Map<String, Object> attributes = Files.readAttributes(path, "unix:mode,uid,size", LinkOption.NOFOLLOW_LINKS);
        int mode = (Integer) attributes.get("mode");
        return (Integer) attributes.get("uid") == 0
                && (mode & TYPE_MASK) == type
                && (mode & NON_OWNER_WRITE) == 0
                && (type != REGULAR_FILE || (Long) attributes.get("size") <= maxBytes);
    }

    static String ascii(Path path) throws IOException {
        return new String(Files.readAllBytes(path), StandardCharsets.US_ASCII);
    }
}

