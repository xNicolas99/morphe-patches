#!/usr/bin/env bash
# MORPHE_CLASSPATH must contain Morphe Patcher 2.0.0 and its runtime dependencies.
set -euo pipefail
cd "$(dirname "$0")/../../.."
: "${MORPHE_CLASSPATH:?Set MORPHE_CLASSPATH to the Morphe Patcher runtime classpath}"
out=$(mktemp -d)
trap 'rm -rf "$out"' EXIT
base=patches/src/main/kotlin/org/ungoogled/patches
src=(
  "$base"/samsungkeyboard/SamsungKeyboardConstants.kt
  "$base"/samsungkeyboard/misc/{ChangeAppNamePatch,ChangePackageNamePatch,SystemAccessPatch,Android13Patch}.kt
  "$base"/samsungkeyboard/sboard/{SBoardHelpers,SBoardSelection,FeaturePatches,BuildSBoardPatch}.kt
  "$base"/{shared/{NewerJavaCalls,Instructions},samsung/CallRedirects}.kt
  tools/tests/sboard/SBoardTest.kt
)
if command -v kotlinc >/dev/null; then
  kotlinc -jvm-target 11 -cp "$MORPHE_CLASSPATH" -d "$out" "${src[@]}"
else
  # The Gradle distribution downloaded by ./gradlew --version includes the Kotlin compiler.
  lib=("${GRADLE_USER_HOME:-$HOME/.gradle}"/wrapper/dists/gradle-9.9.4-bin/*/gradle-9.9.4/lib)
  java -cp "${lib[-1]}/*" org.jetbrains.kotlin.cli.jvm.K2JVMCompiler -no-stdlib -no-reflect \
    -jvm-target 11 -cp "$MORPHE_CLASSPATH" -d "$out" "${src[@]}"
fi
java -cp "$out:$MORPHE_CLASSPATH" org.ungoogled.patches.samsungkeyboard.sboard.SBoardTestKt
