#!/usr/bin/env bash
# Runs every Robolectric suite that needs no APK, two at a time.
# Pass the directories from tools/fetch_build_inputs.py and tools/fetch_test_inputs.py.
set -euo pipefail
cd "$(dirname "$0")/.."
export LC_ALL=C.UTF-8
sdk=$(realpath "${1:?Pass the directory from tools/fetch_build_inputs.py}")
robolectric=$(realpath "${2:?Pass the directory from tools/fetch_test_inputs.py}")
logs=$(mktemp -d)
trap 'rm -rf "$logs"' EXIT
export sdk robolectric logs
# A suite is any tools/tests/*/run.sh that takes the directory of Robolectric platform jars.
suites=$(grep -l 'platform=' tools/tests/*/run.sh)
echo "$suites" | xargs -P 2 -I{} bash -c '
    if bash "$1" "$sdk/android-36/android.jar" "$robolectric/deps" "$robolectric/platform" >"$logs/$(basename "$(dirname "$1")")" 2>&1
    then echo "ok"; else echo "failed"; fi >"$logs/$(basename "$(dirname "$1")").result"' _ {}
failed=0
for suite in $suites; do
    name=$(basename "$(dirname "$suite")")
    summary=$(grep -E '^(OK \(|Tests run:)' "$logs/$name" | tail -1 || true)
    if [[ "$(cat "$logs/$name.result")" == ok && "$summary" == OK* ]]; then
        echo "$name: $summary"
    else
        failed=1
        echo "$name failed:" >&2
        tail -n 200 "$logs/$name" >&2
    fi
done
exit "$failed"
