# HMI+ 1.2 Beta USB47 source

Release `20261214-usb47-v1-2-beta`, sequence `2026121447`, targets LG MOI3 HMI `H42.325.153` and the pinned Android Auto binary pairs for MOI3 software 1988 and 1989. See [Building HMI+](../../BUILD.md) for the shared toolchain and firmware layout.

USB47 makes the Ambient gauge pointer follow the factory interior LED colour for named lighting themes and drive-profile-linked lighting. Individual mode continues using contour RGB. The release-specific Java change is in [AmbientContourColor.java](../../Tools/hmi-local/overlay/performance/src/moi3/performance/AmbientContourColor.java).

| Input | SHA-256 |
| --- | --- |
| `HMIPlus-1.2-Beta-MOI3-1988-1989-USB47-full.zip` | `afbaeb3d5ffff167f9edd06ddf2149ade5463c17d0dc23769027d399e3dd4451` |
| `HMIPlus-1.2-Beta-MOI3-1988-1989-USB46-full.zip` | `2df3af228a9006e735a30ee92d59859f203093888bdf12ac7154d80540ddd821` |
| `vw/hmi/jar/MIBHMI-STD-H42.325.153-bin.jar` | `af2412ae4674fef3f69868a3a5b0ace6cfe5008a3583d57c0ec02a951afe85db` |

## Verify and reproduce the runtime change

Run from the checkout root. Supply just `--usb47` to verify the sealed archive, release identifier, CRCs, package inventory, 18 HMI modules and cluster checksums.

```sh
python3 Tools/hmi-oncar/verify_usb47.py \
  --usb47 /path/to/USB47-full.zip \
  --dump /path/to/firmware-dump \
  --output build/tile-runtime.jar
```

With `--dump`, the verifier recompiles the Ambient pointer class and compares every member of the resulting runtime JAR against USB47 before writing the optional output. Add `--usb46 /path/to/USB46-full.zip` to compile against USB46 and verify the historical package delta. OpenJDK 25.0.5.1 produced the matching class bytes.

```sh
MOI3_DUMP=/path/to/firmware-dump MOI3_TEST_INJECTION="$PWD/build/tile-runtime.jar" \
  python3 -m unittest discover -s Tools/hmi-local/tests -p test_ambient_pointer.py
```

## Source coverage and verification

The checkout contains HMI feature and module source, translations and selected cluster code. The reference `tile-runtime.jar` supplies `moi3.performance.ToolboxSettings` when compiling the exported source. Some inherited Java implementations were restored using the project source and sealed module interfaces. The exported Java source passed type checking against those interfaces. The byte-for-byte Java rebuild covered the Ambient pointer class, and the complete runtime JAR assembled from the USB46 reference matched sealed USB47 byte-for-byte.

The sealed archive checks and Ambient pointer callback regression passed on the source-release host. The original build records show successful ARM Java 8 discovery and linkage for all 18 sealed modules. The final Linux installer fixture was unavailable on the source-release host. The release record still lists parked-vehicle acceptance as pending.

A full distribution rebuild requires the factory carrier, native Android Auto components, supplier artwork and resources, device maintenance tooling, and inherited inputs such as the Data Monitor catalogue.
