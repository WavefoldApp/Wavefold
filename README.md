<div align="center">

<img src="docs/assets/wavefold-logo.svg" width="96" alt="Wavefold icon">

# Wavefold · Experimental redesign

**Your local library, audio and personal listening experience.**

**English** · [Português (Brasil)](docs/pt-BR/README.md)

[Main](https://github.com/WavefoldApp/Wavefold/tree/main) · [GitHub Actions](https://github.com/WavefoldApp/Wavefold/actions/workflows/pipeline.yml?query=branch%3Are-design) · [Issues](https://github.com/WavefoldApp/Wavefold/issues) · [GPL-3.0](LICENSE)

[![Pipeline re-design](https://github.com/WavefoldApp/Wavefold/actions/workflows/pipeline.yml/badge.svg?branch=re-design)](https://github.com/WavefoldApp/Wavefold/actions/workflows/pipeline.yml?query=branch%3Are-design)

</div>

> [!IMPORTANT]
> This is the experimental Aurora Editorial redesign branch. Its next experimental build is `v2.0.0-redesign.5`; it is independent of normal Beta and Stable updates. A successful build does not replace real-device testing. Back up your library settings before switching between channels.

## Current scope

Wavefold is an Android music player focused on local files. Playback requires neither an internet connection nor an account.

### Playback and audio

- **First launch:** a simple three-step local setup with optional profile media and music folder selection.
- **Offline playback:** import music from your folders and listen without an internet connection.
- **Formats:** MP3, FLAC, WAV, AAC and ALAC, among others, depending on the decoders and output supported by your device.
- **Controls:** tap square artwork for a floating full-size preview; background playback, queue, last-session restoration, Android media controls and supported outputs such as Bluetooth and USB DACs.
- **Quality:** audio information, ReplayGain, transitions and playback options according to device compatibility and configuration.

### Library and discovery

- **Your collection:** organize tracks, artists, albums, EPs, singles, playlists and custom folders.
- **Organization:** pin or archive playlists, switch between grid and list views, and rearrange collections.
- **By Wavefold:** automatic editorial mixes with original covers, based on the local library, time of day and listening history. Seasonal mixes follow the estimated local season, and the last-three-months mix uses recorded plays in a rolling three-month window.
- **Metadata:** edit one track or multiple tracks, with a review before saving changes.
- **Local playback:** music files stay on your device. File conversion is handled by the separate Wavefold Converter app.

### A personal experience

- **Music diary and statistics:** track your listening history across different time periods.
- **Recap:** revisit your year in music with annual artwork and a compact Home card after the first view. Save the recap playlist when available.
- **Local profile:** personalize your identity and follow your membership badge progression.
- **Backup:** export and restore compatible library data and preferences; audio files are not included.

The current development line does not include YouTube Music, Spotify, Listen Together or Connect to PC. Keep local playback independent of those integrations.

## Optional integrations

- **Discord Rich Presence (official Social SDK):** opt-in sharing of the current local track, artist and playback progress through the installed Discord app; optional audio quality and project link. This is an SDK-enabled development feature, not yet a verified public release.
- **Last.fm and ListenBrainz:** optional scrobbling with user-authorized accounts, independently of local playback.

**Updates:** choose Stable (stable releases only), Beta (stable releases and beta prereleases), or Experimental (redesign prereleases). The choice is saved locally; switching never offers a downgrade.

**Add-ons:** optional compatible add-ons use Wavefold's own client identity. Open add-ons can still be imported with their existing URLs. In the add-on editor, select **Import .json** to open a local UTF-8 address descriptor (up to 256 KB), for example `{"url":"https://addon.example.com"}`. The keys `baseUrl` and `manifestUrl` are also accepted. Review the address, then Test or Save; local JSON never installs executable code or changes authentication settings. A manifest without an address needs the server URL. BitChord-only authentication is not supported; protected Wavefold add-ons require an explicitly configured Wavefold verification service (not included in the public build).

The normal open-source build works without the proprietary Discord SDK. For an authorized SDK-enabled test build, see [Discord Rich Presence setup](docs/en/DISCORD.md).

## Development environment

| Component | Configuration |
| --- | --- |
| JDK | 21 (build runtime; Java/Kotlin target remains 17) |
| Gradle | 9.5.1 (wrapper included) |
| Android Gradle Plugin | 9.3.1 |
| Compile SDK | Android 37.0 |
| Minimum / target SDK | 26 / 36 |
| Android Build Tools | 35.0.0 and 37.0.0 |
| NDK / CMake | 27.0.12077973 / 3.22.1 |

The Gradle configuration and [pipeline](.github/workflows/pipeline.yml) are the source of truth for dependency versions.

```bash
git clone --branch re-design https://github.com/WavefoldApp/Wavefold.git
cd Wavefold
```

Open the project in Android Studio or configure `ANDROID_HOME` (or `sdk.dir` in a local `local.properties` file). Install the [official Android CLI](https://developer.android.com/tools/agents/android-cli/download) and the required SDK components (or use Android Studio’s SDK Manager):

```bash
android --no-metrics --sdk="$ANDROID_HOME" sdk install platforms/android-36 platforms/android-37.0 build-tools/35.0.0 build-tools/37.0.0 ndk/27.0.12077973 cmake/3.22.1
./gradlew :app:assembleDevDebug -Pwavefold.bundleWear=false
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
./gradlew :app:testDevDebugUnitTest -Pwavefold.bundleWear=false --no-daemon
./gradlew :app:lintVitalProdRelease -Pwavefold.bundleWear=false --no-daemon
```

GitHub Actions also runs SQLite catalog tests with 10,000 and 100,000 synthetic tracks, AAC/ALAC tests with generated signals, and the debug build. One-million-track validation is reserved for pull requests to main, tags, or manual runs with `full_catalog`. Test reports and development builds are stored as workflow artifacts. See [Pipeline Wavefold](docs/en/PIPELINE.md) for details.

Test on a real Android device as well: offline playback, queue restoration, audio routes, gestures, accessibility and smoothness on memory-constrained devices. Synthetic tests alone do not establish the performance of a real library.

## Contributing

1. Create a working branch from `dev`.
2. Keep changes focused and add regression tests where applicable.
3. Review `git status` and `git diff --cached` before committing. Remove caches, build outputs, temporary files, credentials and unused legacy material; preserve tests, active resources and licenses.
4. Open a pull request targeting `dev`. A stable version is integrated into `main` through a reviewed pull request.

Read [CONTRIBUTING.md](CONTRIBUTING.md) and [SECURITY.md](SECURITY.md) before contributing or reporting vulnerabilities. See the [documentation index](docs/en/INDEX.md) for feature-specific guides.

## Publishing

- `re-design`: experimental builds and redesign tags, such as `v2.0.0-redesign.5`.
- `dev`: development builds, tests and beta tags, such as `v2.0.0-beta`, `v2.0.0-beta.1`.
- `main`: stable releases, such as `v2.0.0`.

Pushes and pull requests run validation; only valid tags trigger publication. Signing requires protected configuration and certificate verification as described in [docs/en/PIPELINE.md](docs/en/PIPELINE.md). Never include keys, passwords or signing files in the repository. Review inherited resource licenses, including fonts, before public distribution.

## Credits

Wavefold is a fork of [TeamBitChord/BitChord](https://github.com/TeamBitChord/BitChord), with its own identity and development. It preserves the [GNU GPL v3.0](LICENSE) license and credits of the original project; see [MAINTAINERS.md](MAINTAINERS.md) and [licenses/](licenses/). Third-party components retain their respective licenses.
