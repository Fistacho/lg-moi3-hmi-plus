# Extending HMI+

Start with the matching reference package and supplier JARs from the [build guide](../BUILD.md). Use the existing tile runtime for Home pages, Data Monitor for vehicle data, and the HMI+ module loader for Java entry points.

## Create a Home tile page or family

A **page** is one view you swipe to inside a tile. A **family** is a separate choice in the Home tile picker. For example, the Car picker choice has the internal family label `Vehicle`. [NativeTileSpec.java](../Tools/hmi-local/overlay/performance/src/moi3/performance/NativeTileSpec.java)

### Add a page to an existing family

1. Pick a similar page and trace its page kind through construction, data demand and updates. Give the new page an unused kind and append it to the family's ordered list in `NativeTileSpec`. Saved selections store page indices, so keep existing entries and retired positions in place. [PerformancePage.java](../Tools/hmi-local/overlay/performance/src/moi3/performance/PerformancePage.java) · [NativeTileSpec.java](../Tools/hmi-local/overlay/performance/src/moi3/performance/NativeTileSpec.java) · [NativeTileMigration.java](../Tools/hmi-local/overlay/performance/src/moi3/performance/NativeTileMigration.java)
2. Wire the value into the relevant reader and into the page's visible signal demand. Use `VehicleReadings.dial()`, `VehicleReadings.text()` and `VehicleReadings.demand()` as examples. The Car fuel page shows how to combine fuel and battery readings. Keep conversion in the reader, and let the existing widget and theme code set the scale, label and pointer. Show `--` until a usable sample arrives. [VehicleReadings.java](../Tools/hmi-local/overlay/performance/src/moi3/performance/VehicleReadings.java) · [DialTileReadings.java](../Tools/hmi-local/overlay/performance/src/moi3/performance/DialTileReadings.java) · [TileThemeSettings.java](../Tools/hmi-local/overlay/performance/src/moi3/performance/TileThemeSettings.java)
3. Use a translation key for new labels. Add the English text to the tile-runtime catalogue and translations to the other supported catalogues. The locale loader falls back to English for a missing key. Check any per-page visibility or style mappings used by the page you copied. [Tile-runtime catalogues](../Tools/hmi-local/overlay/performance/resources/moi3/tile-runtime/i18n) · [HmiLanguage.java](../Tools/hmi-i18n/src/moi3/i18n/HmiLanguage.java) · [TilePageVisibility.java](../Tools/hmi-local/overlay/performance/src/moi3/performance/TilePageVisibility.java)

### Add a picker family

Follow the `Vehicle` family end to end. Add a `NativeTileSpec` with a stable `SEAT-Factory<label>Tile` identity, an app-UI manifest in `tile-runtime` with the matching name and gate, and a picker label and icon. Add a feature entry class that calls `PerformanceExtension.enableTile(label)` and declare `tile-runtime` as its module dependency. Add that module to the matching release builder's module list so it is available when packaged. The feature JAR owns the entry class, and the shared runtime owns the hosted view and resources. [VehicleModule.java](../Tools/hmi-oncar/features/src/moi3/features/VehicleModule.java) · [Vehicle app-UI manifest](../Tools/hmi-local/overlay/performance/resources/META-INF/APP-UI.SEAT-FactoryVehicleTile.MF) · [TileIcons.java](../Tools/hmi-local/overlay/performance/src/moi3/performance/TileIcons.java)

Build the native view and page masters before framework initialization. Let the factory view own initialization and teardown. Keep the existing clone and transfer services, swipe order, and picker gestures. Use the actual slot for saved selections and `TileSlots.display()` for geometry. [NativePerformanceGate.java](../Tools/hmi-local/overlay/performance/src/moi3/performance/NativePerformanceGate.java) · [NativePerformanceAdapter.java](../Tools/hmi-local/overlay/performance/src/moi3/performance/NativePerformanceAdapter.java) · [TileSlots.java](../Tools/hmi-local/overlay/performance/src/moi3/ui/TileSlots.java)

Check the availability policy in `PerformanceExtension` when adding a picker family. A release can carry a feature JAR and still hide its family from the picker. Use the active skin profile from `HostedTileSkin` for native resources and verify the family on each supported skin. [PerformanceExtension.java](../Tools/hmi-local/overlay/performance/src/moi3/performance/PerformanceExtension.java) · [HostedTileSkin.java](../Tools/hmi-local/overlay/performance/src/moi3/performance/HostedTileSkin.java)

Check the picker, vertical page swipes, horizontal Home swipes, all supported slots, and restoration across restart. In the simulator, exercise valid readings, unavailable values, unit changes and leaving or covering Home. Confirm that the page releases its signal demand when it is hidden.

## Read vehicle data from RSI

RSI data arrives as resources containing named records. For a new signal, establish the service, collection, record name, value field, observed unit, and conditions under which the value is valid. Start with a comparable entry in the decoder. A declared resource can be absent or return a placeholder on a particular vehicle. [RsiVehicleDecoder.java](../Tools/hmi-datamonitor/src/moi3/datamonitor/RsiVehicleDecoder.java)

### Observe a record with Signal Test

In a simulator configured with `moi3.local.root`, put a UTF-8 `moi3-signal-test.conf` under that root's `tmp/` directory. Open **Car → Performance → Signal test** in a build that includes Signal Test. This example observes the existing boardnet voltage indication.

