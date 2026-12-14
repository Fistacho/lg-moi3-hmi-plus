package moi3.performance;

import com.lge.mib3oi.dsi.base.ServiceManager;
import de.vw.mib.configuration.ConfigurationManager;
import java.io.IOException;
import java.io.InputStream;
import java.util.HashMap;
import java.util.Map;
import java.util.Properties;
import org.osgi.framework.ServiceReference;

/** Active factory skin and its build-verified bindings for the shared tile recipes. */
public final class HostedTileSkin {
    public static final int UNKNOWN = -1;
    private static final Map<Integer,Properties> profiles = new HashMap<>();

    private HostedTileSkin() {}

    public static int active() {
        if (ServiceManager.bundleContext == null) return UNKNOWN;
        ServiceReference reference = ServiceManager.bundleContext.getServiceReference(ConfigurationManager.class.getName());
        return reference == null ? UNKNOWN : active((ConfigurationManager) ServiceManager.bundleContext.getService(reference));
    }

    public static int active(ConfigurationManager configuration) {
        // A cold boot can already have a configured skin while the change
        // transaction state is still UNINITIALIZED. Only a change in flight
        // makes the configured ID unusable here.
        if (configuration == null || configuration.getLscState() == ConfigurationManager.LSCS_CHANGING) return UNKNOWN;
        return configuration.getCurrentSkinId();
    }

    public static boolean supportsTiles(int skin) {
        return bindings(skin) != null;
    }

    static boolean matchesActiveSkin(ConfigurationManager configuration,int loadedSkin) {
        return loadedSkin==active(configuration)&&supportsTiles(loadedSkin);
    }

    static synchronized Properties bindings(int skin) {
        if (skin <= 0) return null;
        if (profiles.containsKey(skin)) return profiles.get(skin);
        Properties profile = null;
        try (InputStream source = HostedTileSkin.class.getResourceAsStream("factory/skin-" + skin + ".properties")) {
            if (source != null) {
                Properties loaded = new Properties();
                loaded.load(source);
                Integer.parseInt(loaded.getProperty("background.shift"));
                profile = loaded;
            }
        } catch (IOException | IllegalArgumentException error) {
            System.err.println("[FACTORY TILES] Skin " + skin + " bindings unavailable: " + error);
        }
        profiles.put(skin, profile);
        return profile;
    }
}
