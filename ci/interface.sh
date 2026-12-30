#!/usr/bin/env bash
set -euo pipefail

version="$1"
kotlin=2.4.21
root="$(cd "$(dirname "$0")/.." && pwd)"
log="$(mktemp)"

show_servers() {
    status=$?
    if [ "$status" != 0 ]; then find ~/.sora/servers -name server.log -exec tail -n 60 {} + 2> /dev/null || true; fi
    exit "$status"
}
trap show_servers EXIT

"$root/gradlew" -p "$root/ci/interface" "-Pkotlin.native.home=$HOME/.konan/sora/$version-kotlin-$kotlin" --no-daemon --no-configuration-cache --console=plain \
    runReleaseExecutableHost 2>&1 | tee "$log"
grep -q '^coroutines 5050' "$log"
grep -q '^rendering ff0000ff ff00ff00' "$log"
if grep -i "sora.*stock compiler" "$log"; then
    echo "The stock compiler built the project instead of Sora" >&2
    exit 1
fi