```text
# rsi <service> <collection> <record name> <value field> <unit field>
rsi energystorage valueIndications boardnetBatteryVoltageIndication currentValue unit
```

Check the raw value, unit, receipts and status before choosing a display conversion. A receipt shows that the resource answered. A valid sample also has to pass the signal's checks. Signal Test uses read and subscribe operations while the view is visible. Simulator results verify the wiring. Confirm live delivery separately on the supported configuration. [VehicleSignalProbe.java](../Tools/hmi-datamonitor/src/moi3/datamonitor/VehicleSignalProbe.java)

### Wire a reading into a tile

1. Reuse an existing feed ID if it already represents the same measurement. For example, `boardnet.voltage` is a scalar from `energystorage/valueIndications` named `boardnetBatteryVoltageIndication`, with expected unit `V`. [RsiVehicleDecoder.java](../Tools/hmi-datamonitor/src/moi3/datamonitor/RsiVehicleDecoder.java)
2. For a new RSI reading, add a decoder spec and the same ID to the `TileFeed` allowlist. Add the signal to the page's demand and read the resulting feed through `LiveTileSource`. Data Monitor reconciles demand with `RsiVehicleSources`, which performs an initial read, subscribes while the reading is needed, and unsubscribes when demand ends. An initial read arriving late cannot replace a newer subscription update. [TileFeed.java](../Tools/hmi-datamonitor/src/moi3/datamonitor/TileFeed.java) · [DataMonitor.java](../Tools/hmi-datamonitor/src/moi3/datamonitor/DataMonitor.java) · [RsiVehicleSources.java](../Tools/hmi-datamonitor/src/moi3/datamonitor/RsiVehicleSources.java) · [LiveTileSource.java](../Tools/hmi-local/overlay/performance/src/moi3/performance/LiveTileSource.java)
3. Keep subscriptions in Data Monitor and value rendering in the tile. Use the decoder's finite-value, state, range and unit checks, and keep the feed's validity and freshness information. Test a genuine zero, a missing record, an unexpected unit, a special state and a disconnected or hidden view. Reuse the reader's existing last-known-value policy where it applies. [SignalBook.java](../Tools/hmi-datamonitor/src/moi3/datamonitor/SignalBook.java) · [VehicleReadings.java](../Tools/hmi-local/overlay/performance/src/moi3/performance/VehicleReadings.java)

## Build and check an injectable Java module

The HMI+ loader discovers separate JARs. Each module declares its ID, API version, entry class and supplier main JAR hash in `META-INF/MANIFEST.MF`. The loader calls a public static `void tick()` on the HMI event thread. Keep callbacks short and make registration safe to repeat as factory services become available. Add a `Moi3-Module-Requires` entry for any HMI+ module dependency. The loader checks dependencies, duplicate classes and the target hash. [ModuleDiscovery.java](../Tools/hmi-oncar/src/moi3/oncar/ModuleDiscovery.java) · [ModuleRegistry.java](../Tools/hmi-oncar/src/moi3/oncar/ModuleRegistry.java)

The following example uses `WORK`, `MAIN`, `HMI` and `CP` from the [build guide](../BUILD.md). It builds a module with its own package and no supplier overrides.

```sh
mkdir -p "$WORK/example-classes" "$WORK/example-modules"
cat > "$WORK/ExampleModule.java" <<'JAVA'
package moi3.example;

public final class ExampleModule {
    private static boolean announced;

    public static void tick() {
        if (announced) return;
        announced = true;
        System.out.println("HMI+ example module ready");
    }
}
JAVA

javac --release 8 -encoding UTF-8 -proc:none \
  -cp "$CP" -d "$WORK/example-classes" "$WORK/ExampleModule.java"

PYTHONPATH="$PWD/Tools/hmi-oncar" python3 -B - "$MAIN" <<'PY' > "$WORK/example.mf"
import sys
from module_tools import manifest, sha

sys.stdout.write(manifest({
    "Manifest-Version": "1.0",
    "Moi3-Module-Id": "developer-example",
    "Moi3-Module-Api": "1",
    "Moi3-Module-Class": "moi3.example.ExampleModule",
    "Moi3-Target-Main-SHA256": sha(sys.argv[1]),
}))
PY

jar --create --file "$WORK/example-modules/developer-example.jar" \
  --manifest "$WORK/example.mf" -C "$WORK/example-classes" .

java -cp "$CP" moi3.oncar.OnCarMain --discover \
  "$WORK/example-modules" "$WORK/example-discovery" "$MAIN"
grep -F 'ACCEPTED developer-example ' "$WORK/example-discovery/discovery-report.txt"
```

Discovery validates the manifest and entry class without starting the HMI or calling `tick()`. Keep a standalone module's JAR limited to its own classes and resources. For a tile family, check discovery with the complete matching module set so dependencies are present. Changes to `tile-runtime` or `datamonitor` belong in their owning JARs. Use the separately supplied release builder to assemble the candidate and run the [ARM linkage check](../BUILD.md#verify-and-package) before simulator testing. [OnCarMain.java](../Tools/hmi-oncar/src/moi3/oncar/OnCarMain.java) · [module_tools.py](../Tools/hmi-oncar/module_tools.py)
