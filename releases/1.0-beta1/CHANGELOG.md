# HMI+ 1.0 Beta 1

- Fixed HMI+ settings updates after a managed installation by preparing `/vw` before the existing boot helper starts cluster maps and the update worker.
- USB installation now tolerates unrelated files on the stick. Only files listed in the verified package inventory are installed.
- Fixed clean installation when the stock software updater leaves `/vw` mounted read-only. The installer tries `mount -o remount,rw /vw`, falls back to the verified `/dev/mmcblk0p55` mount, and checks writability before staging files.
- Fixed gauge titles overlapping upper tick labels, and restored the factory-style title font from the first render.
- Added a Shift light tile with configurable Yellow and Red RPM indicator zones and a red SHIFT cue.
- Added a Hide titles setting for custom tiles.

- Credits now thank Remko and François for their support and state that HMI+ is available for free at github.com/jilleb.

- Added complete Italian translations for HMI+ settings, tiles, monitors, ambient controls, and lifecycle sounds.

- Credits add the line "no thanks to Vasco and Boris" immediately below the Remko and François acknowledgment.

- Fixed Performance Monitor and Offroad Information backgrounds on other skins.
- Custom tiles and monitors now follow factory temperature, pressure, distance and speed units, converting readings and dial ranges where needed.
- Fixed Shift light clipping in the ninth, outer-right desktop tile.
