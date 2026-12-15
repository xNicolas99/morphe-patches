"""Export an accessible German factory preload from your own Galaxy. No app data or Store downloads."""
import argparse
import io
import os
from pathlib import Path
import re
import subprocess
import sys
import zipfile

ROOTS = ("/prism/sipdb", "/product/sipdb", "/odm/sipdb", "/odm/omc/sipdb",
         "/system/omc/sipdb", "/system/T9DB")
# Honeyboard searches every SwiftKey subdirectory before falling back to the six bare roots.
SEARCH_DIRS = tuple(root + "/SwiftKey" for root in ROOTS) + ROOTS
LIMIT = 96 * 1024 * 1024
SAFE = re.compile(r"config\.xml|[A-Za-z0-9._-]{1,100}\.(?:lm|config|bin|dat|model)")


def safe(name):
    if (not SAFE.fullmatch(name) or ".." in name or "dynamic" in name.lower()
            or "learned" in name.lower()):
        raise ValueError("Unbekanntes Format oder persönliche Dateien. Kein Export.")


def validate(files):
    xml = files.get("config.xml", b"")
    if (not 2 <= len(files) <= 64 or len({n.lower() for n in files}) != len(files)
            or len(xml) > 65536 or b"<!" in xml
            or not re.search(rb"<Version>[0-9]+(?:\.[0-9]+)*</Version>", xml)
            or sum(map(len, files.values())) > LIMIT or not all(files.values())
            or not any(len(data) >= 4096 and b"\0" in data for name, data in files.items() if name != "config.xml")):
        raise ValueError("Kein vollständiges deutsches Basismodell im unterstützten Format.")
    for name in files:
        safe(name)


def factory_assets(data):
    files = {}
    remaining = LIMIT
    with zipfile.ZipFile(io.BytesIO(data)) as archive:
        for entry in archive.infolist():
            if entry.is_dir() or not entry.filename.startswith("assets/"):
                continue
            name = entry.filename[len("assets/"):]
            if name.startswith(("origin_lm/", "small_lm/")):
                continue
            safe(name)
            remaining -= entry.file_size
            if name in files or remaining < 0 or len(files) >= 64:
                raise ValueError("Mehrdeutige oder zu große Werksdatei.")
            files[name] = archive.read(entry)
    validate(files)
    return files


def read_factory(adb):
    def shell(*args):
        return subprocess.check_output([adb, "shell", *args], text=True, timeout=15).strip()

    def read(path, limit):
        # All paths are constants or individually checked file names. Never follow links outside the firmware.
        if shell("readlink", "-f", path) != path:
            raise ValueError("Abweichender Dateipfad. Kein Export.")
        size = int(shell("stat", "-c", "%s", path))
        if not 0 < size <= limit:
            raise ValueError("Leere oder zu große Datei.")
        data = subprocess.check_output([adb, "exec-out", "cat", path], timeout=120)
        if len(data) != size:
            raise ValueError("Unvollständige Übertragung.")
        return data

    if shell("getprop", "ro.product.manufacturer").lower() != "samsung":
        raise ValueError("Bitte genau ein eigenes Samsung-Gerät per ADB verbinden.")
    for root in SEARCH_DIRS:
        path = root + "/de"
        for candidate in (path, path + ".apklm"):
            if subprocess.run([adb, "shell", "test", "-r", candidate], timeout=15).returncode:
                continue
            if candidate.endswith(".apklm"):
                return factory_assets(read(candidate, LIMIT))
            if shell("readlink", "-f", path) != path:
                raise ValueError("Abweichender Ordnerpfad. Kein Export.")
            names = shell("ls", "-1A", path).splitlines()
            if not 2 <= len(names) <= 64:
                raise ValueError("Unerwartete Anzahl von Modelldateien.")
            files = {}
            remaining = LIMIT
            for name in names:
                safe(name)
                files[name] = read(path + "/" + name, remaining)
                remaining -= len(files[name])
            validate(files)
            return files
    raise ValueError("Kein lesbares Werksmodell de oder de.apklm. Heruntergeladene App-Daten bleiben privat.")


def export(files, target):
    validate(files)
    # Exclusive creation, owner-only on Unix. Do not overwrite any existing export.
    with os.fdopen(os.open(target, os.O_CREAT | os.O_EXCL | os.O_WRONLY | getattr(os, "O_BINARY", 0), 0o600), "wb") as stream:
        with zipfile.ZipFile(stream, "w") as archive:
            for name, data in sorted(files.items()):
                archive.writestr("de/" + name, data)


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--adb", default="adb", help="Pfad zu adb oder adb.exe")
    parser.add_argument("--out", default="Honeyboard-DE.zip", type=Path)
    args = parser.parse_args()
    try:
        export(read_factory(args.adb), args.out)
    except (OSError, ValueError, subprocess.SubprocessError, zipfile.BadZipFile, RuntimeError) as error:
        sys.exit(f"Export fehlgeschlagen. {error}")
    print("Privater Export gespeichert. In Morphe bei ‘Import Samsung language packs’ auswählen.")
