# HMI+ feature gallery

Here's a visual overview of the custom HMI work, which is currently mostly Seat/Cupra specific.
These are real HMI screenshots, not mockups. 


## Contents

- [HMI+ settings](#hmi-settings)
- [Custom desktop tiles](#custom-desktop-tiles)
- [Tile appearance and personalization](#tile-appearance-and-personalization)
- [Full-screen vehicle instruments](#full-screen-vehicle-instruments)
- [Android Auto and navigation](#android-auto-and-navigation)
- [Ambient lighting](#ambient-lighting)
- [Disable start-stop](#disable-start-stop)
- [Remember driving profile](#remember-driving-profile)
- [Welcome and goodbye sounds](#welcome-and-goodbye-sounds)
- [Automatic OEM startup recovery](#automatic-oem-startup-recovery)
- [Language](#language)
- [Work in progress](#work-in-progress)

## HMI+ settings

Open **System settings → HMI+** to access the custom settings.

![System settings with one HMI+ entry](images/system-settings.png)

![HMI+ settings categories](images/hmi-home.png)

| Category | Settings |
| --- | --- |
| Display & tiles | Tile backgrounds, dial faces, pointers, scale options, title visibility, Shift light RPM thresholds and page visibility. |
| Navigation & maps | Cluster map source and Navigation tile source together at the top, followed by cluster-map controls. |
| Vehicle preferences | Disable start-stop, Remember driving profile, Show all driving profiles (display only), Welcome sound and Goodbye sound. |
| Updates & information | Installed/USB release and installation status, Check USB update, Install / update from USB, Export diagnostics to USB, Roll back HMI+, Uninstall HMI+ and Restart head unit. |

The factory ambient-light editor and native factory controls retain their existing locations.

Within a category, **Back** returns to HMI+; Back from HMI+ returns to System settings. Factory Screen settings remain separate.

During an update, a progress overlay keeps the current status visible without scrolling. **Restart head unit** is available only when an operation requires a reboot; it stays unavailable otherwise.

![Update progress overlay](images/updates-progress.png)

![Restart head unit after an update requires a reboot](images/updates-restart.png)

## Custom desktop tiles

![The six original custom tile picker groups before Time was added](images/tile-groups.png)

The picker shows **Electrical** with its battery badge and **Car** with its car badge. Electrical includes Battery voltage, HV battery and Electric energy.

Seven custom tile groups contain 31 selectable pages. The comparison images illustrate selected pages; the tables list the full catalogue. On a fresh installation, **Torque**, **Power**, **Relative boost** and **Absolute boost** are hidden by default. Existing saved page-visibility choices take precedence; use **Display & tiles** to select these pages. Swipe vertically within a tile to change its page, and horizontally to move between Home pages. The expanded desktop supports **nine slots** across three banks. Custom tiles use the factory tile picker, hold-to-replace interaction, page indicators, entrance animations and saved tile selections.

### Temperatures

**Temperature overview** combines gearbox oil, engine oil and coolant readings with segmented bars on one page, alongside the individual temperature gauges.

![Temperature tile pages: Gearbox oil temperature, Coolant temperature and Oil temperature](images/temperatures.png)

| Page | What it adds |
| --- | --- |
| Gearbox oil temperature | A gearbox oil temperature gauge. |
| Coolant temperature | A coolant temperature gauge. |
| Oil temperature | An engine oil temperature gauge. |


### Performance

![Performance tile pages: Boost pressure, G-meter, Power, Brake pressure, Accelerator position and Tachometer](images/performance.png)

| Page | What it adds |
| --- | --- |
| Boost pressure | A pressure gauge in the selected factory pressure unit. **Not available on all cars.** |
| G-meter | Lateral and longitudinal acceleration on a two-axis display. |
| Power | A power gauge and numerical readout in kW. **Not available on all cars.** |
| Brake pressure | The reported brake pressure in the selected factory pressure unit. |
| Accelerator position | Pedal position as a percentage. |
| Relative boost | The engine service’s relative charging-air-pressure indication, in percent. **Not available on all cars.** |
| Engine power | The engine service’s output-power indication, in kW. **Not available on all cars.** |
| Absolute boost | Absolute charging-air pressure reported by the engine service, in the selected factory pressure unit. **Not available on all cars.** |
| Tachometer | An engine-speed gauge with a numerical RPM reading and a 6,500 RPM redline. |
| Shift light | A progressive RPM bar with adjustable yellow warning and blinking red shift cue. |


#### Shift light

The **Shift light** Performance page combines a progressive RPM bar with a numerical engine-speed reading. At the configured yellow threshold, the tile changes to a yellow warning; at the red threshold, it shows a blinking red **SHIFT** cue.

Set **Yellow warning RPM** and **Red shift cue RPM** under **System settings → HMI+ → Display & tiles → Shift light**. Thresholds can be switched **Off** independently; the yellow threshold stays below the red threshold. Changes take effect immediately and are remembered across restarts. No vehicle-specific RPM thresholds are supplied by default, so choose values appropriate to your engine.

### Offroad

![Offroad tile pages: Altitude, Steering angle, Compass, Yaw rate and Wheel angle](images/offroad.png)

| Page | What it adds |
| --- | --- |
| Altitude | Elevation in metres or feet, following the factory distance setting, with a circular instrument presentation. |
| Steering angle | Steering-wheel angle in degrees. |
| Compass | Heading with cardinal directions and a coloured north marker. |
| Yaw rate | The vehicle's reported rotation rate. |
| Wheel angle | Front road-wheel angle, separate from steering-wheel angle. |

### Tyres

![Measured pressures, grey targets and wheel temperatures beside the centered factory car](images/tyres.png)

| Page | What it shows |
| --- | --- |
| Tyre pressures | Each wheel shows its measured pressure and grey target on one line. Its temperature and unit appear underneath only when a valid reading is available. Amber marks a measured pressure when the factory TPMS flags that wheel. The shared bar, psi or kPa unit appears below the car. When pressure units differ, they appear below the corresponding wheel’s values. |

An unavailable measured pressure shows `--`. As on the factory screen, both wheels on an axle use the higher available required pressure for that axle. If neither required value is available, both show `/ --`. The artwork follows the configured vehicle; if it is unavailable, the tile falls back to a generic factory car image, then to labelled rows.

The screenshot was captured in the HMI simulator. On-car validation is pending.

### Electrical


The teal Electrical group combines **Battery voltage**, **HV battery** and **Electric energy**, in that order.

![Battery voltage tile](images/electrical.png)

**Battery voltage** displays the 12 V electrical-system reading as a gauge and numerical value. It retains the last valid reading when a later sample is unavailable.


![Electrical tile pages: HV battery and Electric energy](images/energy.png)

| Page | What it adds |
| --- | --- |
| HV battery | High-voltage battery state of charge as a percentage. |
| Electric energy | The reported electrical power or consumption, retaining its actual unit: kW or kWh/100 km. |

### Car

The **Car** group uses a navy badge and provides the vehicle information pages below.

The consumption dials show the vehicle-reported primary and secondary consumption for short-term and long-term trip periods, retaining the supplied units.

| Page | What it adds |
| --- | --- |
| Fuel level | Fuel and available battery levels shown as segmented bars with numerical readings. |
| Real vehicle speed | Vehicle-reported speed in km/h or mph, following the factory speed setting. |
| Torque | The retained torque view; hidden by default on fresh installations. Live data availability depends on the vehicle and supported feed. |
| Short-term primary | Primary consumption for the short-term trip period. |
| Short-term secondary | Secondary consumption for the short-term trip period, when reported. |
| Long-term primary | Primary consumption for the long-term trip period. |
| Long-term secondary | Secondary consumption for the long-term trip period, when reported. |

### Time

The **Analog clock** displays the infotainment system’s local time with hour, minute and seconds hands. Its title can be hidden using **Hide tile titles**.

![Clock faces: Cupra and Blank with titles hidden](images/clock.png)

### Shared tile behavior

| Feature | Description |
| --- | --- |
| Selectable pages | Individual checkboxes in Display & tiles settings include or exclude pages from the vertical swipe sequence. A group with every page hidden disappears from the picker. |
| Remembered selection | Tile placement and selected pages survive normal navigation and saved-selection restoration. |
| Native gestures | Vertical page swipes coexist with horizontal Home navigation and long-press replacement. |
| Gauge entrance animation | Instruments sweep on entry and reveal their readings after the entrance completes. |
| Retained readings | Supported numerical readings can retain their last valid value during temporary gaps. Torque freshness, axle target availability, wheel temperature and TPMS validity are handled separately; unavailable data is not fabricated. |
| Observed min/max | Optional rim markers show the observed session minimum and maximum on supported scalar gauges. They are not the API's declared limits. |
| Demand-based data | Vehicle subscriptions follow the displayed measurements, avoiding duplicate subscriptions for each tile. |


## Tile appearance and personalization

Custom tile appearance lives in **System settings → HMI+ → Display & tiles**. Appearance changes apply to the custom tiles without replacing their selected measurement or desktop position.

![Display & tiles settings](images/desktop-settings.png)

Individual page checkboxes appear below the appearance and Shift light controls. Enable **Shift light** here to include it in the Performance swipe sequence.

### Tile titles

**Hide tile titles** under **Display & tiles → Custom tile appearance** removes the tile heading while keeping the instrument and its readings visible. The preference is saved across restarts.

### Backgrounds

![All backgrounds: Near black, Steel blue, Black, Dark purple, Blue waves, Green, Copper, Dark blue, Charcoal, Slate blue, Carbon fibre and Cupra](images/backgrounds.png)

All backgrounds are currently using factory standard backgrounds, except for Full Black, Carbon fibre and Cupra which are custom made.

### Pointer type

**System settings → HMI+ → Display & tiles → Custom tile appearance → Pointer type** offers **Pointer** (the default) and **Fill arc**. Fill arc fills the dial up to the current reading using the selected pointer colour. Steering-style gauges fill outward from zero; compass and G-meter indicators retain their existing presentation. The selection is saved across restarts.

![Pointer and Fill arc at the same illustrative battery-voltage reading](images/pointer-types.png)

### Selectable dial faces

**System settings → HMI+ → Display & tiles → Custom tile appearance → Dial face** changes the artwork behind the gauge, independently of the surrounding tile background. The choice is saved across restarts; **Blank** is the default.

The current selector contains **19 choices**: **Audi**, **Audi chrome**, **Audi dual ring**, **Black tint**, **Blank**, **Classic**, **Cupra**, **Dark glossy**, **Graphite**, **Minimal**, **Minimal dual ring**, **Monitor gray**, **Seat**, **Skoda**, **Skoda matte**, **Smoked glass**, **VW**, **VW dual ring** and **VW steel**.

**Black tint** adds a translucent dark fill, allowing the tile background to show through. **Monitor gray** uses a solid dark-gray fill. **Blank** leaves the dial without additional face artwork. The other choices offer metallic rims, gloss, texture or dual-ring designs.

The comparison below shows all 19 choices with the **regular pointer**, identical readings and the same tile background so the faces remain visible.

![All 19 dial-face options with regular pointers, labeled with their selector names](images/dial-faces.png)

Scroll the selector to reach all options.

### Pointer colours

**System settings → HMI+ → Display & tiles → Custom tile appearance → Pointer colour** offers **Orange, Red, White, Blue, Cupra and Ambient**. Red is the default. The accent also applies to the compass marker and north indication.

**Ambient** follows the selected **contour-lighting colour** for both the regular **Pointer** and **Fill arc**, including factory presets and custom RGB colours. It follows the contour colour rather than the base-lighting colour. If contour readback is unavailable, the indicator uses the default red. The Ambient choice is saved across restarts; the five fixed colours remain independent of lighting changes.

![All six pointer-colour choices, with Ambient examples for a factory preset, custom RGB and Fill arc](images/pointer-colours.png)

The Ambient examples use a simulated 1.5 bar boost reading.

### Tick density

Choose **Standard**, **Fine** for a denser scale, or **Minimal** for major ticks only.

![Standard, Fine and Minimal gauge tick options](images/tick-density.png)

### Gauge values and min/max indicators

**Show gauge values** controls the scale numbers around the dial; the central measurement remains visible. **Show min/max indicators** independently controls observed extrema markers without clearing their history. The single currently loaded gauge style is HMI+.

![Gauge scale values switched on and off](images/gauge-values.png)


## Full-screen vehicle instruments

### Performance Monitor

A native full-screen instrument view, accessible from the Car menu, with boost, power and oil-temperature gauges. Each of its three columns can independently switch between boost, G-meter, coolant temperature, power and oil temperature, using the arrows or a vertical swipe.

![Full-screen Performance Monitor](images/performance-monitor.png)

### Offroad Information

A companion native screen showing compass, altitude and steering angle, also accessible from the Car menu. Each column independently selects compass, altitude, coolant temperature, oil temperature or steering angle.

![Full-screen Offroad Information](images/offroad-information.png)

## Android Auto and navigation

Open **System settings → HMI+ → Navigation & maps**. **Cluster map source** and **Navigation tile source** are adjacent at the top; cluster-map controls follow below.

![Navigation & maps with adjacent Cluster map source and Navigation tile source selectors](images/cluster-settings.png)

| Feature | Description |
| --- | --- |
| Android Auto map in the cluster | Displays the phone's secondary map stream in the digital cockpit while primary Android Auto stays on the main HMI. |
| Android Auto Navigation tile | Presents the secondary map in the existing Navigation tile, with a proportional crop that fills the tile. Main AA, cluster and tile were confirmed working together on the car. |
| Independent map sources | Separate selectors choose **Native Navigation** or **Android Auto** for the cluster and Navigation tile. |
| Native fallback | Returns to the native map when the Android Auto source is unavailable. |
| Cluster map placement | Pixel-based horizontal/vertical position and edge margins adjust where the map sits. |
| Map-only presentation | Hide the turn card, configure the safe area and top/bottom content insets. Options needing a fresh AA session are marked in the HMI. |
| Runtime controls | Restart the cluster map, restore defaults, configure stall timeout and native-map restoration, and select diagnostic logging/frame dumps. |
| Native guidance bridge | Translates phone guidance into the factory turn/distance presentation. Google Maps and Waze instructions have been observed updating, clearing and resuming; specialized maneuver mapping remains incomplete. |
| Factory arrival time and remaining distance | Google Maps guidance has shown ETA and remaining distance in the factory cluster fields. Cancelling the route cleared both fields while leaving the map visible. Reboot/startup acceptance of the complete USB package and Waze behavior remain to be verified. |

## Ambient lighting

### Individual - Custom colour

Adds **Custom** as the first swatch in the factory Individual colour palette. Selecting it reveals one white-to-rainbow slider while keeping the vehicle graphic visible. Colour changes are sent when the slider is released; choosing a standard swatch closes the editor. Ambient and contour channels retain their separate editors.

The palette supports Custom plus up to 30 colours advertised by the vehicle. It does not invent extra production presets. The vehicle graphic previews base and contour colours independently in the Colour and Brightness editors.

![Custom ambient colour swatch and spectrum slider](images/ambient-custom.png)


## Disable start-stop

Open **System settings → HMI+ → Vehicle preferences → Disable start-stop**. With the switch **On**, HMI+ remembers that automatic start-stop should stay disabled and reapplies that preference after ignition cycles, HMI restarts or vehicle resets, once the vehicle allows the request.

![Disable start-stop switched on](images/start-stop-on.png)

Switch it **Off** to stop enforcing deactivation and request the normal enabled state. This changes a vehicle preference; it does not change ECU coding or directly start or stop the engine.

![Disable start-stop switched off](images/start-stop-off.png)

## Remember driving profile

**System settings → HMI+ → Vehicle preferences → Remember driving profile** remembers the main driving profile alongside the separate Disable start-stop preference. It defaults to **Off**.

Activate the desired profile—such as **Comfort**, **Sport**, **CUPRA** or **Individual**—then enable **Remember driving profile**. Later confirmed profile changes update the saved choice even while settings are closed. Turning the option Off saves cancellation of automatic restoration.

![Vehicle preferences with Remember driving profile and Disable start-stop](images/remember-driving-profile.png)

On the next ignition session or a stationary HMI restart, HMI+ requests the saved profile once when valid vehicle feedback confirms that it is supported, available and unrestricted. Movement during startup skips restoration for that session. Later driver choices take precedence; the feature does not continuously enforce a profile or repeatedly retry during a drive. The saved preference survives a full HMI reboot.

This remembers the **main profile**. It does not copy Individual component settings or independently change Electric, Hybrid or Battery hold mode. The vehicle controls application of the requested profile.

Ignition restoration, full HMI reboot restoration, changes with settings closed and Off cancellation have been verified using simulated vehicle feedback. Physical ECU acceptance and complete component reapplication remain unverified.

### Show all driving profiles (display only)

**System settings → HMI+ → Vehicle preferences → Show all driving profiles (display only)** exposes additional profile choices in the HMI. It does not enable new drivetrain or chassis capabilities. Vehicle support determines whether a selected profile can be applied. This setting is saved separately from Remember driving profile.

![Vehicle preferences with the display-only driving-profile setting](images/vehicle-preferences.png)

## Welcome and goodbye sounds

![Lower Vehicle preferences rows with Welcome sound and Goodbye sound](images/vehicle-preferences-lower.png)

Two independent checkboxes in **System settings → HMI+ → Vehicle preferences** control **Welcome sound** and **Goodbye sound**. They use OEM profile preferences and factory tones. Playback follows valid ignition transitions; starting the HMI or changing a checkbox does not preview or replay a tone.

## Automatic OEM startup recovery

HMI+ records each launch attempt before starting its Java modules. After three unsuccessful launches of the **same installed release**, the **fourth attempt starts the saved factory (OEM) launcher**. HMI+ background services and cluster startup are skipped on that fallback boot. Settings and installed releases are retained; this is not an uninstall.

A successful start requires **90 seconds of stable operation**, with the factory watchdog advancing at least three times, and clears the unsuccessful-start streak. A clean stop observed after watchdog progress leaves the previous streak unchanged. An abrupt power loss before a successful start is confirmed counts as an unsuccessful attempt. A different installed release starts with a fresh counter.

## Language

HMI+ follows the factory interface language. English, Dutch, German, Spanish, Italian, Polish and Portuguese translations are included. Unsupported languages and missing translations fall back to English; no separate HMI+ language selector is needed.

## Work in progress

- Live Torque availability remains dependent on fresh, valid input through the supported feed. Hide measurements your vehicle does not supply in **Display & tiles**.
- Steering-wheel control of cluster-map zoom and custom welcome/goodbye audio remain planned.

## Vehicle support and compatibility

- **Vehicle data varies by car.** Engine type, equipment, coding and other vehicle modules affect which readings reach the infotainment system. Missing data can show `--`; hide unavailable pages in **Display & tiles**.
- **Measured tyre pressures require Direct TPMS.** Indirect tyre monitoring does not provide per-wheel pressure readings. A compatible Direct TPMS retrofit is needed where it was not factory fitted.
- **The second navigation map depends on the navigation app.** HMI+ cannot show a cluster map that the app does not supply.
- **Software 1988 remains pending.** No dump or required file-hash verification is available. The displayed HMI version alone does not establish compatibility; installer checks remain in place.
- **Use the USB release as shipped.** Modified packages, including files changed by AI tools, are unsupported. Reproduce problems with a fresh extraction of the official ZIP before reporting them.
