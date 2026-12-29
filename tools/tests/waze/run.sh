#!/usr/bin/env bash
# Share alerts with Maps on both ends (Waze's bridge, Maps' receiver), Waze's camera alerts and zone bar.
# No APK or account required. Same offline JUnit/Robolectric jars as the keyboard UI tests.
set -euo pipefail
cd "$(dirname "$0")/../../.."
sdk=$(realpath "${1:?pass android.jar}")
deps=$(realpath "${2:?pass directory of Robolectric and JUnit jars}")
platform=$(realpath "${3:?pass directory of android-all jars for API 33 and 35}")
tmp=$(mktemp -d)
trap 'rm -rf "$tmp"' EXIT
mkdir "$tmp/stub" "$tmp/out"
find extensions/extension/stub/src/main/java -name '*.java' -print0 |
  xargs -0 javac -nowarn --release 17 -cp "$sdk" -d "$tmp/stub"
javac -nowarn --release 17 -cp "$sdk:$tmp/stub:$deps/*" -d "$tmp/out" \
  -sourcepath extensions/waze/src/main/java:extensions/extension/src/main/java tools/tests/waze/*.java
java --add-opens java.base/java.io=ALL-UNNAMED -Djava.awt.headless=true -Drobolectric.usePreinstrumentedJars=false \
  -Drobolectric.dependency.dir="$platform" -Drobolectric.offline=true -cp "$tmp/out:$tmp/stub:$deps/*:$platform/*" \
  org.junit.runner.JUnitCore org.ungoogled.waze.BridgeTest org.ungoogled.waze.MapsAppsTest \
  org.ungoogled.waze.DriveTest org.ungoogled.ui.WazeAlertsTest
