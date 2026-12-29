#!/usr/bin/env bash
# Better tracking's stats. No APK or account required. Same offline JUnit/Robolectric jars as the keyboard UI tests.
set -euo pipefail
cd "$(dirname "$0")/../../.."
sdk=$(realpath "${1:?pass android.jar}")
deps=$(realpath "${2:?pass directory of Robolectric and JUnit jars}")
platform=$(realpath "${3:?pass directory of android-all jars for API 33 and 35}")
tmp=$(mktemp -d)
trap 'rm -rf "$tmp"' EXIT
javac -nowarn --release 17 -cp "$sdk:$deps/*" -d "$tmp" \
  extensions/alltrails/src/main/java/org/ungoogled/alltrails/BetterTracking.java tools/tests/alltrails/*.java
java --add-opens java.base/java.io=ALL-UNNAMED -Djava.awt.headless=true -Drobolectric.usePreinstrumentedJars=false \
  -Drobolectric.dependency.dir="$platform" -Drobolectric.offline=true -cp "$tmp:$deps/*:$platform/*" \
  org.junit.runner.JUnitCore org.ungoogled.alltrails.BetterTrackingTest
