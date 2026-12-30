#!/usr/bin/env bash
set -euo pipefail
build=../../.android-build
jdk="$build/jdk/bin"
cache="$build/gradle-home/caches/modules-2/files-2.1"
jar() { find "$cache/$1/$2/$3" -name '*.jar' -print -quit; }
cp="app/build/tmp/kotlin-classes/prodRelease:sharedUi/build/intermediates/compile_library_classes_jar/release/bundleLibCompileToJarRelease/classes.jar:shared/build/intermediates/compile_library_classes_jar/release/bundleLibCompileToJarRelease/classes.jar:$(jar org.jetbrains.kotlin kotlin-stdlib 2.5.0):$(jar org.jetbrains.kotlinx kotlinx-coroutines-core-jvm 1.11.0):$(jar org.jetbrains.kotlinx kotlinx-serialization-json-jvm 1.13.0):$(jar org.jetbrains.kotlinx kotlinx-serialization-core-jvm 1.13.0):$build/sdk/platforms/android-36/android.jar"
out="$(mktemp -d)"; trap 'rm -rf "$out"' EXIT
"$jdk/javac" -cp "$cp" -d "$out" tools/wavefold-recap-playlist-tests/RecapCheck.java
"$jdk/java" -cp "$out:$cp" RecapCheck
python - <<'PY'
from pathlib import Path
p=Path('app/src/main/java/app/wavefold/player')
main=(p/'MainActivity.kt').read_text()
store=(p/'data/OfflinePlaylists.kt').read_text()
host=(p/'ui/replay/year/ReplayYearHost.kt').read_text()
story=(p/'ui/replay/year/ReplayYearStories.kt').read_text()
stats=(p/'data/stats/ListeningStats.kt').read_text()
detail=(p/'ui/screens/DetailScreen.kt').read_text()
library=Path('sharedUi/src/jvmSharedMain/kotlin/app/wavefold/player/ui/screens/LibraryScreen.kt').read_text()
assert 'offlinePlaylists.filter { it.isRecap }' in main
assert 'if (it.size == 1) R.string.wavefold_recap else R.string.wavefold_recaps' in main
assert 'recapCards.takeIf { it.isNotEmpty() }' in main
assert 'extraPlaylistShelves = organizer.extraShelves' in main
assert 'localPlaylistItems = organizer.rootLocal' in main
assert 'extraPlaylistShelves.filter { it.items.isNotEmpty() }' in library
assert 'orderCollections(if (shelf.moreBrowseId' in library and 'orderedShelf.items.take' in library
assert 'manual.sortedForLibrary(librarySort)' in library
assert 'OfflinePlaylists.isOfflinePlaylist(id) ||' in main
assert 'AppSettings.unpinPlaylist(p.browseId)' in main
loop_xml=Path('app/src/main/res/drawable/wavefold_loop_mix_cover.xml').read_text()
assert 'M89,51L101,57L90,65Z' not in loop_xml
local_branch=library[library.index('if (!signedIn) {'):library.index('return@LazyColumn')]
assert local_branch.index('PlaylistShelf(') < local_branch.index('addExtraPlaylistShelves()')
signed_branch=library[library.index('return@LazyColumn'):library.index('/** One of the Library')]
assert signed_branch.index('PlaylistShelf(') < signed_branch.index('addExtraPlaylistShelves()')
assert signed_branch.rindex('PlaylistShelf(') < signed_branch.index('if (shelf.title == PLAYLISTS) addExtraPlaylistShelves()')
assert 'fun LazyListScope.addPinnedShelf()' in library
assert 'if (!signedIn) {\n                addPinnedShelf()\n                item(key = "shelf:$PLAYLISTS")' in library
assert 'if (shelf.title == PLAYLISTS) addPinnedShelf()' in library
assert 'if (shelves.none { it.title == PLAYLISTS }) {\n                        addPinnedShelf()' in library
organizer=(p/'ui/screens/LibraryOrganizer.kt').read_text()
assert 'listOfNotNull(visibleMixes, visibleRecaps, foldersShelf)' in organizer
assert 'visiblePins(pinnedIds, cardsById.keys)' in organizer
assert '(all + folders).mapNotNull' in organizer
assert 'val id = RECAP_PREFIX + year' in store and 'if (existing != null) list else list + OfflinePlaylist(id, title, tracks' in store
assert 'if (id == LIKED_ID || protectedId(id)) return' in store
assert 'playlist.id !in ids || playlist.isProtectedCollection' in store
assert 'it.isLiked || it.isProtectedCollection' in main
assert 'clipCapturedPicture = false' in main
assert 'onRemoveFromLibrary = target.browseId?.takeIf' in main
assert 'playlist.isRecap && this::appContext.isInitialized' in store
assert 'LocalPlaylistCovers.recap(context, year.year)' in host
assert 'ListeningStats.recapTracks(year.year)' in host
assert 'suspend fun year(year: Int): ReplayYearData = recapSnapshot(year).story()' in stats
assert 'recapSnapshot(year).playlistTracks()' in stats
assert 'AtomicFile(File(directory, "recap-frozen-$year.json"))' in stats
assert 'file.finishWrite(output)' in stats and 'frozenRecap = snapshot' in stats
assert 'RecapCycle.months(year).forEach' in stats
assert 'val showShuffle = songs.size >= 2' in detail
assert 'if (showShuffle) ActionPill(' in detail and 'if (showShuffle) CircleIconButton(' in detail
vm=(p/'ui/MainViewModel.kt').read_text()
settings=(p/'ui/screens/SettingsSheet.kt').read_text()
assert 'SourceRegistry.addonsEnabled.collect { enabled ->' in vm
assert 'if (source == SearchSource.ADDONS && !SourceRegistry.addonsEnabled.value) return' in vm
assert 'sourceSwitcher = if (youtubeEnabled || addonsEnabled)' in main
assert 'R.string.wavefold_enable_addons' in settings
assert 'SettingsCategory.ABOUT' in settings and 'append("bitchord $version' not in settings
page=(p/'ui/replay/year/ReplayRecapPlaylistPage.kt').read_text()
assert 'if (playlistPage) {' in story
assert 'else playlistPage = true' in story
assert 'if (ahead && index == slides.lastIndex)' in story
assert 'if (playlistPage || !ready || held || paused || hidden)' in story
assert 'player.hold(held || paused || hidden || finished || playlistPage)' in story
assert 'LocalPlaylistCovers.recapBitmap(context, year)' in page
assert 'if (label != null) {' in page and 'Button(' in page and 'onSave?.invoke()' in page
assert 'savePlaylistLabel = if (alreadySaved) null' in host
assert 'onSavePlaylist = if (saving || alreadySaved) null' in host
assert 'wavefold_recap_update' not in host
assert 'if (!replay.loading && !replay.failed)' in host
assert 'nextYear = replay.offeredYear + 1' in host
assert 'firstRecap = saved.none { it.isRecap }' in host
empty=page[page.index('internal fun ReplayEmptyPage'): ]
assert 'wavefold_recap_first_next_year' in empty and 'wavefold_recap_empty_explanation' in empty
assert 'onSave' not in empty and 'onShare' not in empty
assert 'R.drawable.wavefold_recap_cover_centered' in empty
assert 'android:translateX="-12.3" android:translateY="-8.9"' in Path('app/src/main/res/drawable/wavefold_recap_cover_centered.xml').read_text()
assert 'if (onShare != null)' in page and 'pointerInput' not in page
assert 'onShare(YearSlide.SUMMARY)' in story
assert 'verticalScroll(rememberScrollState())' in page
assert 'Modifier.align(Alignment.BottomStart)' not in story
assert 'if (index != slides.lastIndex) goTo(index + 1)' in story
mix=(p/'ui/screens/AutomaticMixes.kt').read_text()
assert 'R.string.wavefold_loop_mix' in mix
assert 'R.string.wavefold_repeat_mix_description else R.string.wavefold_replay_mix_description' in mix
assert 'OfflinePlaylists.isAutomaticPage(page.browseId) -> page.description' in detail
assert 'stringResource(R.string.wavefold_recap_playlist_description, recapYear)' in detail
header=detail[detail.index('val likedCover = OfflinePlaylists.isLikedPage(page.browseId)'):]
assert header.index('if (meta.isNotBlank())') < header.index('text = collectionDescription') < header.index('if (songs.isNotEmpty())')
assert 'val localFacts = if (localArtist && page.songs is UiState.Success)' in detail
assert 'wavefold_in_this_playlist' not in detail
assert 'val localPlaylistDescription = !automaticMix && OfflinePlaylists.recapYear(page.browseId) == null' in detail
assert 'R.drawable.wavefold_loop_mix_cover' in store and 'R.drawable.wavefold_replay_mix_cover' in store
for name in ('wavefold_loop_mix_cover','wavefold_replay_mix_cover'):
    import xml.etree.ElementTree as ET
    ET.parse('app/src/main/res/drawable/'+name+'.xml')
liked=(Path('sharedUi/src/jvmSharedMain/kotlin/app/wavefold/player/ui/components/BuiltInPlaylistCovers.kt')).read_text()
liked_xml=Path('app/src/main/res/drawable/wavefold_liked_cover.xml').read_text()
for color in ['FF526FA0','FF8BD1F0','FFF6C7D9','FF8EA2D2']:
    assert color in liked and color in liked_xml
assert 'Icons.Rounded.Favorite' in liked and 'drawWithCache' in liked and 'Brush.radialGradient' in liked
assert 'bucket.tracks.trimTo(MAX_TRACKS)' not in stats
assert 'monthCutoff = today.minusDays(29)' in stats
print('Conditional section, per-year snapshot, final save card, artwork, retention and period hooks verified')
PY
