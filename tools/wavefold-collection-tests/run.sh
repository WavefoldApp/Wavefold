#!/usr/bin/env bash
set -euo pipefail
build=../../.android-build
jdk="$build/jdk/bin"
cache="$build/gradle-home/caches/modules-2/files-2.1"
stdlib="$(find "$cache/org.jetbrains.kotlin/kotlin-stdlib/2.5.0" -name '*.jar' -print -quit)"
shared="shared/build/intermediates/compile_library_classes_jar/release/bundleLibCompileToJarRelease/classes.jar"
cp="app/build/tmp/kotlin-classes/prodRelease:$shared:$stdlib"
out="$(mktemp -d)"; trap 'rm -rf "$out"' EXIT
"$jdk/javac" -cp "$cp" -d "$out" tools/wavefold-collection-tests/LocalCollectionFactsCheck.java
"$jdk/java" -cp "$out:$cp" LocalCollectionFactsCheck
python3 - <<'PY'
from pathlib import Path
from xml.etree import ElementTree as ET
p=Path('app/src/main/java/app/wavefold/player')
main=(p/'MainActivity.kt').read_text()
lib=(p/'ui/screens/LibraryPhoneParts.kt').read_text()
liked=(p/'data/OfflinePlaylists.kt').read_text()
detail=(p/'ui/screens/DetailScreen.kt').read_text()
picker=(p/'ui/components/QueuePlaylistPicker.kt').read_text()
assert 'val automaticLocalMusicCards = listOf(' in main
assert 'automaticLocalMusicCards + ownPlaylistCards + smartCards + localPlaylistItems, mixCards, recapCards, libraryState, signedIn' in main
assert 'organizer.root(shelf.copy(items = (organizer.rootLocal +' in main
assert '"local:all"' not in lib[lib.index('fun libraryLinks'):lib.index('fun libraryDeviceItems')]
assert 'val automaticLocalCover = page.browseId == "local:all"' in detail
assert 'val isDevice = page.browseId == "local:all"' in main
assert 'isDevice -> LocalFolderTab.DEVICE' in main
assert 'id == "local:all" ||' in main
assert 'OfflinePlaylists.isOfflinePlaylist(id) ||' in main
assert 'android.resource://${appContext.packageName}/${app.wavefold.player.R.drawable.wavefold_liked_cover}' in liked
assert 'thumbnailUrl = OfflinePlaylists.artwork(playlist),' in picker
assert 'thumbnailUrl = OfflinePlaylists.artwork(playlist),' in main
assert 'page.thumbnailUrl.takeUnless { OfflinePlaylists.isLikedPage(page.browseId) }' in detail
assert 'localBackgroundValueRetained(localPageScope, LocalSnapshotIdentity(rawSongs)) { LocalCollectionFacts.fromSongs(rawSongs) }' in detail
assert 'val localFacts = if (localArtist && page.songs is UiState.Success)' in detail
assert 'text = stringResource(R.string.wavefold_in_your_library)' in detail
assert 'wavefold_in_this_playlist' not in detail
for n in ['wavefold_liked_cover','wavefold_local_music_cover']:
    root=ET.parse(f'app/src/main/res/drawable/{n}.xml').getroot()
    assert root.tag=='vector'
    assert len(root.findall('.//path'))>=2
print('Library card, original local screen, heart artwork, no changes to stored lists, and local info wiring verified')
PY
