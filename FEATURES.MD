# HMI+ feature gallery

Here's a visual overview of the custom HMI work, which is currently mostly Seat/Cupra specific.
These are real HMI screenshots, not mockups. 


## Contents

- [Custom desktop tiles](#custom-desktop-tiles)
- [Tile appearance and personalization](#tile-appearance-and-personalization)
- [Full-screen vehicle instruments](#full-screen-vehicle-instruments)
- [Android Auto and navigation](#android-auto-and-navigation)
- [Ambient lighting](#ambient-lighting)
- [Welcome and goodbye sounds](#welcome-and-goodbye-sounds)
- [TODO](#TODO)

## Custom desktop tiles

Seven custom tile groups provide **22 shipped pages**. Swipe vertically within a tile to change its page, and horizontally to move between Home pages. The expanded desktop supports **nine slots** across three banks. Custom tiles use the factory tile picker, hold-to-replace interaction, page indicators, entrance animations and saved tile selections.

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

![Battery voltage tile](images/electrical-0.png)

**Battery voltage** displays the 12 V electrical-system reading as a gauge and numerical value.




### Energy

![Energy tile pages: HV battery and Electric energy](images/energy.png)

| Page | What it adds |
| --- | --- |
| HV battery | High-voltage battery state of charge as a percentage. |
| Electric energy | The reported electrical power or consumption, retaining its actual unit: kW or kWh/100 km. |

### Vehicle

![Vehicle tile pages: Vehicle status, Gear, Fuel level and Recuperation level](images/vehicle.png)

| Page | What it adds |
| --- | --- |
| Vehicle status | A compact summary of reported lights, doors/windows and climate-zone information. |
| Gear | Current/recommended gear and transmission state, including reverse when available. |
| Fuel level | Fuel percentage with a horizontal level bar; an HV battery row appears when a valid percentage is available. |
| Recuperation level | The reported regeneration setting as a level, rather than a power measurement. Unavailable states stay distinct from a valid level. |

### Shared tile behavior

| Feature | Description |
| --- | --- |
| Selectable pages | Individual checkboxes in Desktop tiles settings include or exclude pages from the vertical swipe sequence. A group with every page hidden disappears from the picker. |
| Remembered selection | Tile placement and selected pages survive normal navigation and saved-selection restoration. |
| Native gestures | Vertical page swipes coexist with horizontal Home navigation and long-press replacement. |
| Gauge entrance animation | Instruments sweep on entry and reveal their readings after the entrance completes. |
| Retained readings | Valid numerical readings survive temporary data gaps; unavailable data does not become a fabricated measurement. |
| Observed min/max | Optional rim markers show the observed session minimum and maximum on supported scalar gauges. They are not the API's declared limits. |
| Demand-based data | Vehicle subscriptions follow the displayed measurements, avoiding separate subscriptions for each 



## Tile appearance and personalization

Custom tile appearance lives in **System settings - Desktop tiles**. Appearance changes apply to the custom tiles without replacing their selected measurement or desktop position.

![Desktop tiles settings](images/desktop-settings.png)

![Custom tile appearance controls](images/desktop-settings-appearance.png)

Individual page checkboxes appear below the appearance controls:

![Custom tile page selection](images/desktop-settings-pages.png)

### Backgrounds

![All backgrounds: Near black, Steel blue, Black, Dark purple, Blue waves, Green, Copper, Dark blue, Charcoal, Slate blue, Carbon fibre and Cupra](images/backgrounds.png)

All backgrounds are currently using factory standard backgrounds, except for Full Black, Carbon fibre and Cupra which are custom made.

### Pointer type

**System settings - Desktop tiles - Custom tile appearance - Pointer type** offers **Pointer** (the default) and **Fill arc**. Fill arc fills the dial up to the current reading using the selected pointer colour. Its width matches the major ticks, which remain visible above the fill. Steering-style gauges fill outward from zero; compass and G-meter indicators retain their existing presentation. The selection is saved across restarts.

![Pointer type selector with Pointer and Fill arc options](images/pointer-type-settings.png)

![Pointer and Fill arc at the same illustrative battery-voltage reading](images/pointer-types.png)

### Pointer colours

Choose **Orange, Red, White, Blue or Cupra**. The same accent also applies to the compass marker and north indication. Red is the default.

![All five pointer colours, labeled with their option names](images/pointer-colours.png)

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

![Cluster maps settings](images/cluster-settings.png)

![Cluster map positioning controls](images/cluster-placement.png)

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

The gallery shows the HMI controls for this integration. **A fresh live map/tile screenshot is not included:** the offline simulator has no connected phone stream, and recorded physical acceptance did not produce a usable screenshot. The historical map capture contains a home marker and is not republished here.

## Ambient lighting

### Individual - Custom colour

Adds **Custom** as the first swatch in the factory Individual colour palette. Selecting it reveals one white-to-rainbow slider while keeping the vehicle graphic visible. Colour changes are sent when the slider is released; choosing a standard swatch closes the editor. The selected option has a single outline, and the palette scrolls normally. Ambient and contour channels retain their separate editors.

The palette supports Custom plus up to 30 colours advertised by the vehicle. It does not invent extra production presets.

![Custom ambient colour swatch and spectrum slider](images/ambient-custom.png)


## Welcome and goodbye sounds

Two independent checkboxes in native **Sound settings** control **Welcome sound** and **Goodbye sound**. They use OEM profile preferences and factory tones. Playback follows valid ignition transitions; starting the HMI or changing a checkbox does not preview or replay a tone. Duplicate automatic goodbye playback is suppressed.

## TODO:
- Outside temperature, Drive torque and Generator load are currently work in progress.
