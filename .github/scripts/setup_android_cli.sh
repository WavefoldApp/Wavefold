#!/usr/bin/env bash
# Official Android CLI, pinned from Google's Debian Packages metadata.
set -euo pipefail
sdk="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-}}"
if [[ -z "$sdk" || ! -d "$sdk" ]]; then
    echo "::error::GitHub runner Android SDK directory unavailable"
    exit 1
fi
if [[ ! -d "$sdk/licenses" ]]; then
    echo "::error::Preconfigured Android SDK licenses missing"
    exit 1
fi
file="$(mktemp --suffix=.deb "${RUNNER_TEMP:?}/wavefold-android-cli.XXXXXX")"
trap 'rm -f "$file"' EXIT
curl --fail --silent --show-error --location --retry 2 \
    'https://dl.google.com/android/cli/latest/debian/pool/main/a/android-cli/android-cli_1.1.17205650_amd64.deb' \
    --output "$file"
printf '%s  %s\n' '393800a0d3ad1d1620bc7a3a8396a42df35cb8061c89aec6105f71934f28183c' "$file" | sha256sum --check -
sudo apt-get install --yes "$file"
android --no-metrics --version
android --no-metrics --sdk="$sdk" sdk install \
    platforms/android-36 platforms/android-37.0 \
    build-tools/35.0.0 build-tools/37.0.0 \
    ndk/27.0.12077973 cmake/3.22.1
for component in \
    platforms/android-36/android.jar platforms/android-37.0/android.jar \
    build-tools/35.0.0/aapt2 build-tools/37.0.0/aapt2 \
    ndk/27.0.12077973/source.properties cmake/3.22.1/bin/cmake
do
    if [[ ! -f "$sdk/$component" ]]; then
        echo "::error::Required SDK component absent: $component"
        exit 1
    fi
done
printf 'ANDROID_HOME=%s\nANDROID_SDK_ROOT=%s\n' "$sdk" "$sdk" >> "$GITHUB_ENV"
