"""Patch a generated, non-installation IME fixture with Morphe Desktop. No Samsung APK is distributed or read."""
import argparse
import os
from pathlib import Path
import subprocess
from tempfile import TemporaryDirectory
from zipfile import ZipFile

PKG = "com.samsung.android.honeyboard"
SERVICE = PKG + ".service.HoneyBoardService"
LOCAL = "Local word completion"
VOICE = "On-device dictation for selected text"
MIC = "On-device keyboard microphone"
IMAGE = "Paste clipboard images"
CORRECT = "Local autocorrect"
PERSONAL = "Personal local dictionary"
OFFLINE = "Remove internet permission"
RENAME = "Change package name"
SBOARD = "Build SBoard"
LAYOUT = "Use bundled typing layouts"
PROMPT = "Hide predictive text download prompt"
EMOJI = "Emoji 17 picker"


def command(*args, expected=True):
    process = subprocess.run(args, text=True, stdout=subprocess.PIPE, stderr=subprocess.STDOUT)
    if (process.returncode == 0) != expected:
        raise RuntimeError(process.stdout[-5000:])
    return process.stdout


def fixture(work, deps, early_flag=False, emoji=None, build=1, trusted=False):
    # Synthetic resources and method shapes for the package-name and system-access checks.
    resources = work / "res"
    values = resources / "values"
    values.mkdir(parents=True)
    (values / "dimens.xml").write_text('<resources><dimen name="test_height">12dp</dimen></resources>')
    (values / "strings.xml").write_text('<resources><string name="app_name">Test keyboard</string></resources>')
    (values / "colors.xml").write_text('<resources><color name="test_color">#123456</color></resources>')
    # Include the drawable resource type found in an actual keyboard.
    (resources / "drawable").mkdir()
    (resources / "drawable/fixture.xml").write_text(
        '<shape xmlns:android="http://schemas.android.com/apk/res/android" android:shape="rectangle"/>')
    icons = resources / "mipmap-anydpi-v26"
    icons.mkdir()
    for icon in ("app_icon", "ic_launcher_round"):
        (icons / (icon + ".xml")).write_text('''<adaptive-icon xmlns:android="http://schemas.android.com/apk/res/android">
            <background android:drawable="@color/test_color"/><foreground android:drawable="@color/test_color"/>
            </adaptive-icon>''')
    permissions = "".join(f'<permission android:name="{PKG}.permission.TEST{i}"/>' for i in range(11))
    authorities = ";".join(f"{PKG}.provider.t{i}" for i in range(17))
    manifest = work / "AndroidManifest.xml"
    manifest.write_text(f'''<manifest xmlns:android="http://schemas.android.com/apk/res/android"
        package="{PKG}" android:versionCode="{build}" android:versionName="5.9.40.75">
        <uses-sdk android:minSdkVersion="33" android:targetSdkVersion="36"/>
        <uses-permission android:name="android.permission.INTERNET"/>
        <uses-permission-sdk-23 android:name="android.permission.INTERNET"/>{permissions}
        <application android:label="@string/app_name" android:icon="@mipmap/app_icon" android:roundIcon="@mipmap/ic_launcher_round">
            <service android:name="{SERVICE}" android:exported="false"/>
            <receiver android:name=".TestReceiver" android:exported="false"/>
            <provider android:name="test.Only" android:exported="false" android:authorities="{authorities}"/>
        </application></manifest>''')
    aapt, sdk = deps / "aapt2", deps / "android-36/android.jar"
    apk = work / "test.apk"
    command(aapt, "compile", "--dir", resources, "-o", work / "res.zip")
    command(aapt, "link", "-I", sdk, "-o", apk, "--manifest", manifest, work / "res.zip")
    language = work / "Language.java"
    language.write_text(f"""package {PKG}.base.languagepack.language;
        public class Language {{ public int getId() {{return 1;}} }}
    """)
    row = work / "Row.java"
    row.write_text(f"""package {PKG}.service;
        public class Row {{
            final boolean downloaded, preloaded, checked;
            Row({PKG}.base.languagepack.language.Language l, boolean first, boolean flag, boolean last) {{
                downloaded = first;
                preloaded = flag;
                checked = last;
            }}
            public String toString() {{
                {"boolean cached = preloaded;" if early_flag else ""}
                StringBuilder b = new StringBuilder("LanguageDownloadItem(language=");
                b.append(downloaded);
                b.append(this.hashCode());
                b.append(", isPreloaded=");
                return b.append({"cached" if early_flag else "preloaded"}).append(", isChecked=").append(checked).toString();
            }}
            public String waiting(android.content.SharedPreferences prefs, int which) {{
                String key = "NEED_TO_DOWNLOAD_SELECTED_LANGUAGES";
                if (which == 0) return prefs.getString(key, "a");
                if (which == 1) return prefs.getString(key, "b");
                return prefs.getString(key, "c");
            }}
        }}
    """)
    java = work / "HoneyBoardService.java"
    java.write_text(f'''package {PKG}.service;
        public class HoneyBoardService extends android.inputmethodservice.InputMethodService {{
            public String authority() {{return "{PKG}.provider.t0";}}
            public void onFinishInput() {{ super.onFinishInput(); }}
            public void field(java.lang.reflect.Field f) throws Exception {{ f.set(this, "inputFeatures"); }}
            public void calls() {{ {"android.os.Build.getSerial();" * 300} }}
        }}''')
    sources = [java, row, language]
    if emoji:
        # A renamed selector with two versions and a decoy with identical literals.
        # Only the ambiguous case references both getters from both kinds of callers.
        tables = work / "Tables.java"
        categories = "\n".join(
            f'java.util.List<String> group{i}() {{return java.util.Arrays.asList("EMOJI_16_0", "EMOJI_17_0");}}'
            for i in range(8))
        tables.write_text(f'''package fixture;
            class Selector {{
                static volatile boolean old;
                static String version() {{ return old ? "EMOJI_16_0" : "EMOJI_17_0"; }}
                static String decoy() {{ return old ? "EMOJI_16_0" : "EMOJI_17_0"; }}
            }}
            class Tables {{
                String chosen;
                Tables() {{
                    chosen = Selector.version();
                    {"Selector.decoy();" if emoji == "ambiguous" else ""}
                }}
                {categories}
            }}
            class SkinTones {{
                static String[] labels = {{Selector.version(), Selector.decoy(), "EMOJI_17_0", "EMOJI_16_0"}};
            }}''')
        sources.append(tables)
    classpath = str(sdk)
    if trusted:
        # The shape of Samsung's provider check after Enable non-One UI ROM support. The stub is not packaged.
        stub = work / "stub.jar"
        with TemporaryDirectory() as folder:
            source = Path(folder, "LocalClipboard.java")
            source.write_text("""package org.ungoogled.samsungkeyboard; public class LocalClipboard {
                public static boolean isSelf(android.content.Context c, String s) { return false; } }""")
            command("java", "-m", "jdk.compiler/com.sun.tools.javac.Main", "-classpath", sdk, "-d", folder, source)
            with ZipFile(stub, "w") as z:
                z.write(Path(folder, "org/ungoogled/samsungkeyboard/LocalClipboard.class"),
                        "org/ungoogled/samsungkeyboard/LocalClipboard.class")
        classpath += os.pathsep + str(stub)
        check = work / "Check.java"
        check.write_text("""package fixture; class Check { static boolean signed(android.content.Context c, String caller) {
            return org.ungoogled.samsungkeyboard.LocalClipboard.isSelf(c, caller); } }""")
        sources.append(check)
    command("java", "-m", "jdk.compiler/com.sun.tools.javac.Main", "-classpath", classpath, "-d", work, *sources)
    command("java", "-cp", deps / "r8.jar", "com.android.tools.r8.D8", "--min-api", "33", "--lib", sdk,
            "--output", work, *sorted(work.rglob("*.class")))
    with ZipFile(apk, "a") as z:
        z.write(work / "classes.dex", "classes.dex")
    return apk


