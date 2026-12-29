#!/usr/bin/env bash
set -euo pipefail

archive="$1"
version="$2"
root="$(cd "$(dirname "$0")/.." && pwd)"
directory="$(mktemp -d)"
case "$archive" in
    *.zip) "$SYSTEMROOT/System32/tar.exe" -xf "$archive" -C "$(cygpath -m "$directory")"; sora="$directory/sora-$version/bin/sora.bat" ;;
    *) tar -xzf "$archive" -C "$directory"; sora="$directory/sora-$version/bin/sora" ;;
esac
expected='^{sora=2, compiles=1, kotlin=2, and=1, runs=1}'

show_servers() {
    status=$?
    if [ "$status" != 0 ]; then
        find ~/.sora/servers -name server.log -exec tail -n 40 {} + 2> /dev/null || true
        find ~/.sora/servers -name 'hs_err*' -exec head -n 120 {} + 2> /dev/null || true
    fi
    exit "$status"
}
trap show_servers EXIT

check_size() {
    size="$(wc -c < "$1")"
    echo "The release executable has $size bytes"
    [ "$size" -lt 200000 ]
}

build_with_gradle() {
    home="$("$sora" install | tr -d '\r' | sed -n 's/^kotlin.native.home=//p')"
    echo "Installed in $home"
    options=(-p "$root/ci/smoke" "-Pkotlin.native.home=$home" --no-daemon --no-configuration-cache --console=plain)
    "$root/gradlew" "${options[@]}" runReleaseExecutableHost runDebugExecutableHost hostTest 2>&1 | tee "$directory/log.txt"
    [ "$(grep -c "$expected" "$directory/log.txt")" = 2 ]
    if grep -i "sora.*stock compiler" "$directory/log.txt"; then
        echo "The stock compiler built the project instead of Sora" >&2
        exit 1
    fi
    check_size "$(find "$root/ci/smoke/build/bin/host/releaseExecutable" -name 'smoke.*exe')"
}

build_with_command() {
    home="$(echo ~/.konan/kotlin-native-prebuilt-*)"
    java -Dos.arch=amd64 "-Dkonan.home=$home" -cp "$home/konan/lib/kotlin-native-compiler-embeddable.jar" \
        org.jetbrains.kotlin.cli.utilities.MainKt konanc "$root/ci/smoke/src/commonMain/kotlin/Main.kt" \
        -target "$1" -p library -o "$directory/smoke"
    for level in -debug ""; do
        "$sora" ${level:+"$level"} "$directory/smoke.exe" smoke/main "$directory/smoke.klib" "$home/klib/common/stdlib" "$home/klib/platform/$1"/*
        "$directory/smoke.exe" | tee "$directory/log.txt"
        grep -q "$expected" "$directory/log.txt"
    done
    check_size "$directory/smoke.exe"
}

[ "$("$sora" --version | tr -d '\r')" = "Sora $version" ]
case "$archive" in
    *-linux-arm64.*) build_with_command linux_arm64 ;;
    *-windows-arm64.*) build_with_command mingw_x64 ;;
    *) build_with_gradle ;;
esac
