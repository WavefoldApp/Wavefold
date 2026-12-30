#!/usr/bin/env bash
# Build the actual release variants with an ephemeral identity before publishing a tag.
# Run only in CI's disposable checkout; never use distribution credentials.
set -euo pipefail
if [[ -e keystore.properties || -e release-output ]]; then
    echo "::error::Release parity requires a clean unsigned checkout"
    exit 1
fi
tmp="$(mktemp -d "${RUNNER_TEMP:?}/wavefold-parity.XXXXXX")"
trap 'rm -f keystore.properties; rm -rf "$tmp" release-output' EXIT
umask 077
pw=disposable-ci-fixture
keytool -genkeypair -keyalg RSA -keysize 2048 -validity 2 -alias fixture \
    -dname 'CN=Wavefold release parity fixture' -storetype PKCS12 \
    -keystore "$tmp/fixture.p12" -storepass "$pw" -keypass "$pw" >/dev/null 2>&1
printf 'storeFile=%s\nstorePassword=%s\nkeyAlias=fixture\nkeyPassword=%s\n' \
    "$tmp/fixture.p12" "$pw" "$pw" > keystore.properties
EXPECTED_CERT="$(keytool -exportcert -keystore "$tmp/fixture.p12" -storepass "$pw" -alias fixture | sha256sum | cut -d' ' -f1)"
export EXPECTED_CERT
tag="$(python3 - <<'PY'
from pathlib import Path
import re
version = re.search(r'extra\["wavefoldVersionName"\]\s*=\s*"([0-9]+\.[0-9]+\.[0-9]+)"', Path("build.gradle.kts").read_text())
if version is None:
    raise ValueError("Expected project release version")
suffix = re.search(r'extra\["wavefoldReleaseSuffix"\].*?\.orElse\("([^"]+)"\)', Path("build.gradle.kts").read_text())
if suffix is None:
    raise ValueError("Expected default prerelease suffix")
print("v" + version.group(1) + "-" + suffix.group(1))
PY
)"
./gradlew :app:assembleProdRelease --no-build-cache --no-daemon --parallel --max-workers="${GRADLE_WORKERS:-3}" -Pwavefold.versionSuffix="${tag#*-}"
python3 .github/scripts/package_release.py "$tag"
echo "Actual production APKs and embedded Wear companion verified with an ephemeral key."
