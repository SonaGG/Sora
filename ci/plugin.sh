#!/usr/bin/env bash
set -euo pipefail

version="$1"
root="$(cd "$(dirname "$0")/.." && pwd)"
project="$(mktemp -d)"
log="$project/log.txt"
kind=releases
case "$version" in *-SNAPSHOT) kind=snapshots ;; esac

cp -R "$root/ci/smoke/." "$project"
rm -rf "$project/build" "$project/.gradle"
echo "kotlin { sourceSets { commonMain.dependencies { implementation(\"gg.sona:sora-library:$version\") } } }" >> "$project/build.gradle.kts"
sed 's/^fun main() = \(.*\)/fun main() {\n    check(gg.sona.sora.runtime.YoungCollections.isSupported)\n    \1\n}/' \
    "$root/ci/smoke/src/commonMain/kotlin/Main.kt" > "$project/src/commonMain/kotlin/Main.kt"
cat > "$project/settings.gradle.kts" <<EOF
pluginManagement {
    repositories {
        maven("https://maven.cloverclient.com/$kind") { content { includeGroupAndSubgroups("gg.sona") } }
        mavenCentral()
        gradlePluginPortal()
    }
}

plugins {
    id("org.gradle.toolchains.foojay-resolver-convention") version "1.0.0"
    id("gg.sona.sora") version "$version"
}

dependencyResolutionManagement {
    repositoriesMode = RepositoriesMode.FAIL_ON_PROJECT_REPOS
    repositories { mavenCentral() }
}

rootProject.name = "smoke"
EOF

build() { "$root/gradlew" -p "$project" --configuration-cache --console=plain "$@" 2>&1 | tee "$log"; }

build runReleaseExecutableHost
grep -q "Installing Sora $version" "$log"
grep -q '^{sora=2, compiles=1, kotlin=2, and=1, runs=1}' "$log"
if grep -i "sora.*stock compiler" "$log"; then exit 1; fi
size="$(wc -c < "$(find "$project/build/bin/host/releaseExecutable" -name 'smoke.*exe')")"
echo "The release executable has $size bytes"
[ "$size" -lt 200000 ]

build clean runReleaseExecutableHost
if grep -q "Installing Sora" "$log"; then exit 1; fi
grep -q "Configuration cache entry" "$log"

nested="$project/nested"
mkdir -p "$nested/app/src"
cp -R "$root/ci/smoke/src/commonMain" "$nested/app/src"
cp "$root/ci/nested/build.gradle.kts" "$nested"
sed 's/^rootProject.name = .*/include("app")/' "$project/settings.gradle.kts" > "$nested/settings.gradle.kts"
project="$nested"
build runReleaseExecutableHost
grep -q '^{sora=2, compiles=1, kotlin=2, and=1, runs=1}' "$log"
if grep -iE "sora.*stock compiler" "$log"; then exit 1; fi
