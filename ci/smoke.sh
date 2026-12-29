#!/usr/bin/env bash
set -euo pipefail

archive="$1"
version="$2"
directory="$(mktemp -d)"
case "$archive" in
    *.zip) unzip -q "$archive" -d "$directory"; sora="$directory/sora-$version/bin/sora.bat" ;;
    *) tar -xzf "$archive" -C "$directory"; sora="$directory/sora-$version/bin/sora" ;;
esac

[ "$("$sora" --version | tr -d '\r')" = "Sora $version" ]
home="$("$sora" install | tr -d '\r' | sed -n 's/^kotlin.native.home=//p')"
echo "Installed in $home"

root="$(cd "$(dirname "$0")/.." && pwd)"
options=(-p "$root/ci/smoke" "-Pkotlin.native.home=$home" --no-daemon --no-configuration-cache --console=plain)
"$root/gradlew" "${options[@]}" runReleaseExecutableHost runDebugExecutableHost hostTest 2>&1 | tee "$directory/log.txt"
[ "$(grep -c '^{sora=2, compiles=1, kotlin=2, and=1, runs=1}' "$directory/log.txt")" = 2 ]
if grep -i "sora.*stock compiler" "$directory/log.txt"; then
    echo "The stock compiler built the project instead of Sora" >&2
    exit 1
fi

executable="$(find "$root/ci/smoke/build/bin/host/releaseExecutable" -name 'smoke.*exe')"
size="$(wc -c < "$executable")"
echo "The release executable has $size bytes"
[ "$size" -lt 200000 ]
