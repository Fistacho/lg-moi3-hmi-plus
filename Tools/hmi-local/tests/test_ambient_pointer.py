"""Exercise the Ambient pointer with the supplier lighting callback interfaces."""
import os
from pathlib import Path
import subprocess
import tempfile
import unittest

PROOF = r'''
package moi3.performance;

import com.lge.mib3oi.dsi.base.ServiceManager;
import de.vw.mib.asl.clientapi.ASLClientAPI;
import de.vw.mib.asl.clientapi.ASLClientAPIRegistry;
import de.vw.mib.asl.clientapi.car.ambiencelight.CarAmbienceLightAPI;
import de.vw.mib.configuration.SkinInformationService;
import java.lang.reflect.Field;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Proxy;
import java.nio.file.Paths;

import de.vw.mib.asl.framework.api.dsiproxy.*;
import org.dsi.ifc.base.DSIListener;
import org.dsi.ifc.carlight.*;
import org.osgi.framework.BundleContext;
import org.osgi.framework.ServiceReference;

public class AmbientPointerProof {
    private static DSICarLightListener lighting;
    private static DSIServiceStateListener lifecycle;
    private static int subscriptions;
    private static int cancellations;
    private static int activeLightingProfile = 1;
    private static int lightingMode = 1;
    private static int factoryInterior;
    private static boolean displayTintEnabled = true;

    static void check(boolean condition, String detail) {
        if (!condition) throw new AssertionError(detail);
    }

    static <T> T stub(Class<T> type, InvocationHandler handler) {
        return type.cast(Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type}, handler));
    }

    static void contour(int red, int green, int blue) {
        lighting.updateIntLightContourLightColor(new IntLightRGBValues(red, green, blue), DSIListener.ATTRVALIDFLAG_VALID);
        DialStyles.refreshAmbientColor();
    }

    static void expect(int argb, String detail) {
        int actual = DialStyles.indicatorColor(TileThemeSettings.AMBIENT_NEEDLE);
        check(actual == argb, detail + " actual=" + Integer.toHexString(actual));
    }

    static void enableFactoryColorPath() {
        CarAmbienceLightAPI.Attributes attributes = stub(CarAmbienceLightAPI.Attributes.class, (object, method, values) -> {
            switch (method.getName()) {
                case "isActiveIlluminationProfileValid": return true;
                case "getActiveIlluminationProfile": return activeLightingProfile;
                case "isAmbienceLightModeValid": return true;
                case "getAmbienceLightMode": return lightingMode;
                case "isRGBColorListContourIndexValid": return false;
                default: throw new AssertionError(method);
            }
        });
        CarAmbienceLightAPI ambient = stub(CarAmbienceLightAPI.class, (object, method, values) -> {
            switch (method.getName()) {
                case "attributes": return attributes;
                case "getAPIState": return ASLClientAPI.API_STATE_CONNECTED;
                default: throw new AssertionError(method);
            }
        });
        ASLClientAPIRegistry registry = stub(ASLClientAPIRegistry.class, (object, method, values) -> ambient);
        ServiceReference ref = stub(ServiceReference.class, (object, method, values) -> null);
        ServiceManager.bundleContext = stub(BundleContext.class, (object, method, values) -> {
            switch (method.getName()) {
                case "getServiceReference": return ref;
                case "getService": return registry;
                case "ungetService": return true;
                default: throw new AssertionError(method);
            }
        });
        de.vw.mib.widgets.internal.ServiceManager.skinInformationService = stub(
            SkinInformationService.class, (object, method, values) -> {
                switch (method.getName()) {
                    case "isAmbientColorEnabled": return displayTintEnabled;
                    case "getAmbientInteriorColor": return factoryInterior;
                    default: throw new AssertionError(method);
                }
            });
    }

    public static void main(String[] args) throws Exception {
        System.setProperty("moi3.tile.theme.file", Paths.get(args[0], "theme.properties").toString());
        DSICarLight service = stub(DSICarLight.class, (object, method, values) -> {
            check(values[0].equals(DSICarLight.ATTR_INTLIGHTCONTOURLIGHTCOLOR), "only the contour RGB is requested");
            check(values[1] == lighting, "notification uses the registered callback");
            switch (method.getName()) {
                case "setNotification": subscriptions++; break;
                case "clearNotification": cancellations++; break;
                default: throw new AssertionError("Unexpected lighting service call " + method);
            }
            return null;
        });
        DSIProxy proxy = stub(DSIProxy.class, (object, method, values) -> {
            switch (method.getName()) {
                case "getService":
                    check(values[1] == DSICarLight.class, "uses the lighting service");
                    return service;
                case "addServiceStateListener": lifecycle = (DSIServiceStateListener)values[2]; break;
                case "removeServiceStateListener":
                    check(values[2] == lifecycle, "removes its service listener");
                    lifecycle = null;
                    break;
                case "addResponseListener": lighting = (DSICarLightListener)values[2]; break;
                case "removeResponseListener":
                    check(values[2] == lighting, "removes its own contour callback");
                    lighting = null;
                    break;
                default: throw new AssertionError("Unexpected DSI call " + method);
            }
            return null;
        });
        Field api = DSIProxyFactory.class.getDeclaredField("proxyApiInstance");
        api.setAccessible(true);
        api.set(null, stub(DSIProxyAPI.class, (object, method, values) -> proxy));
        enableFactoryColorPath();

        TileThemeSettings.setNeedle(1);
        DialStyles.refreshAmbientColor();
        check(subscriptions == 0 && DialStyles.indicatorColor(1) == 0xFFF76120, "fixed Orange does not subscribe");
        TileThemeSettings.setNeedle(TileThemeSettings.AMBIENT_NEEDLE);
        DialStyles.refreshAmbientColor();
        check(subscriptions == 1, "Ambient registers a single subscription");
        contour(247, 97, 32);
        expect(0xFFF76120, "manual contour color");
        lighting.updateIntLightActiveScheme(1, DSIListener.ATTRVALIDFLAG_VALID);
        contour(40, 100, 220);
        expect(0xFF2864DC, "an individual color scheme can report its contour RGB");
        lighting.updateIntLightActiveScheme(2, DSIListener.ATTRVALIDFLAG_VALID);
        contour(200, 30, 75);
        expect(0xFFC81E4B, "another individual scheme can report a different contour RGB");
        activeLightingProfile = 2;
        lightingMode = 2;
        factoryInterior = 0x0CD250;
        DialStyles.refreshAmbientColor();
        expect(0xFF0CD250, "profile-linked lighting uses interior RGB without a contour event");
        factoryInterior = 0xA9641B;
        DialStyles.refreshAmbientColor();
        expect(0xFFA9641B, "a drive-profile transition changes only the factory interior RGB");
        factoryInterior = 0x6520BE;
        DialStyles.refreshAmbientColor();
        expect(0xFF6520BE, "a second drive-profile transition also requires no contour event");
        activeLightingProfile = 0;
        factoryInterior = 0x2F8C57;
        DialStyles.refreshAmbientColor();
        expect(0xFF2F8C57, "the factory AUTO mode covers controllers with no active lighting-profile ID");
        activeLightingProfile = 2;
        displayTintEnabled = false;
        factoryInterior = 0x4C8BCC;
        DialStyles.refreshAmbientColor();
        expect(0xFF4C8BCC, "a valid interior color is used even if the display tint is disabled");
        factoryInterior = -1;
        DialStyles.refreshAmbientColor();
        expect(0xFF4C8BCC, "temporarily unavailable interior RGB preserves the last automatic color");
        displayTintEnabled = true;
        // Named themes are lighting profiles 3–7. The supplier leaves the last
        // mode flag in place, and the individual contour callback can stay silent.
        lightingMode = 1;
        for (int theme = 3; theme <= 7; theme++) {
            activeLightingProfile = theme;
            factoryInterior = 0x32516C + theme;
            DialStyles.refreshAmbientColor();
            expect(0xFF000000 | factoryInterior, "named theme " + theme + " follows factory interior RGB");
        }
        activeLightingProfile = 1;
        contour(12, 210, 80);
        expect(0xFF0CD250, "returning to individual lighting uses its contour RGB");
        lighting.updateIntLightAmbientLightColor(new IntLightRGBValues(100, 0, 100), DSIListener.ATTRVALIDFLAG_VALID);
        lighting.updateIntLightContourLightColor(new IntLightRGBValues(0, 0, 0), 0);
        DialStyles.refreshAmbientColor();
        expect(0xFF0CD250, "other channel and invalid data leave the last contour color in use");
        contour(0, 0, 0);
        expect(0xFF000000, "valid black is a color rather than a missing sample");
        check(subscriptions == 1, "palette and profile changes reuse the existing subscription");

        DSICarLightListener detached = lighting;
        lifecycle.unregistered(DSICarLight.class.getName(), 0);
        DialStyles.refreshAmbientColor();
        check(cancellations == 1 && lighting == null && lifecycle == null, "service loss clears the subscription");
        expect(0xFF000000, "service loss preserves the last actual contour RGB");
        Field retry = AmbientContourColor.class.getDeclaredField("retryAt");
        retry.setAccessible(true);
        retry.setLong(null, Long.MIN_VALUE);
        DialStyles.refreshAmbientColor();
        detached.updateIntLightContourLightColor(new IntLightRGBValues(255, 255, 255), DSIListener.ATTRVALIDFLAG_VALID);
        DialStyles.refreshAmbientColor();
        expect(0xFF000000, "a stale callback does not change the color after a service reconnect");
        contour(50, 25, 100);
        expect(0xFF321964, "a valid sample from the reconnected service replaces the old RGB");
        TileThemeSettings.setNeedle(1);
        DialStyles.refreshAmbientColor();
        check(subscriptions == 2 && cancellations == 2 && lighting == null, "fixed color releases the subscription");
    }
}
'''


class AmbientPointerTest(unittest.TestCase):
    def test_contour_follows_manual_palette_and_profile_updates(self):
        injection = Path(os.environ['MOI3_TEST_INJECTION'])
        dump = Path(os.environ['MOI3_DUMP'])
        jars = [injection, dump / 'vw/hmi/jar/MIBHMI-STD-H42.325.153-bin.jar',
                *sorted((dump / 'lge/hmi/jar').glob('*.jar')),
                *sorted((dump / 'vw/hmi/lib').glob('*.jar'))]
        classpath = os.pathsep.join(map(str, jars))
        with tempfile.TemporaryDirectory() as temporary:
            root = Path(temporary)
            source = root / 'AmbientPointerProof.java'
            source.write_text(PROOF, encoding='utf-8')
            subprocess.run(['javac', '--release', '8', '-cp', classpath, '-d', str(root), str(source)], check=True)
            result = subprocess.run(['java', '-Xverify:all', '-cp', str(root) + os.pathsep + classpath,
                                     'moi3.performance.AmbientPointerProof', str(root)], capture_output=True, text=True)
            self.assertEqual(result.returncode, 0, result.stdout + result.stderr)
