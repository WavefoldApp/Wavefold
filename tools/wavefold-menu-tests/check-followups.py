from pathlib import Path
root = Path(__file__).resolve().parents[2]
app = root / 'app/src/main/java/app/wavefold/player'
act = (app / 'MainActivity.kt').read_text()
actions = (app / 'ui/components/SongActionsMenu.kt').read_text()
info = (app / 'ui/components/SongInfoDialog.kt').read_text()
artists = (app / 'ui/components/ArtistPickerDialog.kt').read_text()
popup = (app / 'ui/components/IosMenu.kt').read_text()
assert 'showingSongInfo' not in actions and 'onSongInfo()' in actions
assert 'songMenuFollowup = SongMenuFollowup(song)' in act
assert 'songMenuFollowup = SongMenuFollowup(song, credited)' in act
assert act.count('centered = true,') >= 2 and act.count('if (songMenuFollowup == null) {') == 2
assert 'artistPickerTarget' not in act and 'ArtistPickerDialog(' not in act
assert 'item = songMenuFollowup?.takeIf { followupFromPlayer }' in act
assert 'item = songMenuFollowup?.takeUnless { followupFromPlayer }' in act
assert 'iosMenuPanel(' in popup and 'if (centered) 340.dp else IosMenuWidth' in popup
assert 'Dialog(' not in info and 'Dialog(' not in artists
assert 'verticalScroll(rememberScrollState())' in info and 'verticalScroll(rememberScrollState())' in artists
assert 'val online = youtubeEnabled && !local' in info
assert 'if (online) value = SongInfoRepository.load(song)' in info
assert 'localReleaseDate' in info and 'trackNumber' in info and 'discNumber' in info
assert info.index('if (online) {') < info.index('R.string.song_info_views')
assert 'youtubeEnabled && song.localUri == null' in artists
assert 'IosMenuSeparator()' in info and 'IosMenuSeparator()' in artists
assert 'IosMenuRow(stringResource(R.string.done)' in info and 'IosMenuRow(stringResource(R.string.done)' in artists
print('PASS: player/page follow-up hosting, single surface, glass material, bounded scrolling and offline-only local rows.')
