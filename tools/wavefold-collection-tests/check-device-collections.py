from pathlib import Path
from xml.etree import ElementTree as ET
root=Path(__file__).resolve().parents[2]
base=root/'app/src/main/java/app/wavefold/player'
main=(base/'MainActivity.kt').read_text()
lib=(base/'ui/screens/LibraryPhoneParts.kt').read_text()
vm=(base/'ui/MainViewModel.kt').read_text()
detail=(base/'ui/screens/DetailScreen.kt').read_text()
shared=root/'sharedUi/src/jvmSharedMain/kotlin/app/wavefold/player/ui'
home=(shared/'screens/HomeScreen.kt').read_text()
covers=(shared/'components/BuiltInPlaylistCovers.kt').read_text()
assert 'val automaticLocalMusicCards = listOf(' in main and 'automaticLocalMusicCards + ownPlaylistCards + smartCards + localPlaylistItems' in main
assert 'if (appForeground && selectedTab == TAB_LIBRARY) viewModel.loadLibrarySongs()' in main
assert 'deviceItems = if (savedDownloads.isNotEmpty()) libraryDeviceItems(downloadedReleases, downloadedMusicCount) else emptyList()' in main
links=lib[lib.index('fun libraryLinks('):lib.index('fun libraryDeviceItems(')]
assert '"local:all"' not in links and '"local:downloads"' not in links
assert 'return listOf(downloads) + downloadedReleases.map' in lib
assert 'pluralStringResource(R.plurals.song_count_plural, it, it)' in lib
assert 'val downloadedMusicCount by produceState<Int?>' in main and 'uniqueDownloadCount(savedDownloads)' in main and 'withContext(Dispatchers.Default)' in main
assert 'val automaticLocalCover = page.browseId == "local:all"' in detail and 'val automaticDownloadsCover = page.browseId == "local:downloads"' in detail
assert 'LocalMusicCollectionCover(Modifier.matchParentSize())' in detail and 'DownloadsCollectionCover(Modifier.matchParentSize())' in detail
assert '"local:all", "local:offline:liked" -> {' in home
assert 'if (custom != null)' in home
assert 'else if (item.browseId == "local:all") LocalMusicCollectionCover' in home
assert 'else LikedMusicCollectionCover' in home and '"local:downloads" -> DownloadsCollectionCover' in home
assert 'val customCover = app.wavefold.player.data.LocalPlaylistCovers.url' in detail
assert 'if (customCover != null)' in detail
assert 'BuiltinCollectionArtwork.set(context, id, cover)' in main
store=(base/'data/BuiltinCollectionArtwork.kt').read_text()
assert 'private val allowed = setOf(LOCAL, LIKED)' in store and 'if (!supports(id)) return false' in store
assert 'LocalPlaylistCovers.url(context, SCOPE, filename) == null' in store
assert 'if (filename == null) remove(id)' in store
assert 'coverOnly = true' in main
assert 'trackKey = "local:downloads"' in covers and 'WavefoldIcons.Download' in covers and 'continuous = false' in covers
assert 'thumbnailUrl = thumbnailUrl.takeUnless { deviceSubtitle != null }' in vm and 'subtitle = deviceSubtitle ?: subtitle' in vm
assert 'isDevice -> LocalFolderTab.DEVICE' in main and 'selectable = isDownloads || isCache' in main
assert 'Downloads.getDownloadedSongs(context)' in vm and 'LocalMediaRepository.getLocalMusic(context)' in vm
assert 'id == "local:all" ||' in main
for n in ['wavefold_local_music_cover','wavefold_downloads_cover']:
 assert ET.parse(root/f'app/src/main/res/drawable/{n}.xml').getroot().tag=='vector'
print('Hybrid and local collection cards, no duplicate folder links, shared artwork/header, original local/download lists and count wiring passed')

library=(shared/'screens/LibraryScreen.kt').read_text()
assert 'onImportSpotifyPlaylist' not in main and 'onImportSpotifyPlaylist' not in library
assert 'SpotifyImportCollectionCover' not in library
assert home.count('artwork(Modifier.matchParentSize())') == 2
print('Spotify action removed; local and previously downloaded collections remain accessible')
