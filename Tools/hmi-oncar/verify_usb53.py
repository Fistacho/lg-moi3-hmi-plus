#!/usr/bin/env python3
"""Verify the sealed USB53 package and optionally rebuild its tile selector change."""

import argparse
import io
import os
from pathlib import Path
import subprocess
import tempfile
from zipfile import ZipFile

from module_tools import add
from verify_usb47 import (
    CHANGED_MEMBERS,
    HMI,
    MAIN_SHA,
    ROOT,
    RUNTIME,
    differences,
    expect_file,
    require,
    verify,
)


RELEASE = "20261214-usb53-v1-21-beta"
SEQUENCE = 2026121453
USB53_SHA = "a3f914cc1c78204bd4d1d320436537d2d4cbf549f26b35f275c20b9c645116b1"
USB52_SHA = "08c464fc81f4be97b2cf1b5ed48c205082be5cb3cad5609a804efdcf8851f6bd"
SELECTOR_CLASS = "moi3/performance/PerformanceExtension.class"
SOURCE = ROOT / "Tools/hmi-local/overlay/performance/src" / SELECTOR_CLASS.replace(".class", ".java")


def rebuild_runtime(base, release, dump, javac):
    predecessor_supplied = base is not release
    if predecessor_supplied:
        require(differences(base, release) == CHANGED_MEMBERS, "Unexpected USB52-to-USB53 ZIP delta")

    main = dump / "vw/hmi/jar/MIBHMI-STD-H42.325.153-bin.jar"
    expect_file(main, MAIN_SHA)
    stock = [main, dump / "lge/hmi/jar/MIBHMI-DSI.jar", dump / "vw/hmi/lib/osgi.jar"]
    with tempfile.TemporaryDirectory(prefix="hmiplus-usb53-") as directory:
        scratch = Path(directory)
        modules = []
        for member in base.namelist():
            if member.startswith(HMI + "modules/") and member.endswith(".jar"):
                jar = scratch / Path(member).name
                jar.write_bytes(base.read(member))
                modules.append(jar)
        classes = scratch / "classes"
        classes.mkdir()
        subprocess.run(
            [javac, "--release", "8", "-encoding", "UTF-8", "-implicit:none",
             "-cp", os.pathsep.join(map(str, modules + stock)), "-d", str(classes), str(SOURCE)],
            check=True,
        )
        emitted = {p.relative_to(classes).as_posix() for p in classes.rglob("*.class")}
        require(emitted == {SELECTOR_CLASS}, "Unexpected class set from the selector rebuild")
        replacement = (classes / SELECTOR_CLASS).read_bytes()

    package_runtime = release.read(RUNTIME)
    rebuilt = io.BytesIO()
    with ZipFile(io.BytesIO(base.read(RUNTIME))) as original, ZipFile(io.BytesIO(package_runtime)) as expected:
        if predecessor_supplied:
            require(differences(original, expected) == {SELECTOR_CLASS}, "Unexpected USB52-to-USB53 runtime delta")
        require(replacement == expected.read(SELECTOR_CLASS), "Compiled selector differs from USB53")
        with ZipFile(rebuilt, "w") as archive:
            for entry in sorted(original.namelist()):
                data = replacement if entry == SELECTOR_CLASS else original.read(entry)
                add(archive, entry, data)
        with ZipFile(rebuilt) as result:
            require(not differences(result, expected), "Rebuilt tile-runtime member contents differ")
    print("PerformanceExtension.class and every rebuilt tile-runtime member match USB53")
    return rebuilt.getvalue()


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--usb53", required=True, type=Path, help="Local sealed USB53 full ZIP")
    parser.add_argument("--usb52", type=Path, help="Optional sealed USB52 full ZIP to verify the historical delta")
    parser.add_argument("--dump", type=Path, help="Directory holding the owner-supplied HMI JARs")
    parser.add_argument("--javac", default="javac", help="JDK javac command or path")
    parser.add_argument("--output", type=Path, help="Optional path for the rebuilt tile-runtime JAR")
    args = parser.parse_args()
    if (args.usb52 or args.output) and not args.dump:
        parser.error("--dump is required for a rebuild")
    expect_file(args.usb53, USB53_SHA)
    with ZipFile(args.usb53) as release:
        verify(release, release_id=RELEASE, sequence=SEQUENCE, member_count=63, module_count=21)
        if not args.dump:
            return
        if args.usb52:
            expect_file(args.usb52, USB52_SHA)
            with ZipFile(args.usb52) as base:
                data = rebuild_runtime(base, release, args.dump, args.javac)
        else:
            data = rebuild_runtime(release, release, args.dump, args.javac)
        if args.output:
            args.output.parent.mkdir(parents=True, exist_ok=True)
            with args.output.open("xb") as output:
                output.write(data)
            print(f"Rebuilt tile-runtime written to {args.output}")


if __name__ == "__main__":
    main()
