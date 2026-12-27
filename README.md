<div align="center">

<img src="docs/assets/wavefold-logo.svg" width="96" alt="Wavefold icon">

# Wavefold · Development

**Your local library, audio and personal listening experience.**

**English** · [Português (Brasil)](README.pt-BR.md)

[Main](https://github.com/WavefoldApp/Wavefold/tree/main) · [GitHub Actions](https://github.com/WavefoldApp/Wavefold/actions/workflows/pipeline.yml?query=branch%3Adev) · [Issues](https://github.com/WavefoldApp/Wavefold/issues) · [GPL-3.0](LICENSE)

[![Pipeline dev](https://github.com/WavefoldApp/Wavefold/actions/workflows/pipeline.yml/badge.svg?branch=dev)](https://github.com/WavefoldApp/Wavefold/actions/workflows/pipeline.yml?query=branch%3Adev)

</div>

> [!IMPORTANT]
> This is the Wavefold v2.0.0 development branch. Changes may be incomplete; a successful build is not a substitute for testing on real devices. Stable versions are integrated into `main` through pull requests.

## Current scope

Wavefold is an Android music player focused on local files. Playback requires neither an internet connection nor an account. It offers library organization, playlists and folders, mixes, listening history, statistics, Recap, local profiles, backups, individual and batch metadata editing, and audio controls. FLAC, WAV, MP3, AAC and ALAC are supported depending on available decoders and output hardware. Offline mode does not prevent optional network features, such as lyrics and updates.

The current development line does not include YouTube Music, Spotify, Listen Together or Connect to PC. Keep local playback independent of those integrations.

## Development environment

| Component | Configuration |
| --- | --- |
| JDK | 17 |
| Gradle | 8.11.1 (wrapper included) |
| Android Gradle Plugin | 8.10.1 |
| Compile SDK | Android 37.0 |
| Minimum / target SDK | 26 / 36 |
| Android Build Tools | 35.0.0 and 37.0.0 |
| NDK / CMake | 27.0.12077973 / 3.22.1 |

The Gradle configuration and [pipeline](.github/workflows/pipeline.yml) are the source of truth for dependency versions.

```bash
git clone --branch dev https://github.com/WavefoldApp/Wavefold.git
cd Wavefold
```

Open the project in Android Studio or configure `ANDROID_HOME` (or `sdk.dir` in a local `local.properties` file). Install the required SDK components:

```bash
sdkmanager "platforms;android-36" "platforms;android-37.0" "build-tools;35.0.0" "build-tools;37.0.0" "ndk;27.0.12077973" "cmake;3.22.1"
./gradlew :app:assembleDevDebug -Pbitchord.bundleWear=false
```

The test APK is located in `app/build/outputs/apk/dev/debug/`. The development application ID is `app.wavefold.player.dev`; the production application ID is `app.wavefold.player`. On Windows, use `gradlew.bat` instead of `./gradlew`. A production signing key is not needed to test the app.

## Project structure

| Directory | Responsibility |
| --- | --- |
| [app/](app/) | Android application, local library, player, profile, settings and resources |
| [shared/](shared/) | Shared Kotlin code |
| [sharedUi/](sharedUi/) | Shared UI components, themes and tests |
| [native/](native/) | Native components |
| [wearos/](wearos/) | Wear OS companion |
| [tv/](tv/) | Inherited TV codebase; separate distribution is not yet validated |
| [tools/](tools/) | Tools and regression checks |
| [.github/](.github/) | Pipeline, publishing policies and independent tests |

## Testing and quality

Run the main suites locally:

```bash
python3 -m unittest discover -s .github/scripts -p 'test_*.py'
python3 .github/scripts/run_wiring_tests.py library
python3 .github/scripts/run_wiring_tests.py interface
python3 .github/scripts/run_wiring_tests.py privacy
./gradlew :shared:jvmTest :sharedUi:jvmTest --no-daemon
./gradlew :app:testDevDebugUnitTest -Pbitchord.bundleWear=false --no-daemon
```

GitHub Actions also runs SQLite catalog tests with 10,000 and 100,000 synthetic tracks, AAC/ALAC tests with generated signals, and the debug build. One-million-track validation is reserved for pull requests to main, tags, or manual runs with `full_catalog`. Test reports and development builds are stored as workflow artifacts. See [Pipeline Wavefold](docs/PIPELINE.md) for details.

Test on a real Android device as well: offline playback, queue restoration, audio routes, gestures, accessibility and smoothness on memory-constrained devices. Synthetic tests alone do not establish the performance of a real library.

## Contributing

1. Create a working branch from `dev`.
2. Keep changes focused and add regression tests where applicable.
3. Review `git status` and `git diff --cached` before committing. Remove caches, build outputs, temporary files, credentials and unused legacy material; preserve tests, active resources and licenses.
4. Open a pull request targeting `dev`. A stable version is integrated into `main` through a reviewed pull request.

Read [CONTRIBUTING.md](CONTRIBUTING.md) and [SECURITY.md](SECURITY.md) before contributing or reporting vulnerabilities. See the [documentation index](ADDITIONAL.md) for feature-specific guides.

## Publishing

- `dev`: development builds, tests and beta tags, such as `v2.0.0-beta`, `v2.0.0-beta.1`.
- `main`: stable releases, such as `v2.0.0`.

Pushes and pull requests run validation; only valid tags trigger publication. Signing requires protected configuration and certificate verification as described in [docs/PIPELINE.md](docs/PIPELINE.md). Never include keys, passwords or signing files in the repository. Review inherited resource licenses, including fonts, before public distribution.

## Credits

Wavefold is a fork of [TeamBitChord/BitChord](https://github.com/TeamBitChord/BitChord), with its own identity and development. It preserves the [GNU GPL v3.0](LICENSE) license and credits of the original project; see [MAINTAINERS.md](MAINTAINERS.md) and [licenses/](licenses/). Third-party components retain their respective licenses.
