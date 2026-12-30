from pathlib import Path
root=Path(__file__).resolve().parents[2]/'app/src/main/java/app/wavefold/player'
store=(root/'data/OfflinePlaylists.kt').read_text()
main=(root/'MainActivity.kt').read_text()
queue=(root/'ui/components/QueuePlaylistPicker.kt').read_text()
vm=(root/'ui/MainViewModel.kt').read_text()
assert 'allowsManualAdd: Boolean get() = !isLiked && !isProtectedCollection' in store
assert 'playlist.id !in ids || !playlist.allowsManualAdd' in store
assert 'playlist.copy(songs = playlist.songs + fresh)' in store
assert main.count('offlinePlaylists.filter { it.allowsManualAdd }') == 2
assert queue.count('filter { it.allowsManualAdd }') == 2
assert 'if (!local.allowsManualAdd) return AddOutcome.FAILED' in vm
assert 'OfflinePlaylists.toggleLike(song)' in main
assert 'if (nowLiked) listOf(song.stored()) + rest else rest' in store
print('PASS: favorites stay in library and can enter only through the like action; all picker and store gates wired')
