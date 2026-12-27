# Wavefold pipeline

[Português (Brasil)](../pt-BR/PIPELINE.md) · [Documentation](INDEX.md)

`dev` is for development commits and beta tags (for example, `v2.0.0-beta` or `v2.0.1-beta`). `main` receives reviewed pull requests and stable tags (for example, `v2.0.0`). Pushes and pull requests run tests and the development build. Before tagging, use a dedicated commit such as `chore(release): wavefold v2.0.0-beta` and wait for its pipeline to pass.

The tag must match the version name and the corresponding branch history. Branch pushes and pull requests do not publish releases. Android releases include verified APKs and text-only release notes, without branding from the original project. Wear OS accompanies the phone build; the standalone Android TV app has been removed.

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
- **Synthetic audio codecs and conversion:** generated AAC/ALAC fixtures, lossless PCM comparison, and MP3/FLAC conversion with embedded cover and metadata checks.
- **Validate Android:** shared and shared UI JVM tests, Android unit tests, sorting, mixes, annual Recap and memory budgets, followed by a development APK build and production vital lint in one Gradle task graph.
- **Production packaging parity (dev/main pushes and pull requests):** independent, parallel job builds all production APKs with a disposable key and performs the same packaging checks.

Static checks do not replace physical validation of audio, gestures and performance. Development APKs are CI artifacts, never public production releases.

The CI and signed-release jobs run on JDK 21 to support the Android Lint toolchain; application bytecode targets Java 17. The validation job also runs production-release vital lint before a tag can be published.

## Rotating build cache

The Android job restores the most recent Gradle generation compatible with the operating system, architecture, JDK and wrapper version. JVM tests and the debug APK use Gradle task caching. Once Android validation succeeds, a trusted push to `dev` or `main` saves a unique generation. After every validation suite passes, the rotation job confirms the new cache is present in GitHub's API and only then retires older generations from the same branch and cache family. A missing or failed upload leaves the previous generation in place.

The tag validation job saves a temporary, same-run Gradle cache for the signed job, avoiding a second cold dependency download. The signed job restores that cache but uses `--no-build-cache`; it never writes a cache, and its production APKs are built and verified with the protected key. Once publication succeeds, a separate job retires only the temporary caches of that tag and run. If signing or publishing fails, the cache is retained for retries. Pull requests remain restore-only. No project or signing files, credentials, or real signed task outputs are cached. Branch rotation remains isolated.

Release channel validation runs in parallel, but the signing job depends on every required validation suite. The Android validation uses one Gradle invocation with three workers; production packaging parity is parallel on dev/main pushes and pull requests rather than serial. The SDK setup installs only missing pinned components, while verifying their presence. Check actual Actions step durations and restore/save results before claiming a measured speed improvement.


## Dependabot and pull requests

The default-branch `.github/dependabot.yml` checks Gradle (the root multi-module project) and GitHub Actions weekly, opening version-update PRs against `dev`. Related Android Gradle plugins, Kotlin/Compose, Media3 and Kotlin libraries are grouped; routine minor/patch updates are grouped to reduce repeated CI. Other major updates stay separate for review. GitHub security updates are managed separately on the default branch; this configuration targets version updates only.

Every PR to `dev` or `main`, including Dependabot, runs the same six validation suites, with production APK parity using a disposable key. The single **Pull request validation** check succeeds only if all suites succeed; it can be selected as a required status check in branch rules. PRs use a read-only token, don't save/rotate trusted Gradle caches, don't receive signing secrets, and never publish a release. No automatic merges are configured. Review dependency changes and wait for green CI before merging.

Both branches use an identical pipeline, Gradle cache family and rotation policy. Until the first Wavefold code promotion, main still contains the upstream 1.12 app. A strictly allowlisted CI-configuration-only change on that legacy main runs the configuration tests rather than attempting to build or sign BitChord. Any application change on legacy main fails; a Wavefold PR runs every suite. Full pushes to both branches run parallel disposable production packaging, and only trusted successful pushes save/rotate caches.
