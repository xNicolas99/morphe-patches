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
assert version == re.search(r"^version\s*=\s*(\S+)", (ROOT / "gradle.properties").read_text(), re.M)[1]
name = f"patches-{version}.mpp"
# Keep the Manager URL on main and pin the signed download to one Git revision. The published
# version stays behind until tools/signing/publish.py has checked the new package.
assert re.fullmatch(r"https://raw\.githubusercontent\.com/xNicolas99/morphe-patches/[0-9a-f]{40}/" +
                    re.escape(f"patches-{source['version']}.mpp"), source["download_url"])
assert source["page_url"] == "https://github.com/xNicolas99/morphe-patches/tree/main"
assert source["public_key"]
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
targets = canonical[0]["targets"]
assert [t["version"] for t in targets] == [
    "5.9.40.75", "5.9.40.48", "5.9.40.12", "5.9.40.11",
    "5.9.40.6", "5.9.30.97", "5.9.30.95", "5.9.30.90",
]
assert targets[0]["minSdk"] == 33 and all(t["versionCodes"] is None for t in targets)
build_specific = {"Galaxy emoji style", "Import Samsung language packs", "Honeyboard Manager", "Kosmic Shimmer"}
assert build_specific <= keyboard.keys()
codes = {abi: 594075400 for abi in ("ARM64_V8A", "ARMEABI_V7A", "X86_64", "X86")}
locked = [dict(canonical[0], targets=[dict(targets[0], versionCodes=codes)])]
for title, patch in keyboard.items():
    assert patch["compatiblePackages"] == (locked if title in build_specific else canonical), title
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
assert {o["key"]: o["default"] for o in keyboard["Kosmic Shimmer"]["options"]} == {
    "kosmicDesign": 1, "kosmicLight": 1, "kosmicMode": 1, "kosmicDuration": 140,
}
for opt_in in ("Kosmic Shimmer", "Honeyboard Manager", "Galaxy emoji style", "Import Samsung language packs", "Emoji 17 picker", "Local word completion", "Local autocorrect", "Personal local dictionary",
               "On-device keyboard microphone", "Paste clipboard images", "Use bundled typing layouts", "On-device dictation for selected text",
               "Hide predictive text download prompt", "Remove internet permission", "Always incognito", "Build SBoard"):
    assert not keyboard[opt_in]["default"]
# Keep diagnostic codes in the exception text even when the manager elides the parent patch.
checks = ROOT / "patches/src/main/kotlin/org/ungoogled/patches/samsungkeyboard"
codes = set()
for file in checks.rglob("*.kt"):
    content = file.read_text()
    for message in re.findall(r'throw PatchException\(\s*"([^"]+)', content):
        assert message.startswith("[HB-") or (
            file.name == "GermanModelFiles.kt" and message.startswith("$reason ")
        ), (file, message)
    for code in re.findall(r'\[(HB-[A-Z]{2}-[0-9]{3})\]', content):
        assert code not in codes, (file, code)
        codes.add(code)
    if file.name == "GermanModelFiles.kt":
        assert not re.search(r'(?<!fun )checkModel\((?!"\[HB-ZP-\d{3}\])', content)
    if file.name == "KosmicShimmerPatch.kt":
        codes.update("HB-KS-" + c for c in re.findall(r'(?:checked|fail|unlock)\("([0-9]{3})"', content))
assert {f"HB-KS-{i:03d}" for i in range(92, 96)} <= codes
assert {"HB-KS-070", "HB-KS-071", "HB-KS-072"} <= codes
assert {f"HB-KS-{i:03d}" for i in range(80, 87)} <= codes
assert {"HB-KS-061", "HB-KS-062", "HB-KS-063", "HB-KS-064"} <= codes
assert {"HB-KS-002", "HB-KS-003", "HB-KS-022", "HB-LP-002", "HB-EM-006", "HB-UI-002"} <= codes
print(f"Verified {len(codes)} Honeyboard diagnostic codes")
with ZipFile(generated / name) as archive:
    assert "classes.dex" in archive.namelist()
    for legal in ("LICENSE", "NOTICE"):
        assert archive.read(legal) == (ROOT / legal).read_bytes()
    assert b"Name: Nicolas Patches" in archive.read("META-INF/MANIFEST.MF").splitlines()
    assert b"Website: https://github.com/xNicolas99/morphe-patches" in archive.read("META-INF/MANIFEST.MF")
    for module in (ROOT / "extensions").glob("*/build.gradle.kts"):
        assert f"extensions/{module.parent.name}.mpe" in archive.namelist()
    # Check what Manager actually installs. A stale cached extension can pass source-only tests.
    dex = archive.read("extensions/samsungkeyboard.mpe")
    for marker in (b"Lorg/ungoogled/samsungkeyboard/ClipBridge;", b"RichcontentProvider/clipboard",
                   b"clip_uri", b"android.permission.READ_MEDIA_IMAGES",
                   b"bee_item_layout", b"bee_image_view_frame", b"bee_item_icon"):
        assert marker in dex, f"Native image clipboard missing from the built keyboard: {marker!r}"
    assert b"Lorg/ungoogled/samsungkeyboard/ClipPrivatePaste;" in dex, "Missing temporary paste action"
    assert b"appliedEnd" not in dex, "Obsolete clipboard side slot in the built keyboard"
    for label in (b"Screenshots zulassen", b"Allow screenshots",
                  b"Bildverlauf und Einstellungen", b"Image history and settings"):
        assert label not in dex, f"Obsolete clipboard control shipped in the keyboard: {label!r}"
    for guide in ("README.md", "HONEYBOARD_ERRORS.md", "PATCH_COMPATIBILITY.md", "TESTING.md"):
        contents = (ROOT / guide).read_text(encoding="utf-8")
        for action in ("Screenshots zulassen", "Uhrsymbol → Einstellungen"):
            assert action not in contents, f"Obsolete clipboard instruction in {guide}: {action}"
    scenes = list((ROOT / "patches/src/main/resources/samsungkeyboard/kosmic").glob("*.webp"))
    assert len(scenes) == 19
    for path in scenes:
        assert archive.read(f"samsungkeyboard/kosmic/{path.name}") == path.read_bytes()
    for path in (ROOT / "patches/src/main/resources/samsungkeyboard/words").iterdir():
        assert archive.read(f"samsungkeyboard/words/{path.name}") == path.read_bytes()
print(f"Verified {len(catalog['patches'])} patches, {len(apps)} packages, {len(keyboard)} keyboard patches")
