#!/usr/bin/env bash
# Build the small JVM-only add-on used alongside the unmodified signed dev.7 patch set.
set -euo pipefail
cd "$(dirname "$0")"
deps=$(realpath "${1:?Directory containing android-36/android.jar, desktop119.jar and r8.jar}")
target=${2:?Absolute output file name for the local add-on}
test ! -e "$target"
tmp=$(mktemp -d)
trap 'rm -rf "$tmp"' EXIT
lib=("${GRADLE_USER_HOME:-$HOME/.gradle}"/wrapper/dists/gradle-9.9.4-bin/*/gradle-9.9.4/lib)
mkdir -p "$tmp"/{classes,extension,patch/extensions}
java -cp "${lib[0]}/*" org.jetbrains.kotlin.cli.jvm.K2JVMCompiler -no-reflect -no-stdlib -jvm-target 11 \
    -classpath "$deps/desktop119.jar" -d "$tmp/patch" TransferPatch.kt \
    ../../patches/src/main/kotlin/org/ungoogled/patches/samsung/{OneUiMembers,FieldSetter}.kt
javac --release 11 -encoding UTF-8 -cp "$deps/android-36/android.jar" -d "$tmp/classes" ../../patches/src/main/java/org/ungoogled/honeyboardexport/LanguagePackPolicy.java ../galaxy-export/Factory.java *.java
java -cp "$deps/r8.jar" com.android.tools.r8.D8 --min-api 33 --lib "$deps/android-36/android.jar" \
    --output "$tmp/extension" "$tmp"/classes/org/ungoogled/honeyboardexport/*.class
cp "$tmp/extension/classes.dex" "$tmp/patch/extensions/transfer.mpe"
printf 'Manifest-Version: 1.0\nName: Galaxy language test\nVersion: 2.5.0\nPatcher-Version: 2.0.0\n\n' > "$tmp/mf"
jar --create --file "$target" --manifest "$tmp/mf" -C "$tmp/patch" .
