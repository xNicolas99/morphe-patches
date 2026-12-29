#!/usr/bin/env bash
# Samsung apps' data: contact and calendar batches, Samsung's calendar tables, the photo and video lists' copies, exports.
# Usage: run.sh <android.jar> <Robolectric and JUnit jars> <Robolectric platform jars>
set -euo pipefail
sdk=$1; deps=$2; platform=$3
root=$(cd "$(dirname "$0")/../../.." && pwd)
tests="$root/tools/tests/samsungdata"
tmp=$(mktemp -d); trap 'rm -rf "$tmp"' EXIT
mkdir -p "$tmp/src" "$tmp/out"
cp "$tests"/*.java "$tmp/src/"
# The two pairs of apps have their own copies of the same code: the same tests for both.
sed 's/samsungcontacts/samsungphone/; s/class ContactsBatchTest/class PhoneBatchTest/' "$tests/ContactsBatchTest.java" > "$tmp/src/PhoneBatchTest.java"
sed 's/samsungcalendar/samsungemail/; s/class CalendarsTest/class EmailCalendarsTest/' "$tests/CalendarsTest.java" > "$tmp/src/EmailCalendarsTest.java"
path=
# Video Player first: others have a SemMediaPlayer too.
for module in "$root"/extensions/samsung{videoplayer,contacts,phone,calendar,email,messages,gallery,videolibrary,notes,myfiles,photoeditor,voicerecorder}; do
  path="$path:$module/src/main/java"
done
export LC_ALL=C.UTF-8
javac -nowarn --release 17 -encoding UTF-8 -cp "$sdk:$deps/*" -sourcepath "${path#:}" -d "$tmp/out" "$tmp"/src/*.java 2> >(grep -v '^Note: ' >&2)
classes=()
for file in "$tmp"/src/*Test.java; do
  classes+=("$(sed -n 's/^package \(.*\);$/\1/p' "$file" | head -1).$(basename "$file" .java)")
done
java --add-opens java.base/java.io=ALL-UNNAMED -Djava.awt.headless=true -Drobolectric.usePreinstrumentedJars=false \
  -Drobolectric.dependency.dir="$platform" -Drobolectric.offline=true \
  -cp "$tmp/out:$deps/*:$platform/*" org.junit.runner.JUnitCore "${TESTS:-${classes[@]}}"
