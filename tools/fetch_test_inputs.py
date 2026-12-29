#!/usr/bin/env python3
"""Download the pinned JUnit and Robolectric jars for the offline Android tests. No GitHub token required.

Creates deps/ (test libraries) and platform/ (Android 13 and 15) below the given directory, about 540 MB.
"""
import argparse
from concurrent.futures import ThreadPoolExecutor
from hashlib import sha256
from pathlib import Path
from tempfile import TemporaryDirectory
from urllib.error import HTTPError
from urllib.request import urlopen
from zipfile import ZipFile

from fetch_build_inputs import CENTRAL, GOOGLE

# Google's copy of Maven Central, for when Central limits a shared address. Checksums apply either way.
MIRROR = "https://maven-central.storage-download.googleapis.com/maven2/"

# Target, Maven coordinates (classes.jar inside an AAR) and SHA-256 of the target file.
FILES = [
    ("deps/annotations-4.14.1.jar", "org.robolectric:annotations:4.14.1",
     "463a5ad1386c31010bc9af00bfe19a1b758d8c2dedd8c19e5c75d29ab8abb9ba"),
    ("deps/asm-9.7.1.jar", "org.ow2.asm:asm:9.7.1",
     "8cadd43ac5eb6d09de05faecca38b917a040bb9139c7edeb4cc81c740b713281"),
    ("deps/asm-analysis-9.7.1.jar", "org.ow2.asm:asm-analysis:9.7.1",
     "85b29371884ba31bb76edf22323c2c24e172c3267a67152eba3d1ccc2e041ef2"),
    ("deps/asm-commons-9.7.1.jar", "org.ow2.asm:asm-commons:9.7.1",
     "9a579b54d292ad9be171d4313fd4739c635592c2b5ac3a459bbd1049cddec6a0"),
    ("deps/asm-tree-9.7.1.jar", "org.ow2.asm:asm-tree:9.7.1",
     "9929881f59eb6b840e86d54570c77b59ce721d104e6dfd7a40978991c2d3b41f"),
    ("deps/asm-util-9.7.1.jar", "org.ow2.asm:asm-util:9.7.1",
     "f885be71b5c90556f5f1ad1c4f9276b29b96057c497d46666fe4ddbec3cb43c6"),
    ("deps/auto-value-annotations-1.11.0.jar", "com.google.auto.value:auto-value-annotations:1.11.0",
     "5a055ce4255333b3346e1a8703da5bf8ff049532286fdcd31712d624abe111dd"),
    ("deps/bcprov-jdk18on-1.78.1.jar", "org.bouncycastle:bcprov-jdk18on:1.78.1",
     "add5915e6acfc6ab5836e1fd8a5e21c6488536a8c1f21f386eeb3bf280b702d7"),
    ("deps/checker-qual-3.43.0.jar", "org.checkerframework:checker-qual:3.43.0",
     "3fbc2e98f05854c3df16df9abaa955b91b15b3ecac33623208ed6424640ef0f6"),
    ("deps/conscrypt-openjdk-uber-2.5.2.jar", "org.conscrypt:conscrypt-openjdk-uber:2.5.2",
     "eaf537d98e033d0f0451cd1b8cc74e02d7b55ec882da63c88060d806ba89c348"),
    ("deps/error_prone_annotation-2.34.0.jar", "com.google.errorprone:error_prone_annotation:2.34.0",
     "99f8b53c75a50617d4f9bf45512eda82e7d8e9eb377471d822d3d4c4e034c510"),
    ("deps/error_prone_annotations-2.28.0.jar", "com.google.errorprone:error_prone_annotations:2.28.0",
     "f3fc8a3a0a4020706a373b00e7f57c2512dd26d1f83d28c7d38768f8682b231e"),
    ("deps/espresso-core-3.6.1.jar", "androidx.test.espresso:espresso-core:3.6.1@aar",
     "3f8fea158b7973d4d0095805ab967e47d95fc725e5930bf96d245cb2be2a88bc"),
    ("deps/espresso-idling-resource-3.6.1.jar", "androidx.test.espresso:espresso-idling-resource:3.6.1@aar",
     "fd8686b8b35f21486512971c690996ca8540773407d64ed7fd543cc6a8d74d83"),
    ("deps/failureaccess-1.0.2.jar", "com.google.guava:failureaccess:1.0.2",
     "8a8f81cf9b359e3f6dfa691a1e776985c061ef2f223c9b2c80753e1b458e8064"),
    ("deps/guava-33.3.1-jre.jar", "com.google.guava:guava:33.3.1-jre",
     "4bf0e2c5af8e4525c96e8fde17a4f7307f97f8478f11c4c8e35a0e3298ae4e90"),
    ("deps/hamcrest-core-1.3.jar", "org.hamcrest:hamcrest-core:1.3",
     "66fdef91e9739348df7a096aa384a5685f4e875584cce89386a7a47251c4d8e9"),
    ("deps/icu4j-75.1.jar", "com.ibm.icu:icu4j:75.1",
     "543e43a91d1499e331c711a756f833d6fb8cc019f9c9913c0bdf4d53009932d5"),
    ("deps/j2objc-annotations-3.0.0.jar", "com.google.j2objc:j2objc-annotations:3.0.0",
     "88241573467ddca44ffd4d74aa04c2bbfd11bf7c17e0c342c94c9de7a70a7c64"),
    ("deps/javax.annotation-api-1.3.2.jar", "javax.annotation:javax.annotation-api:1.3.2",
     "e04ba5195bcd555dc95650f7cc614d151e4bcd52d29a10b8aa2197f3ab89ab9b"),
    ("deps/javax.inject-1.jar", "javax.inject:javax.inject:1",
     "91c77044a50c481636c32d916fd89c9118a72195390452c81065080f957de7ff"),
    ("deps/jsr305-3.0.2.jar", "com.google.code.findbugs:jsr305:3.0.2",
     "766ad2a0783f2687962c8ad74ceecc38a28b9f72a2d085ee438b7813e928d0c7"),
    ("deps/junit-4.13.2.jar", "junit:junit:4.13.2",
     "8e495b634469d64fb8acfa3495a065cbacc8a0fff55ce1e31007be4c16dc57d3"),
    ("deps/junit-4.14.1.jar", "org.robolectric:junit:4.14.1",
     "2cee817aadce3552706b09450ad1ea7ff5981924072d2adfe40ddad57d5fa123"),
    ("deps/listenablefuture-9999.0-empty-to-avoid-conflict-with-guava.jar", "com.google.guava:listenablefuture:9999.0-empty-to-avoid-conflict-with-guava",
     "b372a037d4230aa57fbeffdef30fd6123f9c0c2db85d0aced00c91b974f33f99"),
    ("deps/monitor-1.7.2.jar", "androidx.test:monitor:1.7.2@aar",
     "d10797c3b5386a352f1601bc100cb3872d3841eda06a6216c7a5502479119206"),
    ("deps/nativeruntime-4.14.1.jar", "org.robolectric:nativeruntime:4.14.1",
     "c07b66d315aec3272a7c64aa5f154b4194be2cc6030a733d16f2ee87330232a8"),
    ("deps/nativeruntime-dist-compat-1.0.16.jar", "org.robolectric:nativeruntime-dist-compat:1.0.16",
     "2f4e879b00eed634d0e43353ecff80db4d5ce24b3b213d1e6053cb21b0ced10f"),
    ("deps/pluginapi-4.14.1.jar", "org.robolectric:pluginapi:4.14.1",
     "ad8b74238d59bce6631e29190c105dd0c4701e836a2631060678407f621c7b7a"),
    ("deps/plugins-maven-dependency-resolver-4.14.1.jar", "org.robolectric:plugins-maven-dependency-resolver:4.14.1",
     "6c8dbc979db0780755e712acab9eeb9396811b2d4dc31a92a5b259f9876205ec"),
    ("deps/resources-4.14.1.jar", "org.robolectric:resources:4.14.1",
     "54eb274a47dec9e74cc9b45b9e4335bb5d83857c63b2a49dd8d1993e6321f2c5"),
    ("deps/robolectric-4.14.1.jar", "org.robolectric:robolectric:4.14.1",
     "e0a73d45bceb94a5a0352b66e2120ad4a4b222fe406079130893b6c79d4441d1"),
    ("deps/sandbox-4.14.1.jar", "org.robolectric:sandbox:4.14.1",
     "de361f3de8c08d4488cf156683830f2bd43db1da85a5b136ad6d065b868d3bab"),
    ("deps/shadowapi-4.14.1.jar", "org.robolectric:shadowapi:4.14.1",
     "fd158863cee488475206ba1d23ff4c7d29be412eccd21b12d9416b0030aa582d"),
    ("deps/shadows-framework-4.14.1.jar", "org.robolectric:shadows-framework:4.14.1",
     "f3cf7785eecf9b2e80fbb4caac4c42f63eeea3506e289581c04696a56a494622"),
    ("deps/snakeyaml-2.3.jar", "org.yaml:snakeyaml:2.3",
     "63a76fe66b652360bd4c2c107e6f0258daa7d4bb492008ba8c26fcd230ff9146"),
    ("deps/sqlite4java-1.0.392.jar", "com.almworks.sqlite4java:sqlite4java:1.0.392",
     "243a64470fda0e86a6fddeb0af4c7aa9426ce84e68cbfe18d75ee5da4b7e0b92"),
    ("deps/test-parameter-injector-1.18.jar", "com.google.testparameterinjector:test-parameter-injector:1.18",
     "e5a7c649c54c412049908247ca5e25fe6921d746849c6017a84dc6044237a4b4"),
    ("deps/utils-4.14.1.jar", "org.robolectric:utils:4.14.1",
     "6884eec32c9c9b23d74250e30a5ba9c5ece48784f808feba98f119b215ab59d8"),
    ("deps/utils-reflector-4.14.1.jar", "org.robolectric:utils-reflector:4.14.1",
     "eb8f52cdc24f59ae4cf13369c5bf990354c19c386e3e8f9f5d5cee04d836557b"),
    ("platform/android-all-13-robolectric-9030017.jar", "org.robolectric:android-all:13-robolectric-9030017",
     "6e67dca81d30295e31ee6a28cfb601b6b66aaeaee51a92386ed099a64cea5996"),
    ("platform/android-all-15-robolectric-12650502.jar", "org.robolectric:android-all:15-robolectric-12650502",
     "6c0670454f6fcee9f1b17aa393e81d71bf26e7e6ae7c5777ed3924b062191d5b"),
]


