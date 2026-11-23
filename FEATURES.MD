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
- [Automatic stop/start](#automatic-stopstart)
- [Remember driving profile](#remember-driving-profile)
- [Welcome and goodbye sounds](#welcome-and-goodbye-sounds)
- [TODO](#TODO)

## HMI+ settings

Open **System settings → HMI+** to access the custom settings.

![System settings with one HMI+ entry](images/system-settings.png)

![HMI+ settings categories](images/hmi-home.png)

| Category | Settings |
| --- | --- |
| Display & tiles | Tile backgrounds, dial faces, pointers, scale options and page visibility. |
| Navigation & maps | Cluster map source and Navigation tile source together at the top, followed by cluster-map controls. |
| Vehicle preferences | Automatic stop/start, Remember driving profile, Welcome sound and Goodbye sound. |
| Updates & information | USB update checks and actions, installation status, diagnostics export, rollback and stock-startup restoration. |

The factory ambient-light editor and native factory controls retain their existing locations. Hidden Expert access remains the blank row at the bottom of System settings.

## Custom desktop tiles

![The six custom tile picker groups: Performance, Tyres, Offroad, Electrical, Temperatures and Car](images/tile-groups.png)

The picker shows **Electrical** with its battery badge and **Car** with its car badge. Electrical includes Battery voltage, HV battery and Electric energy.

Six custom tile groups provide the pages described below. Swipe vertically within a tile to change its page, and horizontally to move between Home pages. The expanded desktop supports **nine slots** across three banks. Custom tiles use the factory tile picker, hold-to-replace interaction, page indicators, entrance animations and saved tile selections.

### Temperatures

![Temperature tile pages: Gearbox oil temperature, Coolant temperature and Oil temperature](images/temperatures.png)

| Page | What it adds |
| --- | --- |
| Gearbox oil temperature | A  earbox oil temperature gauge. |
| Coolant temperature | Speaks for itself, I guess |
| Oil temperature | And this one as well. |


### Performance

![Performance tile pages: Boost pressure, G-meter, Power, Brake pressure and Accelerator position](images/performance.png)

| Page | What it adds |
| --- | --- |
| Boost pressure | A pressure gauge with a numerical reading in bar. **Not available on all cars.** |
| G-meter | Lateral and longitudinal acceleration on a two-axis display. |
| Power | A power gauge and numerical readout in kW. **Not available on all cars.** |
| Brake pressure | The reported brake pressure in bar. |
| Accelerator position | Pedal position as a percentage. |


### Offroad

![Offroad tile pages: Altitude, Steering angle, Compass, Yaw rate and Wheel angle](images/offroad.png)

| Page | What it adds |
| --- | --- |
| Altitude | Elevation with a circular instrument presentation. |
| Steering angle | Steering-wheel angle in degrees. |
| Compass | Heading with cardinal directions and a coloured north marker. |
| Yaw rate | The vehicle's reported rotation rate. |
| Wheel angle | Front road-wheel angle, separate from steering-wheel angle. |

### Tyres

![Tyre pressure and temperature tile pages](images/tyres.png)


Note: There will probably a more visually appealing way to display these.
Note2: Tyre temperatures are currently still a work in progress.

| Page | What it adds |
| --- | --- |
| Tyre pressures | Individual front-left, front-right, rear-left and rear-right pressure readings. |
| Tyre temperatures | Individual temperatures for the four tyres, when reported by the vehicle. **Not functional yet!**|

### Electrical


The teal Electrical group combines **Battery voltage**, **HV battery** and **Electric energy**, in that order.

![Battery voltage tile](images/electrical.png)

**Battery voltage** displays the 12 V electrical-system reading as a gauge and numerical value.


![Electrical tile pages: HV battery and Electric energy](images/energy.png)

| Page | What it adds |
| --- | --- |
| HV battery | High-voltage battery state of charge as a percentage. |
| Electric energy | The reported electrical power or consumption, retaining its actual unit: kW or kWh/100 km. |

### Car

The **Car** group uses a navy badge and provides the vehicle information pages below.

![Car tile pages: Vehicle status, Gear, Fuel level and Recuperation level](images/vehicle.png)

| Page | What it adds |
| --- | --- |
| Vehicle status | A compact summary of reported lights, doors/windows and climate-zone information. |
| Gear | Current/recommended gear and transmission state, including reverse when available. |
| Fuel level | Fuel percentage with a horizontal level bar; an HV battery row appears when a valid percentage is available. |
| Recuperation level | The reported regeneration setting as a level, rather than a power measurement. Unavailable states stay distinct from a valid level. |

### Shared tile behavior

| Feature | Description |
| --- | --- |
| Selectable pages | Individual checkboxes in Display & tiles settings include or exclude pages from the vertical swipe sequence. A group with every page hidden disappears from the picker. |
| Remembered selection | Tile placement and selected pages survive normal navigation and saved-selection restoration. |
| Native gestures | Vertical page swipes coexist with horizontal Home navigation and long-press replacement. |
| Gauge entrance animation | Instruments sweep on entry and reveal their readings after the entrance completes. |
| Retained readings | Valid numerical readings survive temporary data gaps; unavailable data does not become a fabricated measurement. |
| Observed min/max | Optional rim markers show the observed session minimum and maximum on supported scalar gauges. They are not the API's declared limits. |
| Demand-based data | Vehicle subscriptions follow the displayed measurements, avoiding separate subscriptions for each 


## Tile appearance and personalization

Custom tile appearance lives in **System settings → HMI+ → Display & tiles**. Appearance changes apply to the custom tiles without replacing their selected measurement or desktop position.

![Display & tiles settings](images/desktop-settings.png)

Individual page checkboxes appear below the appearance controls.

### Backgrounds

![All backgrounds: Near black, Steel blue, Black, Dark purple, Blue waves, Green, Copper, Dark blue, Charcoal, Slate blue, Carbon fibre and Cupra](images/backgrounds.png)

All backgrounds are currently using factory standard backgrounds, except for Full Black, Carbon fibre and Cupra which are custom made.

### Pointer type

**System settings → HMI+ → Display & tiles → Custom tile appearance → Pointer type** offers **Pointer** (the default) and **Fill arc**. Fill arc fills the dial up to the current reading using the selected pointer colour. Its width matches the major ticks, which remain visible above the fill. Steering-style gauges fill outward from zero; compass and G-meter indicators retain their existing presentation. The selection is saved across restarts.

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
| Native guidance bridge | Translates newer phone guidance into the factory turn/distance presentation. Google Maps and Waze instructions were confirmed updating, clearing and resuming; specialized maneuver mapping and Waze ETA behavior remain incomplete. |

## Ambient lighting

### Individual - Custom colour

Adds **Custom** as the first swatch in the factory Individual colour palette. Selecting it reveals one white-to-rainbow slider while keeping the vehicle graphic visible. Colour changes are sent when the slider is released; choosing a standard swatch closes the editor. The selected option has a single outline, and the palette scrolls normally. Ambient and contour channels retain their separate editors.

The palette supports Custom plus up to 30 colours advertised by the vehicle. It does not invent extra production presets.

![Custom ambient colour swatch and spectrum slider](images/ambient-custom.png)


## Automatic stop/start

**System settings → HMI+ → Vehicle preferences** opens a separate page with an **Automatic stop/start** switch.

Selecting **On** enables the automatic stop/start system and saves that preference. HMI+ reapplies saved On after a reboot or a later vehicle reset, even while the page is closed, once valid vehicle feedback confirms that the function is available and unrestricted. This remembers and reapplies an HMI preference; it does not change ECU coding or immediately start or stop the engine.

**On**

![Automatic stop/start enabled, with Remember driving profile also visible](images/start-stop-on.png)

Selecting **Off** requests deactivation once and cancels saved-On restoration. It does not continuously enforce Off against later vehicle changes. Leaving the preference untouched sends no request. The switch is confirmed by matching vehicle feedback.

**Off**

![Automatic stop/start disabled, with Remember driving profile also visible](images/start-stop-off.png)

Restoration after reset and reboot with the page closed has been verified using simulated vehicle feedback. Physical ECU behavior and real ignition-cycle restoration remain unverified.

## Remember driving profile

**System settings → HMI+ → Vehicle preferences → Remember driving profile** remembers the main driving profile alongside the separate Automatic stop/start preference. It defaults to **Off**.

Activate the desired profile—such as **Comfort**, **Sport**, **CUPRA** or **Individual**—then enable **Remember driving profile**. Later confirmed profile changes update the saved choice even while settings are closed. Turning the option Off saves cancellation of automatic restoration.

![Vehicle preferences with Remember driving profile and Automatic stop/start enabled](images/remember-driving-profile.png)

On the next ignition session or a stationary HMI restart, HMI+ requests the saved profile once when valid vehicle feedback confirms that it is supported, available and unrestricted. Movement during startup skips restoration for that session. Later driver choices take precedence; the feature does not continuously enforce a profile or repeatedly retry during a drive. The saved preference survives a full HMI reboot.

This remembers the **main profile**. It does not copy Individual component settings or independently change Electric, Hybrid or Battery hold mode. The vehicle controls application of the requested profile.

Ignition restoration, full HMI reboot restoration, changes with settings closed and Off cancellation have been verified using simulated vehicle feedback. Physical ECU acceptance and complete component reapplication remain unverified.

## Welcome and goodbye sounds

![Vehicle preferences with Welcome sound and Goodbye sound controls](images/vehicle-preferences.png)

Two independent checkboxes in **System settings → HMI+ → Vehicle preferences** control **Welcome sound** and **Goodbye sound**. They use OEM profile preferences and factory tones. Playback follows valid ignition transitions; starting the HMI or changing a checkbox does not preview or replay a tone. Duplicate automatic goodbye playback is suppressed.

## TODO:
- Outside temperature, Drive torque and Generator load are currently work in progress.
