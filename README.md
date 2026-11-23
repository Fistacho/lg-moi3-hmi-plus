![HMI+ feature overview](images/hmi-plus-header.png)

# HMI+

HMI+ brings features we believe should have been there from the factory to the MOI3 infotainment system in SEAT and CUPRA cars. Our aim is to stay as close as possible to the factory look and feel, using native controls, layouts and interactions so the additions feel at home. In some cases, most of a specific feature was already built by the factory development team, and we just had to finish their work. In other places, we had to build things from the ground up to introduce functionality that improves the overall infotainment experience. 

Custom tiles, instrument styling, Android Auto cluster maps and extra preferences for the MOI3 infotainment system in SEAT and CUPRA cars.

![Custom performance tiles](images/performance.png)

## Compatibility

**Currently only suitable for LG MOI3 devices in SEAT/CUPRA vehicles.**

Tested configuration:

| Component | Version |
| --- | --- |
| Platform | `MQB37_SE_HIGH_EU` |
| HMI | `H42.325.153` |
| Firmware | `1989` (`MOI3_EU_SE_R9890L`) |

Other SEAT/CUPRA distributions may work, but are currently untested. **Installation on Volkswagen, Škoda or Audi is not recommended:** these brands use a different HMI, and compatibility has not been established.

**Use this software entirely at your own risk. Installing it will void your warranty. Don't blame me or this repository in case you installed this and it had an unwanted side effect. Read the readme before you continue to use this. It's not a lot of text and totally worth the time.**

## Main features

- **Custom desktop tiles:** performance, temperatures, tyres, offroad, electrical and car information.
- **Personalized instruments:** selectable backgrounds, dial faces, pointer colours, pointer styles and scale options.
- **Android Auto maps:** map projection in the digital cockpit and the Navigation tile, with source and positioning controls.
- **Vehicle preferences:** automatic stop/start memory, remembered driving profile, and welcome/goodbye sound controls.
- **Ambient lighting:** custom colours and matching vehicle previews.
- **One HMI+ settings menu:** display, maps, vehicle preferences and update tools together under **System settings → HMI+**.

See [the full feature gallery](FEATURES.MD) for all features, descriptions and screenshots.

![HMI+ settings menu](images/hmi-home.png)

## Installation

1. Unzip all files from the HMI+ installation archive to the root of a USB drive, keeping the extracted folder structure intact.
2. Plug the USB drive into the car's infotainment USB port.
3. Press and hold the **MENU** button to open the service menu.
4. Enter **Software update** mode.
5. Select the update from the USB drive and follow the on-screen instructions to update the software.
6. Wait for completion and check `HMI+/result.txt` on the USB for the HMI+ result.
7. After a successful installation, perform a normal full head-unit reboot with the phone disconnected.

## Updating

1. Extract the newer complete HMI+ package to the root of a USB drive, keeping its folder structure intact.
2. Park the car, keep the head unit powered and insert the USB drive.
3. Open **System settings → HMI+ → Updates & information → Check USB update**.
4. Review the detected update, then select **Install / update from USB**. Tap again when prompted to confirm.
5. Wait for completion, then perform a normal full head-unit reboot with the phone disconnected.

Compatible extra modules, imported ESD files and saved HMI+ settings are retained. Keep the complete USB package for recovery.

## Recovery

### If HMI+ settings still open

Open **System settings → HMI+ → Updates & information** and select **Roll back HMI+** to return to the previous installed HMI+ release. Confirm when prompted, wait for completion and perform a normal full head-unit reboot.

Rollback requires a previous installation. If none is available, use **Restore stock startup** as described under Uninstalling below.

For troubleshooting, insert a USB drive and choose **Export diagnostics to USB** from the same menu. Keep the exported logs and the USB package's `HMI+/result.txt` when reporting a problem.

### If HMI+ settings will not open

Use the complete installation USB and the unit's software-update menu:

1. On your computer, edit `HMI+/action.txt` on the USB drive to contain exactly one of these values:

   | Value | Action |
   | --- | --- |
   | `rollback` | Select the previous installed HMI+ release. |
   | `restore-stock` | Disable HMI+ startup and restore the original launcher and audio-table state. |
   | `diagnostics` | Export diagnostic logs to the USB drive. |

2. Insert the USB drive, hold **MENU**, enter **Software update** mode and run the package.
3. Wait for completion and check `HMI+/result.txt` on the USB. The software-update screen alone does not confirm that the HMI+ action succeeded.
4. After a successful rollback or stock restoration, perform a normal full head-unit reboot with the phone disconnected.
5. Change `HMI+/action.txt` back to `install` before using that USB for a future installation or update.

This recovery route requires the unit's software-update menu to remain accessible.

## Uninstalling

1. Open **System settings → HMI+ → Updates & information → Restore stock startup**.
2. Confirm when prompted and wait for completion.
3. Perform a normal full head-unit reboot with the phone disconnected.

This disables HMI+ startup and restores the original launcher and audio-table state. It retains HMI+ files, saved preferences and backups; it is not a full deletion of every installed file.

If HMI+ settings are unavailable, use the USB recovery procedure above with `restore-stock` in `HMI+/action.txt`.

## TODO

- [ ] Find additional vehicle-data sources and complete missing dials, including outside temperature, drive torque and generator load.
- [ ] Add translations for the custom interface text.
- [ ] Support custom welcome and goodbye sounds.

## Known issues

### Some dials have no data

Not every dial has data available on every car. Availability depends on what the engine and other vehicle systems report. Work is ongoing to find additional data endpoints and connect more measurements. You can hide unavailable dials under **System settings → HMI+ → Display & tiles**.

### Android Auto cluster maps can disconnect

The Android Auto map in the digital cockpit can occasionally lose its connection, particularly when the connection is unstable or the car is rebooted frequently.

### Waze ETA card

Waze always shows an ETA card on the cluster and Navigation tile screens. This behavior is hardcoded into Waze and cannot be fixed by this repository.

### Phone and Full Link may be unavailable after a reboot

After rebooting the infotainment, **Phone** and **Full Link** may not be usable immediately. This is a known issue with MOI3 devices and is not caused by HMI+.

Workaround: shut down the car, open and close the door, then start the car again. This resets the CLAMP-15 ignition state and, in most cases, reinitializes Phone and Full Link.
