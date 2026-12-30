from pathlib import Path
import xml.etree.ElementTree as ET
root = Path(__file__).resolve().parents[2]
app = root/'app/src/main/java/app/wavefold/player'
shared = root/'shared/src/jvmSharedMain/kotlin/app/wavefold/player/data'
ui = root/'sharedUi/src/jvmSharedMain/kotlin/app/wavefold/player/ui'
read = lambda p:p.read_text()
http=read(shared/'Http.kt')
assert 'const val youtubeMusicEnabled = RetiredMusicServices.youtubeAvailable' in http
assert '.addInterceptor(retiredServicesGuard)' in http and '.addNetworkInterceptor(retiredServicesGuard)' in http
assert 'RetiredMusicServices.blocks(host)' in http
assert 'Music service no longer supported' in read(shared/'YtMusicRepository.kt')
registry=read(app/'data/sources/SourceRegistry.kt')
assert 'val next = candidate.filterNot { it.kind == SourceKind.YOUTUBE }' in registry
assert 'private val BUILT_IN_KINDS = listOf(SourceKind.JIOSAAVN)' in registry
assert 'SourceKind.YOUTUBE -> error("Retired music service")' in registry
assert 'configs.filter { it.kind != SourceKind.YOUTUBE' in registry
settings=read(app/'data/settings/AppSettings.kt')
assert 'spotifySpdcToken.value = ""' in settings
assert 'disableSpotifyCanvas.value = true' in settings
assert 'prioritizeSpotifyCanvas.value = false' in settings
startup=read(app/'WavefoldApplication.kt')
assert 'SpotifyToken.init' not in startup and 'SpotifyLibrary.auth' not in startup
assert 'AndroidStreamHooks.initInnerTubeX' not in startup
assert 'Innertube.cookie = null' in startup and 'Innertube.cookie = restoredSession' not in startup
main=read(app/'MainActivity.kt')
vm=read(app/'ui/MainViewModel.kt')
lib=read(ui/'screens/LibraryScreen.kt')
assert 'AppRoute.Spotify' not in main and 'SpotifyImportAlert(' not in main
assert 'onImportSpotifyPlaylist' not in lib and 'onImportSpotifyPlaylist' not in main
assert 'onOpenSpotify' not in read(app/'ui/screens/AccountAndScrobblingScreen.kt')
assert 'integrate_spotify_canvas' not in read(app/'ui/screens/SettingsSheet.kt')
assert 'SpotifyCanvas.search(' not in read(app/'data/canvas/CanvasRepository.kt')
lyrics=read(shared/'lyrics/LyricsSource.kt')
for name in ['YOUTUBE_TRANSCRIPT','YOUTUBE_MUSIC']:
    assert 'hidden = true' in lyrics.split(name+'(')[1].split('),')[0]
assert 'LyricsSource.YOUTUBE_TRANSCRIPT, LyricsSource.YOUTUBE_MUSIC -> null' in read(shared/'lyrics/LyricsRepository.kt')
assert 'openSpotifyPage(' not in vm
assert 'if (browseId.startsWith("spotify:playlist:")) return' in vm
assert 'val songs = (if (knownPlayable) allSongs else allSongs.filter' in main
assert 'playableWithoutRetiredServices' in main and 'Downloads.saved.value.containsKey(song.videoId)' in main
manifest=ET.parse(root/'app/src/main/AndroidManifest.xml')
ns='{http://schemas.android.com/apk/res/android}'
assert not any(x.get(ns+'host') in ('music.youtube.com','youtu.be','open.spotify.com') for x in manifest.iter('data'))
link=read(app/'playback/MusicLink.kt')
assert 'fun parse(uri: Uri): LinkRequest? = null' in link
assert 'LinkRequest.LocalFile(uri) else null' in link
assert 'MediaStore.INTENT_ACTION_MEDIA_PLAY_FROM_SEARCH' in link
service=read(app/'playback/PlaybackService.kt')
assert 'return offlineMatches(safeQuery).map { SearchResult.Track(it) }' in service
assert 'val recent = autoLocalRecents()' in service and 'val localCards = autoLocalPlaylistCards()' in service
assert 'val songs = autoLocalPlaylistSongs(OfflinePlaylists.PREFIX + OfflinePlaylists.LIKED_ID)' in service
assert 'if (!SourceRegistry.youtubeEnabled) return' in service
assert 'LocalPlaylistStore.getPlaylist(id)' in service and 'Downloads.verifiedSavedUri(song.videoId)' in service
assert 'onToggleAutoplay = null' in main and 'onStartRadio = null' in main
assert 'replay = {\n                                        LibraryReplayEntry(' not in main
assert 'LibraryReplayEntry' not in main
print('PASS: retired service network/registry/auth/manifest gates; UI, local voice/Auto, downloaded and legacy playlist preservation; library Replay cards removed.')
