package moi3.i18n;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.StringReader;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.text.MessageFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Properties;
import java.util.function.Supplier;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Read UTF-8 user translations from the persistent settings directory. */
final class UserTranslations {
    private static final int MAX_BYTES = 128 * 1024;
    private static final Pattern MODULE_ID = Pattern.compile("[a-z][a-z0-9-]{0,47}");
    private static final Pattern PLACEHOLDER = Pattern.compile("\\{[0-9]+\\}");

    private UserTranslations() {}

    static void apply(String module, String tag, Properties destination, Supplier<Properties> englishSource) {
        if (!MODULE_ID.matcher(module).matches()) return;
        Path root = directory();
        if (root == null || !Files.isDirectory(root, LinkOption.NOFOLLOW_LINKS)) return;
        Path folder = root.resolve(module);
        if (!Files.isDirectory(folder, LinkOption.NOFOLLOW_LINKS)) return;
        Path file = folder.resolve(tag + ".properties");
        if (!Files.isRegularFile(file, LinkOption.NOFOLLOW_LINKS)) return;

        try {
            Properties overrides = read(file);
            Properties english = englishSource.get();
            for (String key : overrides.stringPropertyNames()) {
                String source = english.getProperty(key);
                String translation = overrides.getProperty(key);
                if (source != null && !translation.trim().isEmpty() && validPattern(source, translation)) {
                    destination.setProperty(key, translation);
                }
            }
        } catch (IOException | IllegalArgumentException error) {
            System.err.println("[HMI+ i18n] Cannot read " + file + ": " + error.getMessage());
        }
    }

    private static Path directory() {
        if (Boolean.getBoolean("moi3.oncar")) return Paths.get("/vw/moi3-hmi-trial/translations");
        String local = System.getProperty("moi3.local.root");
        return local == null || local.isEmpty() ? null : Paths.get(local, "tmp", "hmi-plus-translations");
    }

    private static Properties read(Path file) throws IOException {
        try (InputStream stream = Files.newInputStream(file, LinkOption.NOFOLLOW_LINKS)) {
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            byte[] buffer = new byte[4096];
            for (int count; (count = stream.read(buffer)) != -1;) {
                if (bytes.size() + count > MAX_BYTES) throw new IOException("translation file is too large");
                bytes.write(buffer, 0, count);
            }
            String text = StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(bytes.toByteArray())).toString();
            if (text.startsWith("\uFEFF")) text = text.substring(1);
            Properties overrides = new Properties();
            overrides.load(new StringReader(text));
            return overrides;
        }
    }

    private static boolean validPattern(String source, String translation) {
        List<String> expected = placeholders(source);
        if (expected.isEmpty()) return true;
        if (!expected.equals(placeholders(translation))) return false;
        try {
            return new MessageFormat(source).getFormatsByArgumentIndex().length
                    == new MessageFormat(translation).getFormatsByArgumentIndex().length;
        } catch (IllegalArgumentException malformed) {
            return false;
        }
    }

    private static List<String> placeholders(String text) {
        List<String> found = new ArrayList<>();
        Matcher matcher = PLACEHOLDER.matcher(text);
        while (matcher.find()) found.add(matcher.group());
        Collections.sort(found);
        return found;
    }
}
