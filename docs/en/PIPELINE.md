# Wavefold pipeline

[Português (Brasil)](../pt-BR/PIPELINE.md) · [Documentation](INDEX.md)

`dev` is for development commits and beta tags (for example, `v2.0.0-beta` or `v2.0.1-beta`). `main` receives reviewed pull requests and stable tags (for example, `v2.0.0`). Pushes and pull requests run tests and the development build. Before tagging, use a dedicated commit such as `chore(release): wavefold v2.0.0-beta` and wait for its pipeline to pass.

The tag must match the version name and the corresponding branch history. Branch pushes and pull requests do not publish releases. Android releases include verified APKs and text-only release notes, without branding from the original project. Wear OS accompanies the phone build; TV releases remain unavailable until its identity is validated.

## Signing

Configure the protected `wavefold-release` environment in GitHub and restrict publishing to authorized maintainers. Secrets: `WAVEFOLD_KEYSTORE_BASE64`, `WAVEFOLD_KEYSTORE_PASSWORD`, `WAVEFOLD_KEY_ALIAS`, `WAVEFOLD_KEY_PASSWORD`. Variable: `WAVEFOLD_RELEASE_CERT_SHA256` (the expected public certificate fingerprint, without spaces or colons). Use the existing signing key; never create a new one to update an installation. The pipeline refuses publication without these settings and verified APKs. The GitHub App key is separate and must never enter the build. No signing key is required for pull requests.

## Before every commit

- Wait for the preceding workflow to finish successfully or fail; do not interrupt it.
- Review `git status` and `git diff --cached`. Include only necessary code, resources, tests, documentation and licenses.
- Exclude caches, generated builds, credentials, personal data, temporary files and confirmed unused legacy material.
- Do not remove active resources, licenses or tests merely because they are old. Preserve attribution and credits.
- Do not force-push branches. Open a pull request from dev to main for a reviewed stable version.
- Tag publication requires a successful pipeline and the maintainer's signing configuration.

## Validation suites

Release publication is blocked if any required suite fails:

- **Repository and release policies:** tracked-file hygiene, absence of credentials, tag policy, signing and simulated packages.
- **Static regressions:** independent library, interface and privacy checks of current source wiring.
- **SQLite catalog:** synthetic catalogs of 10,000 and 100,000 tracks in standard CI; one million for main pull requests, tags or the manual `full_catalog` run.
- **Synthetic AAC and ALAC:** generated FFmpeg signals, decoding and byte-for-byte lossless PCM comparison.
- **Validate Android:** shared and shared UI JVM tests, Android unit tests, sorting, mixes, annual Recap and memory budgets, followed by a development APK build.

Static checks do not replace physical validation of audio, gestures and performance. Development APKs are CI artifacts, never public production releases.

The CI and signed-release jobs run on JDK 21 to support the Android Lint toolchain; application bytecode targets Java 17. The validation job also runs production-release vital lint before a tag can be published.

## Rotating build cache

The Android job restores the most recent Gradle generation compatible with the operating system, architecture, JDK and wrapper version. JVM tests and the debug APK use Gradle task caching. Once Android validation succeeds, a trusted push to `dev` or `main` saves a unique generation. After every validation suite passes, the rotation job confirms the new cache is present in GitHub's API and only then retires older generations from the same branch and cache family. A missing or failed upload leaves the previous generation in place.

Pull requests, tags and signed builds restore only: they never save or delete caches. The signed build does not reuse cached Gradle task output. Cached paths do not include APKs, project files, signing configuration, credentials or the Gradle configuration cache. Legacy cache families are left alone. The first run may be cold; subsequent compatible runs should reuse the saved state. Check actual restore and save results in GitHub Actions before claiming a measured speed improvement.
