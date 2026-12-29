#!/usr/bin/env bash
set -euo pipefail

skip() {
    echo "::notice title=Maven Central::Skipped publishing: $1"
    if [ -n "${GITHUB_STEP_SUMMARY:-}" ]; then echo "Skipped publishing to Maven Central: $1" >> "$GITHUB_STEP_SUMMARY"; fi
    exit 0
}

options=("-Psora.version=$VERSION" "-Psora.hosts=$PWD/build/hosts" --no-configuration-cache)
if [ "$DRY_RUN" = true ]; then
    unset MAVEN_CENTRAL_USERNAME MAVEN_CENTRAL_PASSWORD SIGNING_KEY SIGNING_PASSWORD
    options+=("-Psora.license.name=Dry run" "-Psora.license.url=https://example.com")
else
    for name in license.name license.url; do
        grep -q "^sora\.$name=." gradle.properties || skip "sora.$name is not set in gradle.properties"
    done
    for name in MAVEN_CENTRAL_USERNAME MAVEN_CENTRAL_PASSWORD SIGNING_KEY SIGNING_PASSWORD; do
        [ -n "${!name:-}" ] || skip "the secret $name is not set"
    done
fi

rm -rf build/staging build/bundle.zip
./gradlew publishAllPublicationsToStagingRepository "${options[@]}"
find build/staging -name 'maven-metadata*' -delete
(cd build/staging && zip -qr ../bundle.zip .)
unzip -l build/bundle.zip | grep -vE '\.(md5|sha1|sha256|sha512)$'
if [ "$DRY_RUN" = true ]; then skip "this is a dry run"; fi

api="https://central.sonatype.com/api/v1/publisher"
header() { printf 'Authorization: Bearer %s' "$(printf '%s:%s' "$MAVEN_CENTRAL_USERNAME" "$MAVEN_CENTRAL_PASSWORD" | base64 -w0)"; }
deployment="$(header | curl --fail-with-body -sS -H @- --form "bundle=@build/bundle.zip" "$api/upload?name=sora-$VERSION&publishingType=AUTOMATIC")"
echo "Deployment $deployment"
for _ in $(seq 1 100); do
    status="$(header | curl --fail-with-body -sS -H @- -X POST "$api/status?id=$deployment")"
    state="$(jq -r .deploymentState <<< "$status")"
    echo "$state"
    case "$state" in
        PUBLISHED) exit 0 ;;
        FAILED) jq .errors <<< "$status"; exit 1 ;;
    esac
    sleep 30
done
echo "::warning title=Maven Central::Deployment $deployment is still $state"
