"""Small host-JVM regression cases for the framework shims. No APK or device needed."""
import os
from pathlib import Path
import subprocess
import tempfile
import unittest


ROOT = Path(__file__).resolve().parents[3]
LOG = """package android.util;
public class Log {
    public static boolean isLoggable(String tag, int level) { return false; }
    public static int d(String tag, String message) { return 0; }
}
"""
VOLUME = """package android.os.storage;
import java.io.File;
public class StorageVolume {
    public int mode;
    public File getDirectory() {
        if (mode != 0) throw new SecurityException();
        return new File("/storage/public");
    }
    public File getPathFile() {
        if (mode != 1) throw new SecurityException();
        return new File("/storage/legacy");
    }
    public String getPath() {
        if (mode != 2) throw new SecurityException();
        return "/storage/legacy-string";
    }
}
"""


class AdapterTest(unittest.TestCase):
    @unittest.skipUnless(os.environ.get("ANDROID_JAR"), "set ANDROID_JAR to the Android SDK jar")
    def test_android_adapters(self):
        sdk = Path(os.environ["ANDROID_JAR"]).resolve(strict=True)
        launcher, keyboard, files = [
            ROOT / "extensions" / name / "src/main/java"
            for name in ("samsunglauncher", "samsungkeyboard", "colorosmyfiles")
        ]
        sources = [launcher / "org/ungoogled/samsunglauncher/OneUi.java",
                   keyboard / "android/app/SemStatusBarManager.java",
                   keyboard / "org/ungoogled/samsungkeyboard/SystemAccess.java",
                   files / "org/ungoogled/colorosmyfiles/ColorOS.java",
                   files / "com/color/inner/os/storage/StorageVolumeWrapper.java",
                   files / "com/oplus/inner/os/storage/StorageVolumeWrapper.java"]
        with tempfile.TemporaryDirectory() as tmp:
            out = Path(tmp)
            (out / "Log.java").write_text(LOG)
            (out / "StorageVolume.java").write_text(VOLUME)
            cp = os.pathsep.join((tmp, str(sdk)))
            path = os.pathsep.join(map(str, (launcher, keyboard, files)))
            # Compile the actual extensions against the SDK before substituting the two platform doubles.
            subprocess.run(["javac", "--release", "17", "-cp", sdk, "-sourcepath", path,
                            "-d", out, *sources], check=True)
            subprocess.run(["javac", "--release", "17", "-cp", cp, "-d", out, out / "Log.java",
                            out / "StorageVolume.java", Path(__file__).with_name("FrameworkAdaptersCheck.java")], check=True)
            subprocess.run(["java", "-ea", "-cp", cp, "FrameworkAdaptersCheck"], check=True)
