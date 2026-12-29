#!/usr/bin/env bash
# Offline UI and sensor tests. Run with local APK, SDK jar, JUnit/Robolectric dependencies
# (include classes.jar from monitor/espresso), and uninstrumented Android 13/15 Robolectric jars.
set -euo pipefail
cd "$(dirname "$0")/../../.."
apk=$(realpath "${1:?pass the locally patched Kosmic APK}")
sdk=$(realpath "${2:?pass the Android SDK android.jar}")
deps=$(realpath "${3:?pass directory of Robolectric 4.14.1 and JUnit 4.13.2 jars}")
platform=$(realpath "${4:?pass directory containing android-all jars for API 33 and 35}")
out=$(realpath -m "${5:-build/kosmic-ui}")
mkdir -p "$out"
tmp=$(mktemp -d)
trap 'rm -rf "$tmp"' EXIT
cp extensions/samsungkeyboard/src/main/java/org/ungoogled/samsungkeyboard/{Kosmic*,LocalSuggestions}.java "$tmp/"
# Reproduce configuration getters patched by Morphe only in this temporary test copy.
sed -i 's/boolean useImages() { return false; }/boolean useImages() { return true; }/' "$tmp/LocalSuggestions.java"
sed -i 's/int configuration() { return 0; }/int configuration() { return 0x2a8c; }/' "$tmp/Kosmic.java"
javac --release 17 -cp "$sdk:$deps/*" -d "$tmp" "$tmp"/*.java \
  extensions/samsungkeyboard/src/main/java/org/ungoogled/samsungkeyboard/{PackStore,GermanPreload,GalaxyEmoji,HoneyboardManager,Clip*,CompletionWords,KeyboardMic,SamsungCandidates,WordWindow,PersonalWords}.java tools/tests/clipboard/ClipUiTest.java \
  patches/src/main/java/org/ungoogled/honeyboardexport/{KosmicPalette,EmojiFontFile,LanguagePackPolicy}.java \
  tools/galaxy-export/{ExportActivity,Factory}.java \
  tools/tests/kosmic/UITest.java tools/tests/manager/ui/ManagerUITest.java
cd "$out"
java --add-opens java.base/java.io=ALL-UNNAMED -Dapk="$apk" -Djava.awt.headless=true -Drobolectric.usePreinstrumentedJars=false \
  -Drobolectric.dependency.dir="$platform" -Drobolectric.offline=true -cp "$tmp:$deps/*:$platform/*" \
  org.junit.runner.JUnitCore org.ungoogled.samsungkeyboard.{UITest,ManagerUITest,ClipUiTest}
