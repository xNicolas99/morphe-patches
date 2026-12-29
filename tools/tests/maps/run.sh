#!/usr/bin/env bash
# No APK or account required, and nothing goes online: every server is a local one. Same offline
# JUnit/Robolectric jars as the keyboard UI tests.
set -euo pipefail
cd "$(dirname "$0")/../../.."
sdk=$(realpath "${1:?pass android.jar}")
deps=$(realpath "${2:?pass directory of Robolectric and JUnit jars}")
platform=$(realpath "${3:?pass directory of android-all jars for API 33 and 35}")
tmp=$(mktemp -d)
trap 'rm -rf "$tmp"' EXIT
mkdir "$tmp/src" "$tmp/out"
cp -r extensions/extension/src/main/java/. extensions/extension/stub/src/main/java/. "$tmp/src"
python3 -B - "$tmp/src/org/ungoogled/ui" <<'P'
import pathlib, re, sys
ui = pathlib.Path(sys.argv[1])
def edit(name, *pairs):
    text = (ui / name).read_text()
    for pattern, new in pairs:
        text, n = re.subn(pattern, new, text)
        assert n, (name, pattern)
    (ui / name).write_text(text)
# What the patches write in: these features are in the patched app.
edit('Shapes.java', *[(r'(boolean %sPatched\(\) \{ return )false' % f, r'\1true')
                      for f in ('proxy', 'speedCameras', 'flockCameras', 'flockAvoid', 'timeline', 'navZoom')])
# The servers of the tests, in place of the public ones.
edit('SpeedCameras.java', (r'"https://[^"]*/api/interpreter"', 'System.getProperty("test.overpass")'))
edit('Steer.java', (r'"https://brouter\.de/brouter"', 'System.getProperty("test.brouter")'))
P
find "$tmp/src" -name '*.java' > "$tmp/files"
javac -nowarn -Xlint:none --release 17 -cp "$sdk:$deps/*" -d "$tmp/out" "@$tmp/files" tools/tests/maps/*.java
java --add-opens java.base/java.io=ALL-UNNAMED -Djava.awt.headless=true -Drobolectric.usePreinstrumentedJars=false \
  -Drobolectric.dependency.dir="$platform" -Drobolectric.offline=true -cp "$tmp/out:$deps/*:$platform/*" \
  org.junit.runner.JUnitCore org.ungoogled.ui.StoresTest org.ungoogled.ui.NetworkTest org.ungoogled.ui.RuntimeTest
