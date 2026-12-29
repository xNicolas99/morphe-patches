"""JVM tests of the Samsung extension logic. The Android framework is replaced only in the temporary test directory."""

import os
from pathlib import Path
import re
import subprocess
from tempfile import TemporaryDirectory
import unittest


HERE = Path(__file__).resolve().parent
ROOT = HERE.parents[2]


def extension(module, cls):
    name = "samsung" + module
    return ROOT / "extensions" / name / "src/main/java/org/ungoogled" / name / (cls + ".java")


STUBS = {
    "android.app.ActivityThread": """
        public static android.content.Context app;
        public static android.content.Context currentApplication() { return app; }
    """,
    "android.content.Context": """
        public java.io.File getFilesDir() { return new java.io.File(System.getProperty("test.storage")); }
        public android.content.res.AssetManager getAssets() { throw new AssertionError(); }
        private final android.content.pm.PackageManager pm = new android.content.pm.PackageManager();
        public android.content.pm.PackageManager getPackageManager() { return pm; }
        public String getPackageName() { return "test.app"; }
        public int checkSelfPermission(String permission) { return 0; }
    """,
    "android.content.pm.PackageManager": """
        public static final int PERMISSION_GRANTED = 0, SIGNATURE_MATCH = 0;
        public static final int SIGNATURE_NO_MATCH = -3, SIGNATURE_UNKNOWN_PACKAGE = -4;
        public int signature;
        public int checkSignatures(String app, String pkg) {
            assert "test.app".equals(app) && "test.sibling".equals(pkg);
            return signature;
        }
    """,
    "android.content.res.AssetManager": """
        public java.io.InputStream open(String name) { throw new AssertionError(); }
    """,
    "android.util.Log": """
        public static String messages = "";
        public static int i(String tag, String message) { messages += message; return 0; }
        public static int w(String tag, String message) { return i(tag, message); }
        public static int w(String tag, String message, Throwable e) { return w(tag, message + e); }
    """,
    "android.os.SystemClock": """
        public static long now;
        public static long elapsedRealtime() { return now; }
    """,
    "android.media.AudioRecord": """
        public static class Builder {
            public int source = -1;
            public boolean playback;
            public Builder setAudioSource(int selected) { source = selected; return this; }
            public Builder setAudioPlaybackCaptureConfig(AudioPlaybackCaptureConfiguration config) {
                playback = true;
                return this;
            }
        }
    """,
    "android.media.MediaRecorder": """
        public static class AudioSource { public static final int DEFAULT = 0, MIC = 1; }
    """,
    "android.media.AudioAttributes": "public static final int USAGE_MEDIA = 1, USAGE_GAME = 14, USAGE_UNKNOWN = 0;",
    "android.media.AudioPlaybackCaptureConfiguration": """
        public static class Builder {
            public Builder(android.media.projection.MediaProjection p) { assert p != null; }
            public Builder addMatchingUsage(int usage) { return this; }
            public AudioPlaybackCaptureConfiguration build() { return new AudioPlaybackCaptureConfiguration(); }
        }
    """,
    "android.media.projection.MediaProjection": "",
    "org.ungoogled.samsungcapture.Projection": """
        static android.media.projection.MediaProjection current;
        static android.media.projection.MediaProjection current() { return current; }
    """,
}


class SamsungTest(unittest.TestCase):
    @unittest.skipUnless(os.environ.get("MORPHE_JAR"), "set MORPHE_JAR to the Morphe Desktop 1.19.0 jar")
    def test_field_transformations(self):
        # The wrapper supplies the Kotlin compiler. No plugin registry or APK needed.
        jar = Path(os.environ["MORPHE_JAR"]).resolve(strict=True)
        gradle = Path(os.environ.get("GRADLE_USER_HOME", Path.home() / ".gradle"))
        properties = (ROOT / "gradle/wrapper/gradle-wrapper.properties").read_text()
        version = re.search(r"gradle-([\d.]+)-bin.zip", properties).group(1)
        dist = gradle / "wrapper/dists" / f"gradle-{version}-bin"
        lib = next(dist.glob(f"*/gradle-{version}/lib"), None)
        self.assertIsNotNone(lib, "Run ./gradlew --version to fetch the wrapper distribution")
        patches = ROOT / "patches/src/main/kotlin/org/ungoogled/patches"
        sources = [patches / "samsung" / src for src in ("OneUiMembers.kt", "FieldSetter.kt", "StringLiterals.kt")]
        sources += [patches / "shared/Instructions.kt", patches / "coloroslauncher/misc/HiddenApis.kt", HERE / "FieldChecks.kt"]
        with TemporaryDirectory() as temp:
            subprocess.run([
                "java", "-cp", str(lib / "*"), "org.jetbrains.kotlin.cli.jvm.K2JVMCompiler",
                "-no-reflect", "-no-stdlib", "-jvm-target", "17", f"-Xfriend-paths={jar}",
                "-classpath", jar, "-d", temp, *sources,
            ], check=True)
            subprocess.run([
                "java", "-cp", f"{temp}{os.pathsep}{jar}", "org.ungoogled.patches.samsung.FieldChecksKt",
            ], check=True)

    def test_extensions(self):
        with TemporaryDirectory() as temp:
            sources = [
                extension("capture", "Audio"), extension("clone", "Siblings"), HERE / "ExtensionChecks.java",
                extension("internet", "TermsGate"), extension("gallery", "ocr/Models"),
                extension("gallery", "search/SearchModel"), HERE / "NetworkChecks.java",
            ]
            for name, body in STUBS.items():
                package, _, cls = name.rpartition(".")
                path = Path(temp, cls + ".java")
                path.write_text(f"package {package}; public class {cls} {{ {body} }}")
                sources.append(path)
            subprocess.run(["java", "-m", "jdk.compiler/com.sun.tools.javac.Main", "-d", temp, *sources], check=True)
            subprocess.run(["java", "-ea", "-cp", temp, "org.ungoogled.samsungcapture.ExtensionChecks"], check=True)
            test = ["java", "-ea", "-cp", temp, f"-Dtest.storage={temp}",
                    "org.ungoogled.samsunggallery.search.NetworkChecks"]
            subprocess.run([*test, "missing"], check=True)
            agreement = Path(temp, "HelpIntroUtil.java")
            agreement.write_text("""
                package com.sec.android.app.sbrowser.help_intro.utils;
                public class HelpIntroUtil {
                    public static boolean isAgreementNeeded(android.content.Context c) {
                        String state = System.getProperty("test.agreement");
                        if ("error".equals(state)) throw new IllegalStateException();
                        return !"accepted".equals(state);
                    }
                }
            """)
            subprocess.run(["java", "-m", "jdk.compiler/com.sun.tools.javac.Main", "-cp", temp,
                            "-d", temp, agreement], check=True)
            subprocess.run([*test, "present"], check=True)

    def test_provider_logs_omit_query_data(self):
        modules = {
            "calendar": ["SecTables"],
            "email": ["SecTables", "Providers"],
            "phone": ["ProviderCalls", "Providers"],
            "messages": ["SmsProviders", "Providers"],
            "contacts": ["ProviderCalls", "Providers", "Groups"],
        }
        for module, classes in modules.items():
            for cls in classes:
                with self.subTest(module=module, cls=cls):
                    logs = re.findall(r"Log\.[vdiew]\((.*?)\);", extension(module, cls).read_text(), re.DOTALL)
                    for log in logs:
                        self.assertNotRegex(log, r"\b(uri|selection|args|values|getMessage)\b|\be\b(?!\.getClass\()")


if __name__ == "__main__":
    unittest.main()
