#!/usr/bin/env bash
set -euo pipefail
build=../../.android-build; jdk="$build/jdk/bin"
cache="$build/gradle-home/caches/modules-2/files-2.1"
stdlib="$(find "$cache/org.jetbrains.kotlin/kotlin-stdlib/2.5.0" -name '*.jar' -print -quit)"
shared="shared/build/intermediates/compile_library_classes_jar/release/bundleLibCompileToJarRelease/classes.jar"
ui="sharedUi/build/intermediates/compile_library_classes_jar/release/bundleLibCompileToJarRelease/classes.jar"
cp="$ui:$shared:$stdlib"
out="$(mktemp -d)"; trap 'rm -rf "$out"' EXIT
"$jdk/javac" -cp "$cp" -d "$out" tools/wavefold-playlist-motion-tests/PlayingCollectionCheck.java
"$jdk/java" -cp "$out:$cp" PlayingCollectionCheck
python3 - <<'PY'
from pathlib import Path
p=Path('app/src/main/java/app/wavefold/player')
main=(p/'MainActivity.kt').read_text()
ui=Path('sharedUi/src/jvmSharedMain/kotlin/app/wavefold/player/ui/screens')
library=(ui/'LibraryScreen.kt').read_text()
home=(ui/'HomeScreen.kt').read_text()
folder=(p/'ui/screens/LocalFolder.kt').read_text()
detail=(p/'ui/screens/DetailScreen.kt').read_text()
assert 'player.isPlaying, player.song?.playbackSourceType, player.song?.playbackSourceId' in main
assert 'LocalPlayingCollectionId provides activeCollection' in main
assert 'LocalPlayingBarsMotion provides barsMotion' in main
assert library.count('val activePlaylist = LocalPlayingCollectionId.current')==2
assert library.count('isCurrent = collectionIsPlaying(item.browseId, activePlaylist)')==3
assert 'showPlaying = isCurrent && isPlaying' in home
assert folder.count('collectionIsPlaying(group.browseId, LocalPlayingCollectionId.current)')==2
header=detail[detail.index('private fun ReleaseHeader('):detail.index('private fun ReleaseHeader(')+detail[detail.index('private fun ReleaseHeader('):].index('@Composable',1)]
assert 'SearchPlayingBars' not in header and 'showPlaying' not in header
assert detail.count('if (isCurrent && isPlaying) SearchPlayingBars(Modifier.align(Alignment.Center))')==2
covers=Path('sharedUi/src/jvmSharedMain/kotlin/app/wavefold/player/ui/components/BuiltInPlaylistCovers.kt').read_text()
vm=(p/'ui/MainViewModel.kt').read_text()
repo=(p/'data/LocalMediaRepository.kt').read_text()
picker=(p/'ui/components/PlaylistPickerSheet.kt').read_text()
assert '"local:all" -> LocalMusicCollectionCover(showPlaying = isCurrent && isPlaying)' in home
assert 'LocalMusicCollectionCover(Modifier.matchParentSize())' in detail
assert '"local:offline:liked" -> LikedMusicCollectionCover(showPlaying = isCurrent && isPlaying)' in home
assert 'LikedMusicCollectionCover(Modifier.matchParentSize())' in detail
assert folder.count('LikedMusicCollectionCover(Modifier.matchParentSize())') == 2
assert 'LikedMusicCollectionCover(Modifier.size(44.dp)' in picker
assert 'Brush.radialGradient' in covers and 'FF8BD1F0' in covers and 'FFF6C7D9' in covers
assert 'Icons.Rounded.Favorite' in covers
assert 'animated = false' in covers and 'continuous = false' in covers
assert 'localMusicTrackCount by viewModel.localLibraryTrackCount.collectAsStateWithLifecycle()' in main
assert 'pluralStringResource(R.plurals.song_count_plural, it, it)' in main
assert 'if (appForeground && selectedTab == TAB_LIBRARY) viewModel.loadLibrarySongs()' in main
assert '_localLibraryTrackCount.value = songs.size' in vm
assert '_localLibraryTrackCount.value = null' in vm
assert 'LocalMediaRepository.getIndexedLocalMusicOrNull(context)' in vm
assert 'localMusic(context, keepOnFailure = true)' in repo
assert 'subtitle = deviceSubtitle ?: subtitle' in vm
print('Library preview and grid, local playlist list/grid, shared covers, indexed counts, static detail sleeves, song indicators and original motion gate wired')
PY
