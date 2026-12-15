"""Cross-check the Manager source and every generated patch entry without an APK."""
from collections import defaultdict
import json
from pathlib import Path
import re
import sys
from zipfile import ZipFile

ROOT = Path(__file__).resolve().parents[2]
source = json.loads((ROOT / "patches-bundle.json").read_text())
generated = Path(sys.argv[1])
catalog = json.loads((generated / "patches-list.json").read_text())
assert catalog == json.loads((ROOT / "patches-list.json").read_text()), "Regenerate patches-list.json"
version = catalog["version"]
assert version == source["version"] == re.search(r"^version\s*=\s*(\S+)", (ROOT / "gradle.properties").read_text(), re.M)[1]
name = f"patches-{version}.mpp"
assert source["download_url"] == f"https://github.com/xNicolas99/morphe-patches/releases/download/v{version}/{name}"
apps = defaultdict(dict)
for patch in catalog["patches"]:
    keys = [opt["key"] for opt in patch["options"]]
    assert len(set(keys)) == len(keys), patch["name"]
    for target in patch["compatiblePackages"] or ():
        app = apps[target["packageName"]]
        assert patch["name"] not in app, (target["packageName"], patch["name"])
        app[patch["name"]] = patch
keyboard = apps["com.samsung.android.honeyboard"]
canonical = keyboard["Enable non-One UI ROM support"]["compatiblePackages"]
assert len(canonical) == 1 and canonical[0]["apkFileType"] == "APK"
assert [t.get("minSdk") for t in canonical[0]["targets"] if t["version"] == "5.9.40.75"] == [33]
assert all(p["compatiblePackages"] == canonical for p in keyboard.values())
for patch, key in (("Local word completion", "preferSamsungBar"),
                   ("On-device keyboard microphone", "samsungNavigationMic")):
    option, = keyboard[patch]["options"]
    assert option["key"] == key and option["default"] is False and option["type"] == "kotlin.Boolean"
matrix = (ROOT / "PATCH_COMPATIBILITY.md").read_text()
for title, patch in keyboard.items():
    expected = "An" if patch["default"] else "Aus"
    assert matrix.count(f"| {title} | {expected} |") == 1, title
font, = keyboard["Galaxy emoji style"]["options"]
assert font["key"] == "galaxyEmoji" and font["title"] == "Emoji font ZIP"
assert not keyboard["Honeyboard Manager"]["options"]
for opt_in in ("Honeyboard Manager", "Galaxy emoji style", "Import Samsung language packs", "Emoji 17 picker", "Local word completion", "Local autocorrect", "Personal local dictionary",
               "On-device keyboard microphone", "Paste clipboard images", "Use bundled typing layouts", "On-device dictation for selected text",
               "Hide predictive text download prompt", "Remove internet permission", "Always incognito", "Build SBoard"):
    assert not keyboard[opt_in]["default"]
with ZipFile(generated / name) as archive:
    assert "classes.dex" in archive.namelist()
    for legal in ("LICENSE", "NOTICE"):
        assert archive.read(legal) == (ROOT / legal).read_bytes()
    assert b"Name: Nicolas Keyboard Patches" in archive.read("META-INF/MANIFEST.MF")
    assert b"Website: https://github.com/xNicolas99/morphe-patches" in archive.read("META-INF/MANIFEST.MF")
    for module in (ROOT / "extensions").glob("*/build.gradle.kts"):
        assert f"extensions/{module.parent.name}.mpe" in archive.namelist()
    for path in (ROOT / "patches/src/main/resources/samsungkeyboard/words").iterdir():
        assert archive.read(f"samsungkeyboard/words/{path.name}") == path.read_bytes()
print(f"Verified {len(catalog['patches'])} patches, {len(apps)} packages, {len(keyboard)} keyboard patches")
