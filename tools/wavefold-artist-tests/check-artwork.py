from pathlib import Path
r=Path(__file__).resolve().parents[2]
d=r/'app/src/main/java/app/wavefold/player'
store=(d/'data/LocalArtistArtwork.kt').read_text()
ui=(d/'ui/components/LocalArtistPhoto.kt').read_text()
detail=(d/'ui/screens/DetailScreen.kt').read_text()
folder=(d/'ui/screens/LocalFolder.kt').read_text()
picker=(d/'ui/components/ArtistPickerDialog.kt').read_text()
main=(d/'MainActivity.kt').read_text()
assert 'LocalPlaylistCovers.copy(context,SCOPE,uri)' in store
assert 'putString(key,owned).commit()' in store
assert store.index('putString(key,owned).commit()') < store.index('previous?.let { LocalPlaylistCovers.discard')
assert 'remove(key).commit()' in store
assert 'ActivityResultContracts.GetContent()' in ui and 'IosMenuContents' in ui
assert 'Dispatchers.IO' in ui and 'registerOnSharedPreferenceChangeListener' in ui
assert 'val localArtist = LocalGroups.isArtist(page.browseId)' in detail
assert 'if (localArtist && customArtistPhoto != null)' in detail
assert 'original.copy(thumbnailUrl=customArtistPhoto)' in detail
assert 'song.copy(thumbnailUrl = song.thumbnailUrl ?: page.thumbnailUrl' in detail
assert 'customPhoto ?: remember(group.songs)' in folder
assert 'rememberLocalArtistArtwork(artist.browseId) ?: portrait' in picker
assert 'imageUrl = customArtistArtwork ?: detailApple?.heroUrl ?: topDetail?.thumbnailUrl' in main
print('PASS: local artist photo selection, private copy/rollback, reset, listener, header, library/picker and palette.')
