# HMI+ 1.0 Beta 1 for LG MOI3 H42.325.153

This is the complete factory-layout USB installer. Extract the ZIP to the root of a USB drive, retaining `Data`, `Meta`, `fix_hw_partnumber.sh`, and `HMI+`. Follow `START_HERE.html` inside the ZIP for installation, updates, rollback, and uninstall.

This update fixes the Performance Monitor and Offroad Information backgrounds on other skins, applies factory unit preferences to custom tiles and monitors, and keeps the Shift light visible in the ninth desktop tile. It adds no new functionality. Shift light was already documented in the feature guide.

HMI+ follows the factory interface language. English, Dutch, German, Spanish and Italian translations are included, with English fallback for unsupported languages.

Internal release: `20261204-usb19`, sequence `2026120419`. Based on public USB18. Four HMI modules change: `tile-runtime`, `datamonitor`, `sportmonitor`, and `offroadmonitor`. The other 12 modules, the factory carrier, installer, Android Auto components, and Italian resources retain their public USB18 bytes.

The exact ZIP passed offline clean installation, USB18 menu update and rollback, package checksums, and ARM Java 8 module discovery and linkage. On-car acceptance is pending.
