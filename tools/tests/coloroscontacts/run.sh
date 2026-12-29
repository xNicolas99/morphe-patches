#!/usr/bin/env bash
# No APK, account or phone required: a made-up contacts provider. Same offline JUnit/Robolectric jars as the keyboard UI tests.
set -euo pipefail
cd "$(dirname "$0")/../../.."
sdk=$(realpath "${1:?pass android.jar}")
deps=$(realpath "${2:?pass directory of Robolectric and JUnit jars}")
platform=$(realpath "${3:?pass directory of android-all jars for API 35}")
tmp=$(mktemp -d)
trap 'rm -rf "$tmp"' EXIT
here=tools/tests/coloroscontacts
java=extensions/coloroscontacts/src/main/java
clock=extensions/colorosclock/src/main/java/org/ungoogled/colorosclock
notes=extensions/colorosnotes/src/main/java/org/ungoogled/colorosnotes
documents=extensions/colorosdocuments/src/main/java/org/ungoogled/colorosdocuments
# The shared ColorOS runtime as "Remove telemetry" leaves it.
mkdir -p "$tmp/src/quiet" "$tmp/out"
python3 -B - .github/scripts/coloros-standins/runtime/ColorOS.java "$tmp/src/quiet/ColorOS.java" <<'P'
import sys
text = open(sys.argv[1], encoding='utf-8').read()
off = 'statisticsOff() {\n        return false;'
assert text.count(off) == 1
open(sys.argv[2], 'w', encoding='utf-8').write(
    text.replace('package org.ungoogled.APP;', 'package quiet;').replace(off, off.replace('false', 'true')))
P
javac -nowarn --release 17 -sourcepath "$java" -cp "$sdk:$deps/*" -d "$tmp/out" \
  "$java"/org/ungoogled/coloroscontacts/*.java "$clock/Consent.java" "$notes/LockActivity.java" "$documents/Documents.java" \
  "$tmp/src/quiet/ColorOS.java" "$here"/*.java
java --add-opens java.base/java.io=ALL-UNNAMED -Djava.awt.headless=true -Drobolectric.usePreinstrumentedJars=false \
  -Drobolectric.dependency.dir="$platform" -Drobolectric.offline=true -cp "$tmp/out:$deps/*:$platform/*" \
  org.junit.runner.JUnitCore org.ungoogled.coloroscontacts.ProviderCallsTest \
  org.ungoogled.coloroscontacts.RefusedCallsTest org.ungoogled.coloroscontacts.OtherAppsTest
