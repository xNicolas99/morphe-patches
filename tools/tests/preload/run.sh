#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/../../.."
tmp=$(mktemp -d)
trap 'rm -rf "$tmp"' EXIT
lib=("${GRADLE_USER_HOME:-$HOME/.gradle}"/wrapper/dists/gradle-9.7.1-bin/*/gradle-9.7.1/lib)
javac -encoding UTF-8 -cp "$ANDROID_JAR" -d "$tmp" tools/galaxy-export/*.java tools/galaxy-transfer/LanguagePacks.java tools/tests/preload/*.java \
  extensions/samsungkeyboard/src/main/java/org/ungoogled/samsungkeyboard/GermanPreload.java
java -ea -cp "$tmp" org.ungoogled.honeyboardexport.FactoryChecks "$tmp"
PYTHONPATH=tools python3 -B - "$tmp" <<'PY'
from pathlib import Path
import sys
import re
def catalog(path):
    return re.search(r'LANGUAGES = "([^"]+)"', Path(path).read_text())[1].split()
ids = catalog('tools/galaxy-export/Factory.java')
assert len(ids) == len(set(ids)) and ids == catalog('patches/src/main/kotlin/org/ungoogled/patches/samsungkeyboard/misc/GermanModelFiles.kt')
import export_german_model as model
work = Path(sys.argv[1])
assert model.SEARCH_DIRS[:6] == tuple(path + "/SwiftKey" for path in model.ROOTS)
assert model.SEARCH_DIRS[6:] == model.ROOTS and len(model.SEARCH_DIRS) == 12
files = model.factory_assets((work / "packed/de.apklm").read_bytes())
model.export(files, work / "adb.zip")
try:
    model.validate({**files, "dynamic.lm": bytes(4096)})
except ValueError:
    pass
else:
    raise AssertionError("personal data accepted")
PY
java -cp "${lib[0]}/*" org.jetbrains.kotlin.cli.jvm.K2JVMCompiler -no-reflect -no-stdlib -jvm-target 17 \
  -classpath "$MORPHE_JAR" -d "$tmp" patches/src/main/kotlin/org/ungoogled/patches/samsungkeyboard/misc/GermanModelFiles.kt tools/tests/preload/PackChecks.kt
java -cp "$tmp:$MORPHE_JAR" org.ungoogled.patches.samsungkeyboard.misc.PackChecksKt "$tmp"
java -ea -cp "$tmp:$ANDROID_JAR" org.ungoogled.samsungkeyboard.PreloadChecks "$tmp"
