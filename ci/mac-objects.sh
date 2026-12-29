#!/usr/bin/env bash
set -euo pipefail

target="$1"
root="$(cd "$(dirname "$0")/.." && pwd)"
home="$(echo ~/.konan/kotlin-native-prebuilt-*)"
output="$root/build/mac-objects/$target"
status=0
mkdir -p "$output"
cd "$root"

sora() {
    name="$1"
    shift
    echo "::group::$name"
    if ./gradlew :compiler:run -Psora.symbols=true --args="-objects -target=$target $*" > "$output/$name.log" 2>&1; then
        echo "Compiled $name"
    else
        echo "::error::Sora can not compile $name for $target"
        grep -vE '^> Task|^$' "$output/$name.log" | head -n 80
        status=1
    fi
    echo "::endgroup::"
}

java "-Dkonan.home=$home" -cp "$home/konan/lib/kotlin-native-compiler-embeddable.jar" org.jetbrains.kotlin.cli.utilities.MainKt konanc \
    $(find compiler/src/test/programs/macos -name '*.kt') -target "$target" -p library -nowarn -o "$output/programs"
libraries="$home/klib/common/stdlib $(echo "$home/klib/platform/$target"/*)"
for level in -debug ""; do
    for program in foundation objectlists objectblocks subclasses; do
        sora "$program$level" $level "$output/$program$level.o" "$program/main" "$output/programs.klib" $libraries
    done
done

./gradlew -p ci/interface "-Pkotlin.native.home=$home" "-Ptarget=$target" --no-configuration-cache --console=plain klibs
klibs="$(grep -v '/klib/common/stdlib' ci/interface/build/klibs.txt | grep -v '/klib/platform/' | tr '\n' ' ')"
for level in -debug ""; do
    sora "interface$level" $level "$output/interface$level.a" screen/main $klibs $libraries
done
find . -name 'hs_err*' -not -path './build/*' -exec mv {} "$output" \;
exit "$status"
