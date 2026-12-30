#!/usr/bin/env bash
set -euo pipefail

arguments=("$@")
if [ ! -d conformance/out/box-tests-2.4.21/compiler ]; then
    rm -rf conformance/out/box-tests-2.4.21
    arguments+=(--fetch)
fi

status=0
./gradlew :conformance:run --args="${arguments[*]}" || status=$?
if [ -n "${GITHUB_STEP_SUMMARY:-}" ] && [ -f conformance/build/report/report.txt ]; then
    { echo '```'; head -n 60 conformance/build/report/report.txt; echo '```'; } >> "$GITHUB_STEP_SUMMARY"
fi
exit "$status"
