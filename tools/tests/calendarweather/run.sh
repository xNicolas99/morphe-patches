#!/usr/bin/env bash
# Permissions and columns of Xiaomi Calendar, columns of Honor Calendar, and the settings and places Honor Weather keeps.
# No APK required. Same offline JUnit/Robolectric jars as the keyboard UI tests.
set -euo pipefail
cd "$(dirname "$0")/../../.."
sdk=$(realpath "${1:?pass android.jar}")
deps=$(realpath "${2:?pass directory of Robolectric and JUnit jars}")
platform=$(realpath "${3:?pass directory of android-all jars for API 33 and 35}")
tmp=$(mktemp -d)
trap 'rm -rf "$tmp"' EXIT
tests=tools/tests/calendarweather
xiaomi=extensions/xiaomicalendar/src/main/java
weather=extensions/honorweather/src/main/java
javac --release 17 -nowarn -cp "$sdk:$deps/*" -sourcepath "$xiaomi" -d "$tmp" \
  "$xiaomi"/org/ungoogled/xiaomicalendar/{Permissions,Consent,Columns}.java \
  extensions/honorcalendar/src/main/java/org/ungoogled/honorcalendar/Columns.java \
  "$weather"/org/ungoogled/honorweather/{Consent,MagicSettings,OpenMeteo,Places,WeatherCache}.java "$tests"/*.java
java --add-opens java.base/java.io=ALL-UNNAMED -Djava.awt.headless=true -Drobolectric.usePreinstrumentedJars=false \
  -Drobolectric.dependency.dir="$platform" -Drobolectric.offline=true -cp "$tmp:$deps/*:$platform/*" \
  org.junit.runner.JUnitCore org.ungoogled.xiaomicalendar.PermissionsTest org.ungoogled.honorcalendar.ColumnsTest \
  org.ungoogled.honorweather.StoreTest
