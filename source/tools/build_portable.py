#!/usr/bin/env python3
"""Offline alternative to :patches:buildAndroid for this Java-only extension tree.

Use Python 3.9+, JDK 21, and the unpacked Gradle 9.7.1 wrapper. Place the
following dependencies in --deps. The script checks checksums and needs no
network or credentials. Extract only classes.jar from each AAR.

android-36/android.jar   Android SDK platform 36 revision 2
material.jar             Google Maven com.google.android.material:material:1.7.0 (AAR)
appcompat.jar            Google Maven androidx.appcompat:appcompat:1.5.0 (AAR)
annotation.jar           Google Maven androidx.annotation:annotation:1.3.0
r8.jar                   Google Maven com.android.tools:r8:9.6.1
gson.jar                 Maven Central com.google.code.gson:gson:2.14.0
desktop119.jar           MorpheApp/morphe-desktop release v1.19.0, morphe-desktop-1.19.0-all.jar

The Desktop CLI supplies Patcher 2.0.0 and smali only on the classpath.
Use a private cache and fix SOURCE_DATE_EPOCH for repeatable timestamps.
"""

import argparse
from collections import Counter
from concurrent.futures import ThreadPoolExecutor
from hashlib import sha1, sha256
import json
import os
from pathlib import Path
import re
import subprocess
from tempfile import TemporaryDirectory
from zipfile import ZipFile, ZipInfo, ZIP_DEFLATED

INPUTS = {
    "android-36/android.jar": "d9eb9da824d9e247a352f570f01e1169e725b2954bca9e283a71786c59b59f9a",
    "material.jar": "0d538bf38aed8c43a2b87a579e129c07af1694005d9cde6e374debdfedfa6b64",
    "r8.jar": "1067d4bb884a065f7a73119e8adbfecfe260d5c53018a4cb4f2592061cbf62a2",
    "gson.jar": "2cbd119bf1961c28788310963dc80ba65f58cdeec1dd139c8bdb1240faa2c36f",
    "desktop119.jar": "deb5d931f3899b20a119637473d338c52585f0c561b5d8b2856b916fe90163b5",
}
ALLTRAILS = {
    "appcompat.jar": "95d2083e3ab7b91b164012f9671e5642f71f8d60ea660435ae02953a83ed02c4",
    "annotation.jar": "97dc45afefe3a1e421da42b8b6e9f90491477c45fc6178203e3a5e8a05ee8553",
}
JAVAC = ["java", "-XX:TieredStopAtLevel=1", "-m", "jdk.compiler/com.sun.tools.javac.Main"]


def run(*cmd, **kwargs):
    subprocess.run(cmd, check=True, **kwargs)


def write_entry(archive, name, data):
    # ZipInfo's fixed epoch and ordered entries avoid machine timestamps.
    archive.writestr(ZipInfo(name), data, compress_type=ZIP_DEFLATED)


def jar_classes(source, target):
    with ZipFile(target, "w") as archive:
        for path in sorted(source.rglob("*")):
            if path.is_file():
                write_entry(archive, path.relative_to(source).as_posix(), path.read_bytes())


def dex(deps, program, output, minimum, libraries):
    run("java", "-XX:TieredStopAtLevel=1", "-Xmx2g", "-cp", deps / "r8.jar", "com.android.tools.r8.D8",
        "--thread-count", "2", "--release", "--min-api", minimum,
        "--lib", deps / "android-36/android.jar",
        *(arg for jar in libraries for arg in ("--classpath", jar)),
        "--output", output, program)
    if list(output.glob("*.dex")) != [output / "classes.dex"]:
        raise ValueError(f"{program} must produce exactly one dex file")
    return (output / "classes.dex").read_bytes()


