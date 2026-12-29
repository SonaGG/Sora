#!/usr/bin/env bash
set -euo pipefail

output() { echo "$1=$2" | tee -a "$GITHUB_OUTPUT"; }

test_only() {
    output ref "$1"
    output version ""
    output run ""
    exit 0
}

ref=""
if [ "$TESTS" = true ]; then ref="$GITHUB_SHA"; fi

release="$(gh release view --repo "$GITHUB_REPOSITORY" --json tagName,publishedAt,assets)"
tag="$(jq -r .tagName <<< "$release")"
[[ "$tag" =~ ^v[0-9]+\.[0-9]+\.[0-9]+$ ]] || test_only "$ref"
if jq -e '[.assets[].name | select(contains("-macos-"))] | length == 2' <<< "$release" > /dev/null; then test_only "$ref"; fi
if jq -e '(now - (.publishedAt | fromdateiso8601)) > 86400' <<< "$release" > /dev/null; then test_only "$ref"; fi
gh api "repos/$GITHUB_REPOSITORY/contents/.github/workflows/macos.yml?ref=$tag" --silent 2> /dev/null || test_only "$ref"

commit="$(gh api "repos/$GITHUB_REPOSITORY/commits/$tag" --jq .sha)"
output ref "$commit"
output version "${tag#v}"
output run "$(gh api "repos/$GITHUB_REPOSITORY/actions/workflows/ci.yml/runs?head_sha=$commit&event=push" --jq '.workflow_runs[0].id')"
