#!/usr/bin/env bash
# Morphe uses the dev changelog for prereleases, even for a source registered on main.
set -euo pipefail

refs="repos/$GITHUB_REPOSITORY/git"
main=$(gh api "$refs/ref/heads/main" --jq .object.sha)
if [[ "$main" != "$GITHUB_SHA" ]]; then
    echo "A newer main commit superseded this run. Skipping."
    exit 0
fi

# An empty match list is distinct from a failed lookup. Ignore similarly named branches.
dev=$(gh api "$refs/matching-refs/heads/dev" --jq '.[] | select(.ref == "refs/heads/dev") | .object.sha')
if [[ "$dev" == "$main" ]]; then
    echo "dev already matches main at $main"
    exit 0
elif [[ -z "$dev" ]]; then
    gh api -X POST "$refs/refs" -f ref=refs/heads/dev -f sha="$main" --silent
else
    # GitHub rejects non-fast-forward updates. Never overwrite independent work on dev.
    gh api -X PATCH "$refs/refs/heads/dev" -f sha="$main" -F force=false --silent
fi

test "$(gh api "$refs/ref/heads/dev" --jq .object.sha)" = "$main"
echo "Published main at $main to dev"
