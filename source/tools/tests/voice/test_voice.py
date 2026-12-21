"""Offline checks. Set ANDROID_JAR and MORPHE_JAR (desktop CLI) for the SDK and synthetic DEX tests."""

import os
from pathlib import Path
import re
import subprocess
from tempfile import TemporaryDirectory
import unittest

HERE = Path(__file__).resolve().parent
ROOT = HERE.parents[2]
BASE = ROOT / "patches/src/main/kotlin/org/ungoogled/patches"
BOARD = BASE / "samsungkeyboard/sboard"
CACHE = Path(os.getenv("GRADLE_USER_HOME", Path.home() / ".gradle"))
PROPERTIES = (ROOT / "gradle/wrapper/gradle-wrapper.properties").read_text()
VERSION = re.search(r"gradle-([\d.]+)-bin.zip", PROPERTIES).group(1)
LIB = next(CACHE.glob(f"wrapper/dists/gradle-{VERSION}-bin/*/gradle-{VERSION}/lib"), None)
SDK = Path(os.getenv("ANDROID_JAR", os.getenv("ANDROID_HOME", "") + "/platforms/android-36/android.jar"))
MORPHE = os.getenv("MORPHE_JAR")


class VoiceChecks(unittest.TestCase):
    @unittest.skipUnless(SDK.is_file(), "requires Android SDK")
    def test_activity_compiles(self):
        activity = ROOT / "extensions/samsungkeyboard/src/main/java/org/ungoogled/samsungkeyboard/VoiceActivity.java"
        with TemporaryDirectory() as temp:
            subprocess.run(["java", "-m", "jdk.compiler/com.sun.tools.javac.Main", "-classpath", SDK,
                            "-d", temp, activity], check=True)

    @unittest.skipUnless(LIB, "requires the cached Gradle wrapper")
    def test_patches(self):
        with TemporaryDirectory() as temp:
            sources = [BOARD / "VoiceManifest.kt", HERE / "VoiceManifestChecks.kt"]
            classpath = [str(next(LIB.glob("kotlin-stdlib-*.jar")))]
            mains = ["VoiceManifestChecksKt"]
            if MORPHE:
                classpath.append(MORPHE)
                sources.extend([BOARD / "VoiceInputPatch.kt", BOARD / "VoiceDictationPatch.kt",
                                BOARD / "SBoardHelpers.kt", BOARD / "SBoardSelection.kt",
                                BASE / "samsungkeyboard/SamsungKeyboardConstants.kt",
                                BASE / "samsungkeyboard/misc/SystemAccessPatch.kt",
                                BASE / "shared/Instructions.kt", HERE / "VoiceInputChecks.kt"])
                mains.append("VoiceInputChecksKt")
            else:
                print("MORPHE_JAR unset, skipping DEX checks")
            subprocess.run(["java", "-cp", LIB / "*", "org.jetbrains.kotlin.cli.jvm.K2JVMCompiler",
                            "-no-stdlib", "-no-reflect", "-jvm-target", "17", "-classpath",
                            os.pathsep.join(classpath), "-d", temp, *sources], check=True)
            for main in mains:
                subprocess.run(["java", "-cp", os.pathsep.join([temp, *classpath]),
                                "org.ungoogled.patches.samsungkeyboard.sboard." + main], check=True)


if __name__ == "__main__":
    unittest.main()
