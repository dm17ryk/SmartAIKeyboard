#!/usr/bin/env bash
# Reserves the next dev build number N in the debug repository by creating the tag dev-N there, and
# prints N. GitHub creates a tag only if it does not exist yet, so CI (.github/workflows/dev-build.yml)
# and tools/publish_dev.sh can never get the same number, even when they run in the same minute.
# N is minutes since 1970 (it only grows), and always above every dev-N tag already there.
set -euo pipefail
REPO=${1:?usage: reserve_dev_code.sh owner/debug-repo}

top=$(gh api "repos/$REPO/git/matching-refs/tags/dev-" --paginate \
  --jq '.[].ref | ltrimstr("refs/tags/dev-") | select(test("^[0-9]+$"))' | sort -n | tail -n1)
now=$(( $(date +%s) / 60 ))
code=$(( now > ${top:-0} ? now : ${top:-0} + 1 ))

branch=$(gh api "repos/$REPO" --jq .default_branch)
sha=$(gh api "repos/$REPO/commits/$branch" --jq .sha)

for _ in 1 2 3 4 5 6 7 8 9 10; do
  if out=$(gh api "repos/$REPO/git/refs" -f ref="refs/tags/dev-$code" -f sha="$sha" 2>&1); then
    echo "$code"
    exit 0
  fi
  if ! grep -q "already exists" <<<"$out"; then
    echo "cannot create tag dev-$code in $REPO: $out" >&2
    exit 1
  fi
  code=$(( code + 1 ))   # another publisher took this number a moment ago
done
echo "no free dev number after 10 tries" >&2
exit 1
