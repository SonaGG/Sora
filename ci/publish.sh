#!/usr/bin/env bash
set -euo pipefail

task=publishAllPublicationsToSonaRepository
if [ "$MODE" = macos ]; then task=:server:publishDistribution-macosPublicationToSonaRepository; fi

skip() {
    echo "::notice title=Maven::Skipped publishing: $1"
    if [ -n "${GITHUB_STEP_SUMMARY:-}" ]; then echo "Skipped publishing to Maven: $1" >> "$GITHUB_STEP_SUMMARY"; fi
    exit 0
}

publish() { ./gradlew "$task" "-Psora.version=$1" "-Psora.hosts=$PWD/build/hosts" --no-configuration-cache "${@:2}"; }

resolve() { ./gradlew -p ci/consumer run "-Psora.version=$1" "-Psora.repository=$2" --no-configuration-cache; }

if [ "$MODE" = dry-run ]; then
    unset MAVEN_USERNAME MAVEN_PASSWORD
    rm -rf build/maven
    server="file://$PWD/build/maven"
    publish "$VERSION" "-Psora.maven.url=$server"
    resolve "$VERSION" "$server/releases"
    publish "$VERSION-SNAPSHOT" "-Psora.maven.url=$server"
    resolve "$VERSION-SNAPSHOT" "$server/snapshots"
    skip "this is a dry run"
fi

for name in MAVEN_USERNAME MAVEN_PASSWORD; do
    [ -n "${!name:-}" ] || skip "the secret $name is not set"
done
publish "$VERSION"
echo "Published $VERSION to Maven" >> "${GITHUB_STEP_SUMMARY:-/dev/stdout}"
