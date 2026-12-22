#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/../../.."
tmp=$(mktemp -d)
trap 'rm -rf "$tmp"' EXIT
javac -encoding UTF-8 -cp "$ANDROID_JAR" -d "$tmp" patches/src/main/java/org/ungoogled/honeyboardexport/LanguagePackPolicy.java tools/galaxy-export/Factory.java \
  tools/galaxy-transfer/*.java tools/tests/galaxytransfer/TransferChecks.java
java -ea -cp "$tmp:$ANDROID_JAR" org.ungoogled.honeyboardexport.TransferChecks "$tmp"
# Compile the production code against the real SDK first. Use the doubles only for process tests.
javac -encoding UTF-8 -cp "$tmp:$ANDROID_JAR" -d "$tmp" tools/tests/galaxytransfer/stubs/*.java \
  tools/tests/galaxytransfer/ProcessChecks.java
for phase in prepare settings report; do
  java -ea -cp "$tmp:$ANDROID_JAR" org.ungoogled.honeyboardexport.ProcessChecks "$tmp/isolated" "$phase"
done
