<div align="center">

<img src="docs/assets/wavefold-logo.svg" width="96" alt="Wavefold icon">

# Wavefold

**Your music. Your library. Your rhythm.**

An open-source local music player for Android, built around a personalized listening experience independent of streaming services.

**English** · [Português (Brasil)](docs/pt-BR/README.md)

[Releases](https://github.com/WavefoldApp/Wavefold/releases) · [Development](https://github.com/WavefoldApp/Wavefold/tree/dev) · [Issues](https://github.com/WavefoldApp/Wavefold/issues) · [GPL-3.0 License](LICENSE)

</div>

> [!NOTE]
> Wavefold is under development. Version v2.0.0 is available on the [`dev`](https://github.com/WavefoldApp/Wavefold/tree/dev) branch and does not yet have a stable release in this repository. The `main` branch will be the basis for stable versions following review and validation.

## Meet Wavefold

Wavefold started as a fork of [BitChord](https://github.com/TeamBitChord/BitChord), with a focus on the music you already own. The experience revolves around your local library: no account or service subscription is required to play files on your device.

### Playback and audio

- **Offline playback:** import music from your folders and listen without an internet connection.
- **Formats:** MP3, FLAC, WAV, AAC and ALAC, among others, depending on the decoders and output supported by your device.
- **Controls:** background playback, queue, last-session restoration, Android media controls and supported outputs such as Bluetooth and USB DACs.
- **Quality:** audio information, ReplayGain, transitions and playback options according to device compatibility and configuration.

### Library and discovery

- **Your collection:** organize tracks, artists, albums, EPs, singles, playlists and custom folders.
- **Organization:** pin or archive playlists, switch between grid and list views, and rearrange collections.
- **Smart mixes:** listening mixes and rule-based local playlists.
- **Metadata:** edit one track or multiple tracks, with a review before saving changes.

### A personal experience

- **Music diary and statistics:** track your listening history across different time periods.
- **Recap:** revisit your year in music and save the recap playlist when available.
- **Local profile:** personalize your identity and follow your membership badge progression.
- **Backup:** export and restore compatible library data and preferences; audio files are not included.

## Privacy and offline functionality

Local music playback requires neither an account nor an internet connection. Listening history, statistics and organization are stored locally. Optional features, such as fetching lyrics or external information, checking for updates and user-authorized integrations, may use the network. The current development line does not include YouTube Music, Spotify, Listen Together or Connect to PC.

## Optional integrations

- **Discord Rich Presence (official Social SDK):** opt-in sharing of the current local track, artist and playback progress through the installed Discord app; optional audio quality and project link. This is an SDK-enabled development feature, not yet a verified public release.
- **Last.fm and ListenBrainz:** optional scrobbling with user-authorized accounts, independently of local playback.

The normal open-source build works without the proprietary Discord SDK. For an authorized SDK-enabled test build, see [Discord Rich Presence setup](https://github.com/WavefoldApp/Wavefold/blob/dev/docs/en/DISCORD.md).

## Installation

Official versions will be available under [Releases](https://github.com/WavefoldApp/Wavefold/releases). The Android codebase specifies a minimum of Android 8.0 (API 26). Individual features depend on your device.

Until a stable release is published, developers can build the `dev` branch or follow the [GitHub Actions test artifacts](https://github.com/WavefoldApp/Wavefold/actions). Development builds have a separate application ID and do not replace a signed production installation.

## Develop with us

The app is built with Kotlin, Jetpack Compose and Gradle. To try the development version:

1. Install Git, JDK 17 and Android Studio with the Android SDK.
2. Clone the repository and switch to the `dev` branch.
3. Configure the SDK according to the [development README](https://github.com/WavefoldApp/Wavefold/blob/dev/README.md).

```bash
git clone --branch dev https://github.com/WavefoldApp/Wavefold.git
cd Wavefold
./gradlew :app:assembleDevDebug -Pbitchord.bundleWear=false
```

On Windows, use `gradlew.bat` instead of `./gradlew`. Full setup, testing, contribution and publishing instructions are available on [the dev branch](https://github.com/WavefoldApp/Wavefold/tree/dev).

- **`dev`:** development, fixes, tests and betas.
- **`main`:** changes reviewed through pull requests, stable tags and releases.

See the [documentation index](docs/en/INDEX.md) for project guides, credits, and security.

Found a problem or have an idea? Open an [issue](https://github.com/WavefoldApp/Wavefold/issues). Contributions should preserve the stability, privacy and visual identity of the project.

## Credits and license

Wavefold is a fork of [TeamBitChord/BitChord](https://github.com/TeamBitChord/BitChord). Thanks to the original authors and the open-source projects that made this foundation possible. The code is distributed under the [GNU GPL v3.0](LICENSE); third-party components and resources retain their respective licenses. Inherited resource licenses and real-device behavior must be reviewed before stable releases.

Wavefold is an independent project and is not affiliated with Apple, Google or streaming services.