def run(deps, bundle):
    with TemporaryDirectory() as temp:
        work = Path(temp)
        apk = fixture(work, deps)
        runtime = deps / "desktop119.jar"
        command("java", "-m", "jdk.compiler/com.sun.tools.javac.Main", "-classpath", runtime,
                "-d", work, Path(__file__).with_name("KeyboardHooks.java"))
        for i, (package, patches) in enumerate([
            (PKG, [LOCAL]),
            (PKG, [VOICE, OFFLINE]),
            (PKG, [CORRECT, PERSONAL]),
            (PKG, [MIC]),
            (PKG, [IMAGE, OFFLINE]),
            (PKG, [LOCAL, CORRECT, PERSONAL, MIC, IMAGE, VOICE, OFFLINE]),
            (PKG, [PROMPT, LAYOUT, LOCAL, OFFLINE]),
            ("org.ungoogled.honeyboard", [RENAME, LOCAL, VOICE]),
            ("org.ungoogled.sboard", [SBOARD, RENAME, "Change app name", LOCAL, VOICE, MIC, IMAGE, CORRECT, PERSONAL, OFFLINE]),
        ]):
            output = work / f"result-{i}.apk"
            command("java", "-jar", deps / "desktop119.jar", "patch", "--unsigned", "--exclusive",
                    "-p", bundle, *(f"--enable={name}" for name in patches), "-o", output, apk)
            manifest = command(deps / "aapt2", "dump", "xmltree", output, "--file", "AndroidManifest.xml")
            assert f'package="{package}"' in manifest, manifest[:600]
            assert (package + ".provider.t0") in manifest
            assert ((package + ".hb.clipimages") in manifest) == (IMAGE in patches)
            assert ("org.ungoogled.samsungkeyboard.ClipPicker" in manifest) == (IMAGE in patches)
            assert "android.permission.READ_MEDIA_IMAGES" not in manifest
            assert "android.permission.MANAGE_EXTERNAL_STORAGE" not in manifest
            assert ("org.ungoogled.samsungkeyboard.ClipProvider" in manifest) == (IMAGE in patches)
            if package != PKG:
                assert (PKG + ".TestReceiver") in manifest
            assert ("android.permission.INTERNET" in manifest) == (OFFLINE not in patches)
            audio = VOICE in patches or MIC in patches
            typing = LOCAL in patches or CORRECT in patches or PERSONAL in patches
            assert sum("android.permission.RECORD_AUDIO" in line for line in manifest.splitlines()) == int(audio), manifest[:1400]
            assert sum("android.speech.RecognitionService" in line for line in manifest.splitlines()) == int(audio), manifest[:1400]
            assert ("android.intent.action.PROCESS_TEXT" in manifest) == (VOICE in patches)
            with ZipFile(output) as z:
                assert not z.testzip()
                for file in ("de.txt", "en.txt", "context.txt", "LICENSE", "NOTICE.txt", "SCOWL.txt", "GPL-3.txt"):
                    assert (f"assets/local_words/{file}" in z.namelist()) == typing
                dex = b"".join(z.read(f) for f in z.namelist() if f.endswith(".dex"))
                assert (package + ".provider.t0").encode() in dex
                assert (b"onUpdateSelection" in dex) == (typing or MIC in patches or IMAGE in patches)
            flags = {"useWords": typing, "useMic": MIC in patches, "useImages": IMAGE in patches,
                     "usePersonal": PERSONAL in patches, "useAuto": CORRECT in patches}
            command("java", "-cp", os.pathsep.join(map(str, (runtime, work))), "KeyboardHooks", output,
                    *(name for name, enabled in flags.items() if enabled), *(["layout"] if LAYOUT in patches else []))
            print("Synthetic APK passed", package, patches)

        output = work / "trusted.apk"
        command("java", "-jar", runtime, "patch", "--unsigned", "--exclusive", "-p", bundle,
                "--enable=" + IMAGE, "-o", output, fixture(work / "trusted", deps, trusted=True))
        command("java", "-cp", os.pathsep.join(map(str, (runtime, work))), "KeyboardHooks", output, "useImages", "trusted")
        print("Clipboard provider trust recognized")

        # 594075400 reads several boolean fields before their labels. The following field is a decoy.
        early = fixture(work / "early", deps, early_flag=True)
        output = work / "early.apk"
        command("java", "-jar", runtime, "patch", "--unsigned", "--exclusive", "-p", bundle,
                "--enable=" + LAYOUT, "-o", output, early)
        command("java", "-cp", os.pathsep.join(map(str, (runtime, work))), "KeyboardHooks", output, "layout")
        print("Early-read language flag passed")

        for case in ("renamed", "ambiguous", "missing"):
            source = apk if case == "missing" else fixture(work / case, deps, emoji=case)
            output = work / f"emoji-{case}.apk"
            log = command("java", "-jar", runtime, "patch", "--unsigned", "--exclusive", "-p", bundle,
                          "--enable=" + EMOJI, "--enable=" + LOCAL, "-o", output, source)
            status = "Emoji 17 enabled" if case == "renamed" else "Emoji 17 skipped"
            assert status in log, log[-3000:]
            command("java", "-cp", os.pathsep.join(map(str, (runtime, work))), "KeyboardHooks",
                    output, "useWords", "emoji-" + case)
            print("Emoji selector passed", case)

        # Same version name, different code. Identify the selected build before reading the ZIP.
        bogus = work / "not-a-model.zip"
        bogus.write_bytes(b"not a zip")
        failure = command("java", "-jar", runtime, "patch", "--unsigned", "--exclusive", "-p", bundle,
                          "--enable=Import Samsung language packs", "-O=germanModel=" + str(bogus),
                          "-o", work / "unsupported-model.apk", apk, expected=False)
        assert "[HB-LP-002] Selected APK build 1." in failure and "134890556" in failure, failure[-3600:]
        assert not (work / "unsupported-model.apk").exists()
        print("Wrong build identified before opening the language archive")

        thin = fixture(work / "thin", deps, build=594075400)
        for code, source in (("HB-KS-002", apk), ("HB-KS-022", thin)):
            dest = work / (code + ".apk")
            failure = command("java", "-jar", runtime, "patch", "--unsigned", "--exclusive", "-p", bundle,
                              "--enable=Kosmic Shimmer", "-o", dest, source, expected=False)
            assert "[" + code + "]" in failure and not dest.exists(), failure[-3200:]
            print("Kosmic Shimmer rejected invalid input with", code)

        # No Samsung SPRs or One UI libraries in this test fixture. It must not pass as a supported ROM build.
        failure = command("java", "-jar", deps / "desktop119.jar", "patch", "--unsigned", "--exclusive",
                          "-p", bundle, "--enable=Enable non-One UI ROM support",
                          "-o", work / "unsupported.apk", apk, expected=False)
        assert "[HB-UI-002]" in failure and "SPR" in failure, failure[-5200:]
        print("Incomplete fixture rejected by the non-One UI patch")


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("deps", type=Path)
    parser.add_argument("bundle", type=Path)
    args = parser.parse_args()
    run(args.deps.resolve(), args.bundle.resolve())
