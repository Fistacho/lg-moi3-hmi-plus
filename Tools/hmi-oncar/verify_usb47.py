#!/usr/bin/env python3
"""Verify the sealed USB47 release and optionally rebuild its tile-runtime change."""

import argparse
import hashlib
import io
import json
import os
from pathlib import Path, PurePosixPath
import subprocess
import tempfile
from zipfile import ZipFile


ROOT = Path(__file__).resolve().parents[2]
RELEASE = "20261214-usb47-v1-2-beta"
SEQUENCE = 2026121447
USB47_SHA = "afbaeb3d5ffff167f9edd06ddf2149ade5463c17d0dc23769027d399e3dd4451"
USB46_SHA = "2df3af228a9006e735a30ee92d59859f203093888bdf12ac7154d80540ddd821"
MAIN_SHA = "af2412ae4674fef3f69868a3a5b0ace6cfe5008a3583d57c0ec02a951afe85db"
HMI = "HMI+/system/hmi/"
CLUSTER = "HMI+/system/cluster/"
RUNTIME = HMI + "modules/tile-runtime.jar"
CLASS = "moi3/performance/AmbientContourColor.class"
SOURCE = ROOT / "Tools/hmi-local/overlay/performance/src" / CLASS.replace(".class", ".java")
CHANGED_MEMBERS = {
    "CHANGELOG.md",
    "START_HERE.html",
    "HMI+/package.json",
    HMI + "manifest.json",
    HMI + "modules.properties",
    RUNTIME,
}


def require(condition, message):
    if not condition:
        raise ValueError(message)


def digest(data):
    return hashlib.sha256(data).hexdigest()


def expect_file(path, expected):
    with path.open("rb") as stream:
        actual = hashlib.file_digest(stream, "sha256").hexdigest()
    require(actual == expected, f"Unexpected SHA-256 for {path.name}")


def members(archive):
    names = archive.namelist()
    require(len(names) == len(set(names)), "Duplicate ZIP member")
    for name in names:
        path = PurePosixPath(name)
        require(not path.is_absolute() and ".." not in path.parts and "\\" not in name,
                f"Unsafe ZIP member name: {name}")
    return set(names)


def differences(base, release):
    before = members(base)
    after = members(release)
    return (before ^ after) | {
        name for name in before & after if base.read(name) != release.read(name)
    }


def verify(archive, *, release_id=RELEASE, sequence=SEQUENCE, member_count=60, module_count=18):
    names = members(archive)
    require(len(names) == member_count and archive.testzip() is None,
            f"Invalid {release_id} ZIP inventory or CRC")
    package = json.loads(archive.read("HMI+/package.json"))
    require(package["release"] == release_id and package["sequence"] == sequence,
            f"{release_id} release identity does not match")
    for member, expected in package["files"].items():
        require(digest(archive.read("HMI+/" + member)) == expected, f"Package hash differs: {member}")
    manifest = json.loads(archive.read(HMI + "manifest.json"))
    config = archive.read(HMI + "modules.properties")
    require(digest(config) == manifest["config_sha256"], "HMI module config hash differs")
    require(digest(archive.read(HMI + "loader.jar")) == manifest["loader_sha256"],
            "HMI loader hash differs")
    require(manifest["main_jar_sha256"] == MAIN_SHA, "HMI supplier target does not match")
    modules = manifest["modules"]
    require(len(modules) == module_count and {m["id"] for m in modules} == set(package["module_ids"]),
            "HMI module inventory differs")
    for module in modules:
        require(digest(archive.read(HMI + module["jar"])) == module["sha256"],
                f"HMI module hash differs: {module['id']}")
    for line in archive.read(CLUSTER + "SHA256SUMS").decode("ascii").splitlines():
        if line.strip():
            expected, member = line.split(maxsplit=1)
            member = member.lstrip("*")
            require(digest(archive.read(CLUSTER + member.removeprefix("./"))) == expected,
                    f"Cluster hash differs: {member}")
    print(f"{release_id}: ZIP, CRC and nested inventories passed for all {len(modules)} modules")


def rebuild_runtime(base, release, dump, javac):
    prior_release = base is not release
    if prior_release:
        require(differences(base, release) == CHANGED_MEMBERS, "Unexpected USB46-to-USB47 ZIP delta")
    main = dump / "vw/hmi/jar/MIBHMI-STD-H42.325.153-bin.jar"
    expect_file(main, MAIN_SHA)
    stock = (main, dump / "lge/hmi/jar/MIBHMI-DSI.jar", dump / "vw/hmi/lib/osgi.jar")
    baseline_data = base.read(RUNTIME)
    with tempfile.TemporaryDirectory(prefix="hmiplus-usb47-") as directory:
        scratch = Path(directory)
        baseline = scratch / "baseline.jar"
        baseline.write_bytes(baseline_data)
        classpath = os.pathsep.join(map(str, (baseline, *stock)))
        subprocess.run(
            [javac, "--release", "8", "-encoding", "UTF-8", "-cp", classpath,
             "-d", str(scratch), str(SOURCE)],
            check=True,
        )
        classes = {file.relative_to(scratch).as_posix(): file for file in scratch.rglob("*.class")}
        require(set(classes) == {CLASS}, "The rebuild emitted an unexpected class set")
        replacement = classes[CLASS].read_bytes()

    rebuilt = io.BytesIO()
    with ZipFile(io.BytesIO(release.read(RUNTIME))) as expected, ZipFile(io.BytesIO(baseline_data)) as original:
        if prior_release:
            require(differences(original, expected) == {CLASS}, "Unexpected USB46-to-USB47 runtime delta")
        require(replacement == expected.read(CLASS), "Compiled AmbientContourColor differs from USB47")
        with ZipFile(rebuilt, "w") as archive:
            for entry in original.infolist():
                data = replacement if entry.filename == CLASS else original.read(entry)
                archive.writestr(entry, data)
        with ZipFile(rebuilt) as result:
            require(not differences(result, expected), "Rebuilt tile-runtime member contents differ")
    print("AmbientContourColor.class and every rebuilt tile-runtime member match USB47")
    return rebuilt.getvalue()


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--usb47", required=True, type=Path, help="Local sealed USB47 full ZIP")
    parser.add_argument("--usb46", type=Path, help="Optional sealed USB46 full ZIP to verify the historical delta")
    parser.add_argument("--dump", type=Path, help="Directory holding the owner-supplied HMI JARs")
    parser.add_argument("--javac", default="javac", help="JDK javac command or path")
    parser.add_argument("--output", type=Path, help="Optional path for the rebuilt tile-runtime JAR")
    args = parser.parse_args()
    if (args.usb46 or args.output) and not args.dump:
        parser.error("--dump is required for a rebuild")
    expect_file(args.usb47, USB47_SHA)
    with ZipFile(args.usb47) as release:
        verify(release)
        if not args.dump:
            return
        if args.usb46:
            expect_file(args.usb46, USB46_SHA)
            with ZipFile(args.usb46) as base:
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