def compile_extension(module, deps, cache, key, java_level):
    gradle = (module / "build.gradle.kts").read_text()
    name = re.search(r'name\s*=\s*"(extensions/\w+\.mpe)"', gradle)[1]
    minimum = re.search(r'minSdk\s*=\s*(\d+)', gradle)[1]
    if list(module.glob("**/src/main/**/*.kt")):
        raise ValueError(f"Unsupported Kotlin extension in {module}")
    sources = sorted((module / "src/main/java").rglob("*.java"))
    if module.name == "samsungkeyboard":
        sources += sorted((module.parents[1] / "patches/src/main/java/org/ungoogled/honeyboardexport").glob("*.java"))
    stubs = sorted((module / "stub/src/main/java").rglob("*.java"))
    digest = sha256(key + gradle.encode())
    libraries = []
    if module.name == "alltrails":
        digest.update(repr(ALLTRAILS).encode())
        libraries = [deps / "material.jar", *(deps / jar for jar in ALLTRAILS)]
    for source in sources + stubs:
        digest.update(os.path.relpath(source, module).replace(os.sep, "/").encode())
        digest.update(sha256(source.read_bytes()).digest())
    cached = cache / f"{module.name}-{digest.hexdigest()}.mpe"
    if cached.exists():
        return name, cached.read_bytes()

    with TemporaryDirectory(dir=cache) as tmp:
        work = Path(tmp)

        def compile_java(files, target):
            folder = work / target
            classpath = os.pathsep.join(map(str, [deps / "android-36/android.jar", *libraries]))
            run(*JAVAC, *java_level,
                "-encoding", "UTF-8", "-proc:none", "-classpath", classpath, "-d", folder, *files)
            jar = folder.with_suffix(".jar")
            jar_classes(folder, jar)
            return jar

        if stubs:
            libraries.append(compile_java(stubs, "stubs"))
        data = dex(deps, compile_java(sources, "classes"), work, minimum, libraries)
        temp = work / "extension.mpe"
        temp.write_bytes(data)
        temp.replace(cached)
        print(f"Compiled {name}", flush=True)
        return name, data


def manifest(root, version, epoch):
    gradle = (root / "patches/build.gradle.kts").read_text()
    about = dict(re.findall(r'^\s*(\w+)\s*=\s*"([^"]*)"\s*$', gradle, re.M))
    catalog = (root / "gradle/libs.versions.toml").read_text()
    patcher = re.search(r'^morphe-patcher\s*=\s*"([^"]+)"', catalog, re.M)[1]
    if patcher != "2.0.0":
        raise ValueError(f"Desktop 1.19.0 does not supply Patcher {patcher}")
    fields = {
        "Manifest-Version": "1.0", "Name": about["name"], "Description": about["description"],
        "Version": version, "Timestamp": str(epoch * 1000), "Source": about["source"],
        "Author": about["author"], "Contact": about["contact"], "Website": about["website"],
        "License": about["license"], "Patcher-Version": patcher,
    }
    # The JAR manifest line limit is 72 bytes, including any continuation space.
    lines = []
    for key, value in fields.items():
        line = f"{key}: {value}".encode("utf-8")
        lines.append(line[:72])
        lines.extend(b" " + line[i:i + 71] for i in range(72, len(line), 71))
    return b"\r\n".join(lines) + b"\r\n\r\n"


def compile_patches(root, work, deps, gradle_lib):
    classes = work / "classes"
    libraries = [deps / "gson.jar", deps / "desktop119.jar"]
    sources = sorted((root / "patches/src/main/java").rglob("*.java"))
    if sources:
        run(*JAVAC, "-source", "11", "-target", "11", "-Xlint:-options", "-encoding", "UTF-8", "-proc:none",
            "-classpath", os.pathsep.join(map(str, libraries)), "-d", classes, *sources)
    print("Compiling Kotlin patches", flush=True)
    run("java", "-Xmx4g", "-cp", gradle_lib / "*", "org.jetbrains.kotlin.cli.jvm.K2JVMCompiler",
        "-no-stdlib", "-no-reflect", "-jvm-target", "11",
        "-classpath", os.pathsep.join(map(str, [*libraries, classes])), "-d", classes, root / "patches/src/main/kotlin")
    program = work / "classes.jar"
    jar_classes(classes, program)
    print("Compiling classes.dex", flush=True)
    return dex(deps, program, work, "26", libraries)


def verify(work, bundle, deps, version):
    with ZipFile(bundle) as archive:
        if archive.testzip() or len(set(archive.namelist())) != len(archive.namelist()):
            raise ValueError("Bundle has corrupt or duplicate entries")
        for name in archive.namelist():
            if name.endswith((".mpe", ".dex")):
                data = archive.read(name)
                if (not data.startswith(b"dex\n") or len(data) != int.from_bytes(data[32:36], "little")
                        or data[12:32] != sha1(data[32:], usedforsecurity=False).digest()):
                    raise ValueError(f"Corrupt DEX file in {name}")
    desktop = deps / "desktop119.jar"
    classpath = os.pathsep.join(map(str, [work / "classes", deps / "gson.jar", desktop]))
    run("java", "-cp", classpath, "util.PatchListGeneratorKt", cwd=work / "patches")
    metadata = json.loads((work / "patches-list.json").read_text())
    if not metadata["patches"] or metadata["version"] != version:
        raise ValueError("Invalid generated patch metadata")
    listing = work / "keyboard.txt"
    package = "com.samsung.android.honeyboard"
    run("java", "-jar", desktop, "list-patches", "--patches", bundle, "-f", package, "--out", listing)
    names = re.findall(r"^Name: (.+)$", listing.read_text(), re.M)
    expected = [p["name"] for p in metadata["patches"] if p["compatiblePackages"] is None
                or any(c["packageName"] == package for c in p["compatiblePackages"])]
    if "Enable non-One UI ROM support" not in names or Counter(names) != Counter(expected):
        raise ValueError("Samsung Keyboard patches missing or inconsistent with the CLI listing")
    print(f"Loaded {len(metadata['patches'])} patches, including {len(names)} for Samsung Keyboard")


