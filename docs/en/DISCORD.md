# Discord Rich Presence · Development

[Português (Brasil)](../pt-BR/DISCORD.md) · [Documentation](INDEX.md)

Wavefold implements Rich Presence through the official [Discord Social SDK](https://docs.discord.com/developers/discord-social-sdk/development-guides/setting-rich-presence). The Android adapter uses the registered Wavefold application ID. It does not request a Discord password, user token, gateway connection, OAuth login, microphone or voice permissions.

## Developer setup

The normal open-source build omits the separately licensed Discord SDK and reports that presence is unavailable. Obtain the official Android SDK from the Discord developer portal using an authorized developer account. Keep the AAR and its accompanying `License-Notices.txt` outside this repository.

Use Android SDK and NDK versions from the [development README](../../README.md). For an authorized local test build:

```bash
./gradlew :app:assembleDevDebug -Pbitchord.bundleWear=false \
  -Pwavefold.discordSdkPath=/absolute/path/to/discord_partner_sdk.aar
```

The associated `License-Notices.txt` must be beside the AAR, or passed with `-Pwavefold.discordSdkNoticesPath`. These are local build parameters; do not commit the SDK archive, headers, binaries or credentials. On Windows use `gradlew.bat` with the appropriate absolute paths.

SDK version tested at the native bridge level: Discord Social SDK 1.11.25943. The proprietary SDK is not redistributed in this repository or the standard release pipeline. Before distributing a combined APK, verify applicable SDK terms and GPLv3 compatibility; see the [Social SDK Terms](https://support-dev.discord.com/hc/en-us/articles/30225844245271-Discord-Social-SDK-Terms).

## User flow in an SDK-enabled build

1. Install the official Discord Android app and sign in there.
2. Open Wavefold → Settings → Integrations → Discord.
3. Enable Rich Presence. It is off by default.
4. Play a local track. If the Discord client accepts presence, it displays Wavefold and the title, artist and progress. Audio quality and the project button are optional.
5. Pause, stop or disable Rich Presence to clear the activity. Normal local playback remains independent of Discord.

No local file paths, audio, artwork files, or library IDs are shared by the Wavefold bridge. Only user-selected, displayable track metadata is sent. Discord's own privacy settings and client behavior still apply.

## Verification

- `WavefoldDiscordPayloadTest` checks metadata sanitation, timing and playback speed.
- `tools/wavefold-settings167-tests/check-discord-official.py` checks optional build wiring, local-only data flow, translations and the absence of mic permissions.
- The native bridge is compiled against the official SDK and uses the documented direct Rich Presence interfaces.

An Android build and signed-in Discord client on a physical device are required to validate actual presence publication. Do not infer successful Discord publication from a preview card or a passing host test.
