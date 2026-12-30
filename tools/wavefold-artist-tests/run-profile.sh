#!/usr/bin/env bash
set -euo pipefail
build=../../.android-build
jdk="$build/jdk/bin"
cache="$build/gradle-home/caches/modules-2/files-2.1"
stdlib="$(find "$cache/org.jetbrains.kotlin/kotlin-stdlib/2.5.0" -name '*.jar' -print -quit)"
shared="shared/build/intermediates/compile_library_classes_jar/release/bundleLibCompileToJarRelease/classes.jar"
cp="app/build/tmp/kotlin-classes/prodRelease:$shared:$stdlib"
out="$(mktemp -d)"; trap 'rm -rf "$out"' EXIT
"$jdk/javac" -cp "$cp" -d "$out" tools/wavefold-artist-tests/LocalArtistProfileCheck.java
"$jdk/java" -cp "$out:$cp" LocalArtistProfileCheck
python3 - <<'PY'
from pathlib import Path
s=Path("app/src/main/java/app/wavefold/player/ui/screens/DetailScreen.kt").read_text()
assert "localArtist && sourceConfigs.any" in s
assert "it.kind == SourceKind.YOUTUBE && it.enabled" in s
assert "if (!enrichLocalArtist || !SourceRegistry.youtubeEnabled) return@LaunchedEffect" in s
assert "withTimeoutOrNull(10_000L)" in s
assert s.count("if (!SourceRegistry.youtubeEnabled) return@withTimeoutOrNull null") == 2
assert "YtMusicRepository.findUniqueArtistPageId(requestedName)" in s
assert "YtMusicRepository.artistLanding(id)" in s
assert "val rawSongs = (page.songs as? UiState.Success)?.data.orEmpty()" in s
assert "artistProfilePage.thumbnailUrl" in s and "val description = artistProfilePage.description" in s
assert "ArtistHeader(page = artistProfilePage" in s
assert "subscriberCountText = artistProfilePage.subscriberCountText" in s
assert "else listOf(HomeShelf(title = albumsTitle, items = localAlbumCards))" in s
assert "song.copy(thumbnailUrl = song.thumbnailUrl ?: page.thumbnailUrl.takeUnless { OfflinePlaylists.isLikedPage(page.browseId) })" in s
print("UI wiring, source opt-in, bounded fetch, original tracks and albums verified")
PY
