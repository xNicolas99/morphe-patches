#!/usr/bin/env python3
"""Download the pinned public toolchain into a private directory. No GitHub token required."""
import argparse
from functools import lru_cache
from hashlib import sha256
from pathlib import Path
from tempfile import TemporaryDirectory
from urllib.request import urlopen
from zipfile import ZipFile

from build_portable import INPUTS, ALLTRAILS

GOOGLE = "https://dl.google.com/dl/android/maven2/"
CENTRAL = "https://repo.maven.apache.org/maven2/"
FILES = {
    "android-36/android.jar": ("https://dl.google.com/android/repository/platform-36_r02.zip",
                               "android-36/android.jar", "37607369a28c5b640b3a7998868d45898ebcb777565a0e85f9acf36f29631d2e"),
    # The platform's own list of the Android version each API arrived in, for tools/tests/api.
    "android-36/api-versions.xml": ("https://dl.google.com/android/repository/platform-36_r02.zip",
                                    "android-36/data/api-versions.xml", "37607369a28c5b640b3a7998868d45898ebcb777565a0e85f9acf36f29631d2e"),
    "material.jar": (GOOGLE + "com/google/android/material/material/1.7.0/material-1.7.0.aar",
                     "classes.jar", "56d7a54cf8c30f5d2d3510225bf48841f0ce6fbf896154fbdfee2babca6d9453"),
    "appcompat.jar": (GOOGLE + "androidx/appcompat/appcompat/1.5.0/appcompat-1.5.0.aar",
                      "classes.jar", "ee3c914528409787069d9ee903243dac0204a09f9119c4f0aa1a2aa92188acac"),
    "annotation.jar": (GOOGLE + "androidx/annotation/annotation/1.3.0/annotation-1.3.0.jar",),
    "r8.jar": (GOOGLE + "com/android/tools/r8/9.6.1/r8-9.6.1.jar",),
    "gson.jar": (CENTRAL + "com/google/code/gson/gson/2.14.0/gson-2.14.0.jar",),
    "desktop119.jar": ("https://github.com/MorpheApp/morphe-desktop/releases/download/v1.19.0/morphe-desktop-1.19.0-all.jar",),
    "aapt2": (GOOGLE + "com/android/tools/build/aapt2/9.1.0-14792394/aapt2-9.1.0-14792394-linux.jar",
              "aapt2", "e7ae17af6e4093c771243e82d66462353de87befaac206bfb43e557ac1c34440"),
}
TESTS_ONLY = {
    "aapt2": "4de20e151d0ad83923ee1f7fe463dfa3abd395abd54d5295590b77e7436dea71",
    "android-36/api-versions.xml": "923f7e6367759e127679b6b5a4156ee801100e3cc07dc1d99cb811e791e45435",
}
EXPECTED = INPUTS | ALLTRAILS | TESTS_ONLY


def check(path, digest):
    if sha256(path.read_bytes()).hexdigest() != digest:
        raise ValueError(f"Checksum mismatch for {path.name}")


@lru_cache(maxsize=1)
def read(url):
    with urlopen(url, timeout=120) as response:
        return response.read()


def fetch(directory, name):
    target = directory / name
    target.parent.mkdir(parents=True, exist_ok=True)
    if not target.exists():
        spec = FILES[name]
        with TemporaryDirectory(dir=target.parent) as tmp:
            download = Path(tmp, "download")
            download.write_bytes(read(spec[0]))
            if len(spec) == 3:
                check(download, spec[2])
                with ZipFile(download) as archive:
                    download = Path(tmp, "extracted")
                    download.write_bytes(archive.read(spec[1]))
            check(download, EXPECTED[name])
            download.replace(target)
    check(target, EXPECTED[name])
    if name == "aapt2":
        target.chmod(0o755)
    print("Verified", target, flush=True)


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("directory", type=Path)
    parser.add_argument("--linux-tests", action="store_true", help="Include AAPT2 and the API list for the tests on Linux x86-64")
    args = parser.parse_args()
    for filename in FILES:
        if filename not in TESTS_ONLY or args.linux_tests:
            fetch(args.directory, filename)
