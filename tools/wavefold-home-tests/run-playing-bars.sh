#!/usr/bin/env bash
set -euo pipefail
build=../../.android-build
jdk="$build/jdk/bin"
cache="$build/gradle-home/caches/modules-2/files-2.1"
stdlib="$(find "$cache/org.jetbrains.kotlin/kotlin-stdlib/2.5.0" -name '*.jar' -print -quit)"
cp="app/build/tmp/kotlin-classes/prodRelease:$stdlib"
out="$(mktemp -d)"; trap 'rm -rf "$out"' EXIT
"$jdk/javac" -cp "$cp" -d "$out" tools/wavefold-home-tests/LocalHomePlaybackCheck.java
"$jdk/java" -cp "$out:$cp" LocalHomePlaybackCheck
python3 - <<'PY'
from pathlib import Path
p=Path("app/src/main/java/app/wavefold/player")
home=(p/"ui/screens/LocalHomeScreen.kt").read_text()
main=(p/"MainActivity.kt").read_text()
assert "currentTrackId = player.song?.videoId" in main
assert "currentTrackUri = player.song?.localUri" in main
assert "isPlaying = player.isPlaying" in main
assert "if (showPlaying) SearchPlayingBars(Modifier.align(Alignment.Center))" in home
assert "song.videoId, song.localUri, currentTrackId, currentTrackUri, isPlaying" in home
assert "LocalPlayingBarsMotion provides barsMotion" in main
assert "val barsMotion = artworkMotion && transition.targetState == EnterExitState.Visible" in main
assert "val artworkMotion = appForeground && !showNowPlaying" in main
print("Home indicator wiring and inherited motion lifecycle verified")
PY
