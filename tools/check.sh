#!/usr/bin/env bash
# Run from a checkout with the Gradle wrapper unpacked and a portable build.
set -euo pipefail
# File names in the language pack tests need UTF-8, also in a shell without a locale.
export LC_ALL=C.UTF-8
cd "$(dirname "$0")/.."
python3 -B .github/scripts/test_project_docs.py
python3 -B tools/signing/test_publish.py
python3 -B .github/scripts/generate_patches_readme.py xNicolas99/morphe-patches main --check
deps=$(realpath "${1:?Pass the directory from tools/fetch_build_inputs.py --linux-tests}")
out=${2:-build/portable}
version=$(sed -nE 's/^version *= *//p' gradle.properties)
bundle="$out/patches-$version.mpp"
if [[ ! -f "$bundle" ]]; then
    echo "Missing configured patch bundle: $bundle" >&2
    exit 1
fi
export ANDROID_JAR="$deps/android-36/android.jar" MORPHE_JAR="$deps/desktop119.jar"
export MORPHE_CLASSPATH="$MORPHE_JAR"
lib=("${GRADLE_USER_HOME:-$HOME/.gradle}"/wrapper/dists/gradle-9.9.4-bin/*/gradle-9.9.4/lib)
tmp=$(mktemp -d)
trap 'rm -rf "$tmp"' EXIT
base=extensions/samsungkeyboard/src/main/java/org/ungoogled/samsungkeyboard
java -m jdk.compiler/com.sun.tools.javac.Main -cp "$ANDROID_JAR" -d "$tmp" \
    tools/tests/{kosmic/KosmicChecks,kosmic/EnergyChecks,clamp/ClampCheck,weather/WeatherCacheCheck,completion/CompletionChecks,samsung/EndpointChecks}.java \
    extensions/*/src/main/java/org/ungoogled/*/Java21.java \
    extensions/honorweather/src/main/java/org/ungoogled/honorweather/WeatherCache.java \
    extensions/samsungnotes/src/main/java/org/ungoogled/samsungnotes/account/AccountEndpoints.java \
    patches/src/main/java/org/ungoogled/honeyboardexport/KosmicPalette.java "$base"/Kosmic*.java "$base"/{CompletionWords,LocalSuggestions,SamsungCandidates,WordWindow,PersonalWords,KeyboardMic}.java "$base"/Clip*.java
java -m jdk.compiler/com.sun.tools.javac.Main -d "$tmp" tools/tests/emoji/EmojiFontCheck.java \
    patches/src/main/java/org/ungoogled/honeyboardexport/EmojiFontFile.java
java -ea -cp "$tmp" EmojiFontCheck "$tmp"
bash tools/galaxy-emoji/build.sh "$deps" "$tmp/emoji-unsigned.apk"
bash tools/honeyboard-backup/build.sh "$deps" "$tmp/backup-unsigned.apk"
permissions=$("$deps/aapt2" dump permissions "$tmp/backup-unsigned.apk")
if [[ "$permissions" == *uses-permission* ]]; then
    echo "Unexpected permission requested by backup-unsigned.apk" >&2
    exit 1
fi
java -ea -cp "$tmp" KosmicChecks
java -ea -cp "$tmp" org.ungoogled.samsungkeyboard.EnergyChecks
java -ea -cp "$tmp" ClampCheck
java -ea -cp "$tmp" org.ungoogled.honorweather.WeatherCacheCheck
java -ea -cp "$tmp" org.ungoogled.samsungnotes.account.EndpointChecks
java -ea -cp "$tmp" org.ungoogled.samsungkeyboard.CompletionChecks patches/src/main/resources/samsungkeyboard/words
for group in clipboard languages samsung voice; do
    python3 -B -m unittest discover -s "tools/tests/$group" -v
done
tools/tests/sboard/run.sh
bash tools/tests/preload/run.sh
bash tools/tests/galaxytransfer/run.sh
java -cp "${lib[0]}/*" org.jetbrains.kotlin.cli.jvm.K2JVMCompiler -no-reflect -no-stdlib -jvm-target 17 \
    -classpath "$MORPHE_JAR" -d "$tmp" patches/src/main/kotlin/org/ungoogled/patches/shared/Png.kt tools/tests/png/PngChecks.kt
java -cp "$tmp:$MORPHE_JAR" org.ungoogled.patches.shared.PngChecksKt
java -m jdk.compiler/com.sun.tools.javac.Main -cp "$MORPHE_JAR" -d "$tmp" tools/tests/PatchGraph.java tools/tests/api/ApiCheck.java
java -cp "$tmp:$MORPHE_JAR" ApiCheck "$deps/android-36/api-versions.xml" "$bundle" extensions tools/tests/api/known.txt
java -cp "$tmp:$MORPHE_JAR" PatchGraph "$bundle"
python3 -B tools/tests/catalog.py "$out"
python3 -B tools/tests/coloros_copies.py
python3 -B tools/tests/renamed_packages.py
python3 -B tools/tests/kosmic/render.py
python3 -B tools/tests/completion/candidates.py
python3 -B tools/tests/completion/fixture.py "$deps" "$bundle"
