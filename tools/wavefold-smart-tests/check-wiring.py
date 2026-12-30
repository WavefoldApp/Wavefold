"""The retired smart playlist stays readable for legacy backup only."""
from pathlib import Path
root = Path(__file__).resolve().parents[2]
app = root / 'app/src/main/java/app/wavefold/player'
store = (app / 'data/SmartPlaylists.kt').read_text()
local = (app / 'data/OfflinePlaylists.kt').read_text()
main = (app / 'MainActivity.kt').read_text()
vm = (app / 'ui/MainViewModel.kt').read_text()
library = (root / 'sharedUi/src/jvmSharedMain/kotlin/app/wavefold/player/ui/screens/LibraryScreen.kt').read_text()
assert all(x in store for x in ('exportBackupJson', 'validateBackupJson', 'restoreBackupJson', 'definitions_json'))
assert 'fun evaluate(' not in store and 'fun save(' not in store
assert 'SmartPlaylists.isPage(browseId)) return null' in local
assert 'SmartPlaylistEditor' not in main and 'SmartPlaylistsEffect' not in main and 'smartCards' not in main
assert 'onNewSmartPlaylist' not in library and 'SmartPlaylists.progress' not in vm
assert not (app / 'ui/screens/SmartPlaylistScreen.kt').exists()
assert not (app / 'data/SmartTrackMetadataRepository.kt').exists()
assert 'SmartPlaylists.restoreBackupJson' in (app / 'data/backup/FullLocalBackup.kt').read_text()
print('PASS: smart playlist UI and evaluator removed; legacy backup definitions preserved.')