def build(args, work):
    root, deps, cache = args.root.resolve(), args.deps.resolve(), args.cache.resolve()
    for path, digest in (INPUTS | ALLTRAILS).items():
        if sha256((deps / path).read_bytes()).hexdigest() != digest:
            raise ValueError(f"Unexpected checksum for {path}")
    cache.mkdir(parents=True, exist_ok=True)
    key = subprocess.check_output(["java", "--version"]) + repr(INPUTS).encode()
    java_level = ["--release", "17"]
    if subprocess.run([*JAVAC, *java_level, "-version"], capture_output=True).returncode:
        # A stripped runtime can include the compiler module without lib/ct.sym.
        print("javac --release 17 unavailable. Using Java 17 source and target against the host JDK")
        java_level = ["-source", "17", "-target", "17", "-Xlint:-options"]
    else:
        key += b"--release 17"
    modules = [path.parent for path in sorted((root / "extensions").glob("*/build.gradle.kts"))]
    with ThreadPoolExecutor(max_workers=args.jobs + 1) as pool:
        patches = pool.submit(compile_patches, root, work, deps, args.gradle_lib)
        extensions = dict(pool.map(lambda p: compile_extension(p, deps, cache, key, java_level), modules))
        patch_dex = patches.result()
    if not modules or len(extensions) != len(modules):
        raise ValueError("Missing or duplicate extension names")
    version = re.search(r"^version\s*=\s*(\S+)", (root / "gradle.properties").read_text(), re.M)[1]
    bundle = work / f"patches/build/libs/patches-{version}.mpp"
    bundle.parent.mkdir(parents=True)
    with ZipFile(bundle, "w") as archive, ZipFile(work / "classes.jar") as classes:
        write_entry(archive, "META-INF/MANIFEST.MF", manifest(root, version, args.epoch))
        for name in ("NOTICE", "LICENSE"):
            write_entry(archive, name, (root / name).read_bytes())
        for name in classes.namelist():
            write_entry(archive, name, classes.read(name))
        resources = root / "patches/src/main/resources"
        for path in sorted(resources.rglob("*")):
            if path.is_file():
                write_entry(archive, path.relative_to(resources).as_posix(), path.read_bytes())
        for name, data in extensions.items():
            write_entry(archive, name, data)
        write_entry(archive, "classes.dex", patch_dex)
    print(f"Bundled {len(extensions)} extensions")
    verify(work, bundle, deps, version)
    for artifact in [bundle, work / "patches-list.json", work / "keyboard.txt"]:
        artifact.replace(args.out / artifact.name)
    print(f"{sha256((args.out / bundle.name).read_bytes()).hexdigest()}  {args.out / bundle.name}")


def main():
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("--root", type=Path, default=Path(__file__).resolve().parents[1])
    parser.add_argument("--deps", type=Path, required=True)
    parser.add_argument("--gradle-lib", type=Path, help="Gradle 9.7.1 lib directory")
    parser.add_argument("--out", type=Path, default=Path("build/portable"))
    parser.add_argument("--cache", type=Path, default=Path("build/portable-cache"))
    parser.add_argument("--jobs", type=int, default=3, help="Concurrent extension builds")
    parser.add_argument("--epoch", type=int, default=os.getenv("SOURCE_DATE_EPOCH", "0"),
                        help="Timestamp in seconds, defaults to SOURCE_DATE_EPOCH or zero")
    args = parser.parse_args()
    if args.jobs < 1:
        parser.error("--jobs must be positive")
    if not args.gradle_lib:
        home = Path(os.getenv("GRADLE_USER_HOME", Path.home() / ".gradle"))
        args.gradle_lib = next(home.glob("wrapper/dists/gradle-9.7.1-bin/*/gradle-9.7.1/lib"), None)
        if not args.gradle_lib:
            parser.error("Run ./gradlew --version first or specify --gradle-lib")
    args.out = args.out.resolve()
    args.out.mkdir(parents=True, exist_ok=True)
    with TemporaryDirectory(dir=args.out) as temp:
        build(args, Path(temp))


if __name__ == "__main__":
    main()