def url(coordinates):
    name, _, kind = coordinates.partition("@")
    group, artifact, version = name.split(":")
    base = GOOGLE if group.startswith("androidx.") else CENTRAL
    return f"{base}{group.replace('.', '/')}/{artifact}/{version}/{artifact}-{version}.{kind or 'jar'}"


def connect(address):
    try:
        return urlopen(address, timeout=120)
    except HTTPError as error:
        if error.code != 429 or not address.startswith(CENTRAL):
            raise
        return urlopen(MIRROR + address[len(CENTRAL):], timeout=120)


def digest(path):
    value = sha256()
    with path.open("rb") as source:
        while block := source.read(1 << 20):
            value.update(block)
    return value.hexdigest()


def fetch(directory, name, coordinates, expected):
    target = directory / name
    target.parent.mkdir(parents=True, exist_ok=True)
    if not target.exists():
        with TemporaryDirectory(dir=target.parent) as tmp:
            download = Path(tmp, "download")
            with connect(url(coordinates)) as response, download.open("wb") as out:
                while block := response.read(1 << 20):
                    out.write(block)
            if coordinates.endswith("@aar"):
                with ZipFile(download) as archive:
                    download = Path(tmp, "classes")
                    download.write_bytes(archive.read("classes.jar"))
            if digest(download) != expected:
                raise ValueError(f"Checksum mismatch for {name}")
            download.replace(target)
    elif digest(target) != expected:
        raise ValueError(f"Checksum mismatch for {name}")


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("directory", type=Path)
    args = parser.parse_args()
    with ThreadPoolExecutor(max_workers=4) as pool:
        for _ in pool.map(lambda item: fetch(args.directory, *item), FILES):
            pass
    print(f"Verified {len(FILES)} files in {args.directory}")
