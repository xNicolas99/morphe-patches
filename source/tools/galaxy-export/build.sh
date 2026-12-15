#!/usr/bin/env bash
# Build the unsigned standalone export app with the same pinned Android tools as the patch suite.
set -euo pipefail
cd "$(dirname "$0")"
deps=$(realpath "${1:?Directory containing aapt2, android-36/android.jar and r8.jar}")
out=${2:?Absolute path for the unsigned APK}
test ! -e "$out"
tmp=$(mktemp -d)
trap 'rm -rf "$tmp"' EXIT
jar="$deps/android-36/android.jar"
mkdir "$tmp/classes"
javac --release 8 -encoding UTF-8 -cp "$jar" -d "$tmp/classes" ../../patches/src/main/java/org/ungoogled/honeyboardexport/LanguagePackPolicy.java ExportActivity.java Factory.java
java -cp "$deps/r8.jar" com.android.tools.r8.D8 --min-api 26 --lib "$jar" --output "$tmp" "$tmp"/classes/org/ungoogled/honeyboardexport/*.class
"$deps/aapt2" link --manifest AndroidManifest.xml -I "$jar" -o "$tmp/base.apk"
python3 - "$tmp" "$out" <<'PY'
from pathlib import Path
import sys, zipfile
base = Path(sys.argv[1])
with open(sys.argv[2], "xb") as target:
    target.write((base/"base.apk").read_bytes())
# Retain aapt2's resource offsets and alignment.
with zipfile.ZipFile(sys.argv[2], "a") as dest:
    dest.writestr(zipfile.ZipInfo("classes.dex"), (base/"classes.dex").read_bytes(), compress_type=zipfile.ZIP_DEFLATED)
PY
