package moi3.i18n;

import com.lge.mib3oi.dsi.base.ServiceManager;
import de.vw.mib.configuration.ConfigurationManager;
import de.vw.mib.configuration.NvListener;
import org.osgi.framework.BundleContext;
import org.osgi.framework.ServiceReference;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.text.MessageFormat;
import java.util.Locale;
import java.util.Properties;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;

/** Read-only view of the factory GUI language and module translations. */
public final class HmiLanguage {
    private static final String ENGLISH = "en";
    private static final ConcurrentMap<String, Properties> BUNDLES = new ConcurrentHashMap<>();
    private static volatile Language current = new Language(ENGLISH, 0);
    private static ConfigurationManager configuration;

    private HmiLanguage() {}

    public static synchronized void tick() {
        if (configuration != null) return;
        BundleContext context = ServiceManager.bundleContext;
        if (context == null) return;
        ServiceReference reference = context.getServiceReference(ConfigurationManager.class.getName());
        if (reference == null) return;
        ConfigurationManager source = (ConfigurationManager) context.getService(reference);
        if (source == null) return;
        source.addNvListener(event -> updateLanguage(source.getCurrentGuiLanguage()), NvListener.NV_CURRENT_GUI_LANGUAGE);
        configuration = source;
        updateLanguage(source.getCurrentGuiLanguage());
    }

    private static synchronized void updateLanguage(String factoryLanguage) {
        String tag = factoryLanguage == null || "NO_LANGUAGE".equals(factoryLanguage)
                ? "und" : Locale.forLanguageTag(factoryLanguage.replace('_', '-')).toLanguageTag();
        if ("und".equals(tag)) tag = ENGLISH;
        if (!tag.equals(current.tag)) {
            current = new Language(tag, current.revision + 1);
            System.err.println("[HMI+ i18n] Factory GUI language: " + tag);
        }
    }

    public static long revision() {
        return current.revision;
    }

    public static String text(String module, String key) {
        return text(module, key, key);
    }

    public static String text(String module, String key, String fallback) {
        return current.text(module, key, fallback);
    }

    public static String format(String module, String key, Object... arguments) {
        Language language = current;
        return new MessageFormat(language.text(module, key, key), language.locale).format(arguments);
    }

    private static Properties bundle(String module, String tag) {
        String path = "/moi3/" + module + "/i18n/" + tag + ".properties";
        return BUNDLES.computeIfAbsent(path, resource -> {
            Properties packaged = load(resource);
            UserTranslations.apply(module, tag, packaged,
                    () -> tag.equals(ENGLISH) ? packaged : load("/moi3/" + module + "/i18n/en.properties"));
            return packaged;
        });
    }

    private static Properties load(String path) {
        try (InputStream stream = HmiLanguage.class.getResourceAsStream(path)) {
            Properties result = new Properties();
            if (stream != null) result.load(new InputStreamReader(stream, StandardCharsets.UTF_8));
            return result;
        } catch (IOException | IllegalArgumentException error) {
            System.err.println("[HMI+ i18n] Cannot read " + path + ": " + error);
            return new Properties();
        }
    }

    private static final class Language {
        final String tag;
        final Locale locale;
        final long revision;

        Language(String tag, long revision) {
            this.tag = tag;
            this.locale = Locale.forLanguageTag(tag);
            this.revision = revision;
        }

        String text(String module, String key, String fallback) {
            String value = bundle(module, tag).getProperty(key);
            if (value == null && !tag.equals(locale.getLanguage())) value = bundle(module, locale.getLanguage()).getProperty(key);
            return value == null ? bundle(module, ENGLISH).getProperty(key, fallback) : value;
        }
    }
}
