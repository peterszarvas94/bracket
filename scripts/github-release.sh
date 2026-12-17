#!/usr/bin/env bash
set -euo pipefail

title="$1 $2"
tag="v$2"
if ! git show-ref --verify --quiet "refs/tags/$tag"; then
  git -c user.name='github-actions[bot]' \
      -c user.email='41898282+github-actions[bot]@users.noreply.github.com' \
      tag -a "$tag" "$GITHUB_SHA" -m "$title"
  git push origin "refs/tags/$tag"
fi
# A retry may resume after tagging, but must never move a published tag.
test "$(git rev-parse "$tag^{commit}")" = "$GITHUB_SHA"
if ! gh release view "$tag" >/dev/null 2>&1; then
  gh release create "$tag" --verify-tag --title "$title" --generate-notes --latest
fi
