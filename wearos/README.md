# Wavefold for Wear OS

A watch remote for the Wavefold phone app: now playing over the player's mesh
backdrop, play/pause on the cover with a progress ring (hold it to seek), skip,
Love where the phone offers it, Up Next, shuffle, repeat, the phone's volume on
the crown or bezel, an always-on player, and an Output picker covering the
phone's outputs and **this watch**.

The watch is never a second player with a queue of its own. As the speaker it
is a receiver, exactly like a Cast device: the phone keeps the queue (paused)
and decides every track, the watch plays the one it is told plus the next two,
reports back, and the phone's app, notification, widgets and the watch UI all
show the same state. Audio is read through the phone's own resolver and cache
over a Wearable channel, so the watch needs no network or account. Tracks the
phone serves as a DASH manifest can't play on the watch yet.

The companion uses Media3 and R8; its exact APK size depends on the build. Test the watch and phone together before claiming physical audio or battery performance.

| Path | What it is |
| --- | --- |
| `protocol/.../WearProtocol.kt` | Paths, keys and commands. Compiled into both `:app` and `:wearos` |
| `src/main/java/.../data/PhoneLink.kt` | The watch's view of the phone: Data Layer state in, messages out |
| `src/main/java/.../ui/**` | Now Playing, Up Next, More, connection screens |
| `src/main/java/.../playback/**` | The watch as the speaker: `Speaker`, its player service, the phone-backed data source |
| `../app/src/main/java/.../wear/WearBridge.kt` | Phone side: publishes state, runs the watch's commands, `WatchSpeaker`, the stream server |
| `../app/src/main/java/.../playback/cast/RemoteSpeaker.kt` | The receiver seam Cast and the watch share |
| `../tv/src/main/java/.../wear/WearBridge.kt` | No-op stand-in, so the TV build carries none of it |

## Dev and prod

The Wearable Data Layer only connects apps that have the same package name and
the same signing key. So the watch app takes the phone app's ids:

| Watch build | Package | Pairs with |
| --- | --- | --- |
| `devDebug` | `app.wavefold.player.dev` | the phone's `devDebug` (debug key) |
| `prodRelease` | `app.wavefold.player` | the phone's `prodRelease` (release key) |

A watch build only finds a phone build of the same flavor **and** signing certificate. The signed release pipeline embeds the companion in the production phone APK. See [the pipeline](../docs/en/PIPELINE.md). Do not use a different signing key for updates.

## Build and install

```bash
./gradlew :wearos:assembleDevDebug :wearos:assembleProdRelease
```

APKs land in `wearos/build/outputs/apk/<flavor>/<type>/`. The legacy Gradle archive basename remains `BitChordWear` internally; it is not the public app identity.
To install on a Galaxy Watch, turn on Developer options → ADB debugging and
Wireless debugging on the watch, then:

```bash
adb pair <watch-ip>:<pairing-port>
adb connect <watch-ip>:<port>
adb -s <watch-ip>:<port> install -r <path-to-generated-dev-debug-apk>
```

The phone needs a Wavefold build that includes `WearBridge`, using the same flavor and signing certificate.

Debug builds are shrunk and non-debuggable, because an un-R8'd, debuggable
Compose app is noticeably slower on a watch CPU. To get a debugger back, pass
`-Pbitchord.wearDebuggable=true`.
