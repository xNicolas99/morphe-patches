#!/usr/bin/env bash
# Runtime helpers of the Samsung app and launcher ports. No APK required. Same offline JUnit/Robolectric jars as the
# keyboard UI tests.
set -euo pipefail
cd "$(dirname "$0")/../../.."
sdk=$(realpath "${1:?pass android.jar}")
deps=$(realpath "${2:?pass directory of Robolectric and JUnit jars}")
platform=$(realpath "${3:?pass directory of android-all jars for API 33 and 35}")
tmp=$(mktemp -d)
trap 'rm -rf "$tmp"' EXIT
sources=
for module in samsungfinder samsungonehand samsungscreenrecorder samsunggoodlock samsungsoundassistant samsungroutines \
    samsungcapture nothinglauncher; do
    sources+=:extensions/$module/src/main/java
done
# javac takes from -sourcepath only what the tests use.
javac --release 17 -nowarn -Xlint:-options -cp "$sdk:$deps/*" -sourcepath "${sources#:}" -d "$tmp" tools/tests/samsungsystem/*.java
java --add-opens java.base/java.io=ALL-UNNAMED -Djava.awt.headless=true -Drobolectric.usePreinstrumentedJars=false \
  -Drobolectric.dependency.dir="$platform" -Drobolectric.offline=true -cp "$tmp:$deps/*:$platform/*" \
  org.junit.runner.JUnitCore org.ungoogled.samsungfinder.SourcesTest org.ungoogled.samsungonehand.OneHandTest \
  org.ungoogled.samsungscreenrecorder.ProjectionTest org.ungoogled.samsunggoodlock.ModulesTest \
  org.ungoogled.samsungsoundassistant.AppVolumesTest org.ungoogled.samsungroutines.EventDelegationTest \
  org.ungoogled.samsungcapture.EditActivityTest org.ungoogled.nothinglauncher.MembersTest
