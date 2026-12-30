from pathlib import Path
p=Path('app/src/main/java/app/wavefold/player')
detail=(p/'ui/screens/DetailScreen.kt').read_text()
groups=(p/'data/LocalGroups.kt').read_text()
assert 'it.owned && it.kind == kind' in detail
assert 'localAlbumCards.filterNot { it.owned }' in detail
assert 'title=appearsTitle' in detail
assert 'localAlbumCards.count { it.owned && it.kind == LocalReleaseKind.ALBUM }' in detail
assert 'LocalAlbumCredit.resolve(songs)?.display.orEmpty()' in detail
assert 'LocalAlbumCredit.resolve(entire)' in groups and 'libraryByAlbum' in groups
assert 'owned=credit?.owns(name)==true' in groups
print("PASS: own releases, appearances, album summary, header credits and full-library identity wired.")
session=(p/'playback/StableSessionPlayer.kt').read_text()
service=(p/'playback/PlaybackService.kt').read_text()
connection=(p/'playback/PlayerConnection.kt').read_text()
assert 'nowPlayingMetadata(p.mediaMetadata)' in session
assert 'QueueOrderTimeline(timeline, artwork,' in session
assert 'refreshPresentation()' in service and 'systemNowPlayingMetadata(metadata: MediaMetadata)' in service
assert 'notificationAdvisoryTitle(' not in service
assert 'base.buildUpon().setArtist(artist).build()' in service
assert 'setTitle(display)' not in service
assert 'player?.currentMediaItem?.let { AdvisoryTrackKey(it) } != key' in service
assert '.setTitle(title)' in connection and 'localAlbumArtist = mediaMetadata.albumArtist' in connection
print("PASS: system card presentation separated from raw track titles, refresh guarded by track identity.")
