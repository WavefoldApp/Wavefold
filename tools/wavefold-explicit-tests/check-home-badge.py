from pathlib import Path
root=Path(__file__).resolve().parents[2]
local=(root/'app/src/main/java/com/music/bitchord/ui/screens/LocalHomeScreen.kt').read_text()
shared=root/'sharedUi/src/jvmSharedMain/kotlin/com/music/bitchord/ui'
home=(shared/'screens/HomeScreen.kt').read_text()
picks=(shared/'screens/TopPicksShelf.kt').read_text()
songtext=(shared/'components/SongText.kt').read_text()
assert 'Text(song.title, style = MaterialTheme.typography.titleSmall' in local
assert 'ExplicitHomeSubtitle(song.artist, song.isExplicit == true' in local
assert 'ExplicitContentTitle(' not in local
assert 'badgeOnSubtitle = true' in home and 'badgeOnSubtitle: Boolean = false' in home
assert 'ShelfCardLabels(item, isPinned, badgeOnSubtitle = false)' in home
assert 'if (item.isExplicit == true && !badgeOnSubtitle)' in home
assert 'ExplicitHomeSubtitle(displaySubtitle, badgeOnSubtitle && item.isExplicit == true' in home
assert 'ExplicitHomeSubtitle(text.subtitle, explicit' in picks and 'explicit && text.subtitle.isBlank()' in picks
assert 'if (compact) 8.sp else BADGE_LETTER_SIZE' in songtext
assert 'explicit &&' not in songtext.split('fun ExplicitSongTitle(')[1].split('fun ExplicitContentTitle(')[0]
assert 'ExplicitBadge(badgeColor)' in songtext.split('fun ExplicitSongTitle(')[1].split('fun ExplicitContentTitle(')[0]
print('PASS: isolated Home card title/subtitle layout, compact badge, list/player badge preserved.')

detail=(root/'app/src/main/java/com/music/bitchord/ui/screens/DetailScreen.kt').read_text()
main=(root/'app/src/main/java/com/music/bitchord/MainActivity.kt').read_text()
photo=(root/'app/src/main/java/com/music/bitchord/ui/components/LocalArtistPhoto.kt').read_text()
bar=(root/'app/src/main/java/com/music/bitchord/ui/components/FrostedTopBar.kt').read_text()
assert 'LocalArtistPhotoButton' not in detail
assert 'LocalGroups.isArtist(detail.browseId) && detailActiveShelf == null' in main
assert main.index('LocalArtistPhotoButton(detail.browseId)') < main.index('if (!isReleaseDetail) TopBarAccountButton(')
assert 'animateContentSize' in bar and 'ArtworkPageActions' in bar
assert 'background(Color.Black' not in photo and 'val portrait = rememberLocalArtistArtwork(browseId)' in photo
assert 'LocalArtistArtwork.save(context,browseId,uri)' in photo and 'LocalArtistArtwork.remove(context,browseId)' in photo
print('PASS: artist editor routes into existing animated top-bar pill; independent overlay removed; local image actions preserved.')
