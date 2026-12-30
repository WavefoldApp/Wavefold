from pathlib import Path
root=Path(__file__).resolve().parents[2]
local=(root/'app/src/main/java/app/wavefold/player/ui/screens/LocalHomeScreen.kt').read_text()
shared=root/'sharedUi/src/jvmSharedMain/kotlin/app/wavefold/player/ui'
home=(shared/'screens/HomeScreen.kt').read_text()
picks=(shared/'screens/TopPicksShelf.kt').read_text()
songtext=(shared/'components/SongText.kt').read_text()
assert 'Text(song.title, color = colors.onSurface, style = MaterialTheme.typography.headlineMedium' in local
assert 'ExplicitBadge(' not in home+local+picks+songtext
assert 'notificationAdvisoryTitle(' not in (root/'app/src/main/java/app/wavefold/player/playback/PlaybackService.kt').read_text()
assert 'isExplicit = null, localReleaseExplicit = null' in (root/'app/src/main/java/app/wavefold/player/data/LocalMediaRepository.kt').read_text()
print('PASS: local Home does not classify or decorate explicit content.')

detail=(root/'app/src/main/java/app/wavefold/player/ui/screens/DetailScreen.kt').read_text()
main=(root/'app/src/main/java/app/wavefold/player/MainActivity.kt').read_text()
photo=(root/'app/src/main/java/app/wavefold/player/ui/components/LocalArtistPhoto.kt').read_text()
bar=(root/'app/src/main/java/app/wavefold/player/ui/components/FrostedTopBar.kt').read_text()
assert 'LocalArtistPhotoButton' not in detail
assert 'LocalGroups.isArtist(detail.browseId) && detailActiveShelf == null' in main
assert main.index('LocalArtistPhotoButton(detail.browseId)') < main.index('if (!isReleaseDetail && detail?.type != BrowseType.ARTIST && detail?.browseId != "local:all") TopBarAccountButton(')
assert 'animateContentSize' in bar and 'ArtworkPageActions' in bar
assert 'background(Color.Black' not in photo and 'val portrait = rememberLocalArtistArtwork(browseId)' in photo
assert 'LocalArtistArtwork.save(context,browseId,uri)' in photo and 'LocalArtistArtwork.remove(context,browseId)' in photo
print('PASS: artist editor routes into existing animated top-bar pill; independent overlay removed; local image actions preserved.')
