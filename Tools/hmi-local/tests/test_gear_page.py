"""Check the Gear page in the Car tile: page order, settings row, default hiding and readings."""
import os
from pathlib import Path
import subprocess
import tempfile
import unittest

PROOF = r'''
package moi3.performance;

import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;
import java.util.Properties;

public class GearPageProof {
    static void check(boolean condition, String detail) {
        if (!condition) throw new AssertionError(detail);
    }

    static Map<String, String> feed() {
        Map<String, String> feed = new HashMap<>();
        feed.put("schema", "1");
        feed.put("origin", "HMI");
        return feed;
    }

    static void signal(Map<String, String> feed, String id, String raw) {
        feed.put(id + ".raw", raw);
        feed.put(id + ".unit", "-");
        feed.put(id + ".state", "VALID");
        feed.put(id + ".valid", "true");
        feed.put(id + ".supported", "true");
        feed.put(id + ".count", "3");
    }

    static String row(VehicleReadings.Text text, String label) {
        for (String[] row : text.rows) if (row[0].equals(label)) return row[1];
        throw new AssertionError("missing row " + label);
    }

    static long stored(Path file, String key) throws Exception {
        Properties properties = new Properties();
        try (InputStream in = Files.newInputStream(file)) {
            properties.load(in);
        }
        return Long.parseLong(properties.getProperty(key, "0"));
    }

    public static void main(String[] args) throws Exception {
        int gear = VehicleReadings.GEAR;
        switch (args[0]) {
            case "spec": {
                NativeTileSpec car = NativeTileSpec.forLabel("Vehicle");
                int[] pages = new int[car.count()];
                for (int i = 0; i < pages.length; i++) pages[i] = car.kind(i);
                // Existing positions and retired slots stay in place; Gear is appended.
                check(Arrays.equals(pages, new int[]{-1, -1, 19, -1, 33, 34, 37, 38, 39, 40, 53, 48, gear}),
                      "Car pages " + Arrays.toString(pages));
                check(Arrays.equals(car.visiblePages(0L), new int[]{2, 4, 5, 6, 7, 8, 9, 10, 11, 12}),
                      "visible pages " + Arrays.toString(car.visiblePages(0L)));
                check(Arrays.equals(car.visiblePages(1L << gear), new int[]{2, 4, 5, 6, 7, 8, 9, 10, 11}),
                      "visible pages with Gear hidden " + Arrays.toString(car.visiblePages(1L << gear)));
                check("page.gear".equals(TilePageVisibility.TITLES[gear]), "title " + TilePageVisibility.TITLES[gear]);
                check(TilePageVisibility.owns(TilePageVisibility.HEADING + 1 + gear), "settings row for Gear");
                break;
            }
            case "fresh":
                check(!TileThemeSettings.pageVisible(gear), "Gear must start hidden on a fresh install");
                check(TileThemeSettings.pageVisible(19), "fuel page stays visible");
                break;
            case "existing": {
                Path file = Paths.get(args[1]);
                check(!TileThemeSettings.pageVisible(gear), "Gear must be hidden once for saved settings");
                check(TileThemeSettings.pageVisible(LaunchTimer.PAGE_0_60), "an already applied default stays as saved");
                // Loading alone must persist the new default; the settings need no other migration.
                check((stored(file, "hiddenPages") & (1L << gear)) != 0, "hidden Gear is saved when loading");
                check((stored(file, "defaultedPages") & (1L << gear)) != 0, "Gear default is recorded as applied when loading");
                break;
            }
            case "enabled":
                check(TileThemeSettings.pageVisible(gear), "a user who showed Gear keeps it visible");
                break;
            case "readings": {
                VehicleReadings.Text empty = VehicleReadings.text(feed(), gear);
                check(!empty.anyData, "no data");
                check("--".equals(row(empty, "Mode")) && "--".equals(row(empty, "Gear")) && "--".equals(row(empty, "Reverse")),
                      "placeholders without data");
                check("".equals(row(empty, "Shift")), "no shift advice without data");
                Map<String, String> driving = feed();
                signal(driving, "gear.current", "3");
                signal(driving, "gear.recommended", "4");
                signal(driving, "gear.mode", "position_D");
                signal(driving, "gear.reverse", "inactive");
                VehicleReadings.Text text = VehicleReadings.text(driving, gear);
                check(text.anyData, "driving data");
                check("D".equals(row(text, "Mode")), "mode " + row(text, "Mode"));
                check("3".equals(row(text, "Gear")), "gear " + row(text, "Gear"));
                check("\u2192 4".equals(row(text, "Shift")), "shift " + row(text, "Shift"));
                check("off".equals(row(text, "Reverse")), "reverse " + row(text, "Reverse"));
                Map<String, String> invalid = feed();
                signal(invalid, "gear.current", "11");
                check("--".equals(row(VehicleReadings.text(invalid, gear), "Gear")), "gear outside 1-10");
                break;
            }
            default:
                throw new AssertionError("unknown scenario " + args[0]);
        }
    }
}
'''

# Pages added after the first release start hidden: LaunchTimer.PAGE_0_60 (51) and PAGE_80_120 (52).
LAUNCH_DEFAULTS = (1 << 51) | (1 << 52)
GEAR = 1 << 18
# Saved settings with an available background, so loading them needs no migration of its own.
SAVED = 'hiddenPages=0\ndefaultedPages=%d\nbackgroundTheme=1\n'


class GearPageTest(unittest.TestCase):
    def setUp(self):
        injection = Path(os.environ['MOI3_TEST_INJECTION'])
        dump = Path(os.environ['MOI3_DUMP'])
        jars = [injection, dump / 'vw/hmi/jar/MIBHMI-STD-H42.325.153-bin.jar',
                *sorted((dump / 'lge/hmi/jar').glob('*.jar')),
                *sorted((dump / 'vw/hmi/lib').glob('*.jar'))]
        self.classpath = os.pathsep.join(map(str, jars))
        self.temporary = tempfile.TemporaryDirectory()
        self.root = Path(self.temporary.name)
        source = self.root / 'GearPageProof.java'
        source.write_text(PROOF, encoding='utf-8')
        subprocess.run(['javac', '--release', '8', '-encoding', 'UTF-8', '-cp', self.classpath,
                        '-d', str(self.root), str(source)], check=True)

    def tearDown(self):
        self.temporary.cleanup()

    def proof(self, scenario, settings=None):
        settings_file = self.root / (scenario + '-tile-theme.properties')
        if settings is not None:
            settings_file.write_text(settings, encoding='utf-8')
        result = subprocess.run(['java', '-Xverify:all', '-Dmoi3.tile.theme.file=' + str(settings_file),
                                 '-cp', str(self.root) + os.pathsep + self.classpath,
                                 'moi3.performance.GearPageProof', scenario, str(settings_file)],
                                capture_output=True, text=True)
        self.assertEqual(result.returncode, 0, result.stdout + result.stderr)

    def test_gear_is_appended_to_the_car_tile(self):
        self.proof('spec')

    def test_gear_starts_hidden_on_a_fresh_install(self):
        self.proof('fresh')

    def test_gear_is_hidden_once_for_saved_settings(self):
        self.proof('existing', SAVED % LAUNCH_DEFAULTS)

    def test_gear_stays_visible_after_the_user_enables_it(self):
        self.proof('enabled', SAVED % (LAUNCH_DEFAULTS | GEAR))

    def test_gear_readings(self):
        self.proof('readings')
