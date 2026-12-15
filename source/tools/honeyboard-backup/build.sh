#!/usr/bin/env bash
# Build the offline APK migration helper for Android 13 and later.
set -euo pipefail
cd "$(dirname "$0")"
deps=$(realpath "${1:?Directory containing aapt2, android-36/android.jar and r8.jar}")
out=${2:?Absolute path for the unsigned APK}
test ! -e "$out"
tmp=$(mktemp -d)
trap 'rm -rf "$tmp"' EXIT
jar="$deps/android-36/android.jar"
mkdir "$tmp/classes"
javac --release 17 -encoding UTF-8 -cp "$jar" -d "$tmp/classes" ../../patches/src/main/java/org/ungoogled/honeyboardexport/{EmojiFontFile,LanguagePackPolicy}.java ../../extensions/samsungkeyboard/src/main/java/org/ungoogled/samsungkeyboard/{PackStore,HoneyboardManager}.java BackupActivity.java
java -cp "$deps/r8.jar" com.android.tools.r8.D8 --min-api 33 --lib "$jar" --output "$tmp" "$tmp"/classes/org/ungoogled/*/*.class
"$deps/aapt2" compile --dir res -o "$tmp/res.zip"
"$deps/aapt2" link --manifest AndroidManifest.xml -I "$jar" "$tmp/res.zip" -o "$out"
python3 - "$tmp" "$out" <<'PY'
from pathlib import Path
import sys, zipfile
with zipfile.ZipFile(sys.argv[2], "a") as dest:
    dest.writestr(zipfile.ZipInfo("classes.dex"), (Path(sys.argv[1])/"classes.dex").read_bytes(), compress_type=zipfile.ZIP_DEFLATED)
PY
