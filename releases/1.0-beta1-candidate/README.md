# HMI+ 1.0 Beta 1 — local release candidate

Public display name: **HMI+ 1.0 Beta 1**  
Supported firmware: **LG MOI3 H42.325.153**  
Internal build: `20261203-usb08` (installer sequence `2026120308`)

Download: [HMIPlus-1.0-Beta1-H42.325.153.zip](HMIPlus-1.0-Beta1-H42.325.153.zip)  
SHA-256: `7ddfa6c71fb9c0c7392f936a608b73d2d4f1a4c12a44817b468f62fce646892e`

This local public candidate is derived from the exact verified USB08 archive (`ee87fc48e8601dde0528ca165e656886151423478e02616044166318fc7b9396`). It omits only seven manual telemetry tool files under `HMI+/tools/` and thirteen internal proof files under `HMI+/verification/`. Two obsolete claims about those tools were removed from `START_HERE.html`. The `Data` and `Meta` factory carrier, root `fix_hw_partnumber.sh`, all HMI+ installer and system files, both placeholders, and the module and ESD instructions retain their original bytes. Retained ZIP permissions and timestamps are preserved.

`HMI+/package.json` remains byte-identical to USB08, including internal release `20261203-usb08` and sequence `2026120308`. All 40 protected payload hashes match that manifest, and all 16 HMI modules remain. Existing USB installations retain their update and rollback ordering.

Offline verification: ZIP CRC, exact 20-member removal, retained bytes and metadata, carrier identity, protected hashes and module count passed. The exact filtered ZIP passed five applicable installer fixtures: clean install, unsupported firmware/receiver rejection, update with preferences and rollback, USB07 menu preview/update/rollback, and two-phase menu uninstall. Two inherited USB02-only fixtures were skipped. Details are in [verification.json](verification.json); rerun the installer fixture with `test_public_beta.py` in WSL Ubuntu.

This candidate is **not published**. The USB08 payload passed offline ARM and module checks, but the filtered ZIP and its factory software update carrier still need parked vehicle installation and hardware acceptance. The adjacent [verification report](verification.json) records the package checks.
