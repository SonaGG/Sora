#!/usr/bin/env bash
set -euo pipefail
root="$(cd "$(dirname "$0")/.." && pwd)"
out="$root/bench/build/compare"
konan="${KONAN_HOME:-$HOME/.konan/kotlin-native-prebuilt-windows-x86_64-2.4.21}"
llvm="$HOME/.konan/dependencies/llvm-21-x86_64-windows-dev-150/bin"
sysroot="$(cygpath -m "$HOME/.konan/dependencies/msys2-mingw-w64-x86_64-2")"
java="${JAVA_HOME:-C:/Program Files/Java/27}/bin/java"
rounds="${1:-10}"
iterations="${2:-12}"
mkdir -p "$out"
results="$(mktemp -d "$out/run-XXXXXX")"

"$root/gradlew" -p "$root" :bench:programs:jar --console=plain -q
"$llvm/clang++" -target x86_64-w64-mingw32 --sysroot="$sysroot" -std=c++20 -O3 -march=x86-64-v2 -static -fuse-ld=lld \
    "$root/bench/programs/cpp/main.cpp" -lpthread -o "$out/cpp.exe"
rustc -C opt-level=3 -C target-cpu=x86-64-v2 -C codegen-units=1 -o "$out/rust.exe" "$root/bench/programs/rust/main.rs"
(cd "$out" && "$konan/bin/kotlinc-native" "$root/bench/programs/src/main/kotlin" -opt -nowarn -e gg.sona.sora.programs.main -o native)

"$root/gradlew" -p "$root" :bench:buildTrees "-Piterations=$iterations" --console=plain -q

for round in $(seq "$rounds"); do
    for program in sieve nbody matmul trees shapes; do
        "$java" -Xmx2g -jar "$root/bench/programs/build/libs/programs.jar" "$program" $((iterations * 3)) \
            | tail -n 4 >> "$results/$program.c2.samples"
        for tool in cpp rust native; do
            "$out/$tool.exe" "$program" "$iterations" | tail -n 4 >> "$results/$program.$tool.samples"
        done
    done
    "$out/sora.exe" | head -n $((iterations * 2)) | tr -d '\r' | paste -d " " - - | tail -n 4 >> "$results/trees.sora.samples"
done
python "$root/bench/report.py" "$results"
