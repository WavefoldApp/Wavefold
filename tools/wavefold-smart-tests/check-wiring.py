"""Source contract check; complements actual rule and Android build tests."""
from pathlib import Path
from xml.etree import ElementTree as ET
root = Path(__file__).resolve().parents[2]
app = root / 'app/src/main/java/app/wavefold/player'
store = (app / 'data/SmartPlaylists.kt').read_text()
local = (app / 'data/OfflinePlaylists.kt').read_text()
main = (app / 'MainActivity.kt').read_text()
vm = (app / 'ui/MainViewModel.kt').read_text()
editor = (app / 'ui/screens/SmartPlaylistScreen.kt').read_text()
library = (root / 'sharedUi/src/jvmSharedMain/kotlin/app/wavefold/player/ui/screens/LibraryScreen.kt').read_text()
for snippet in ['exportBackupJson', 'validateBackupJson', 'restoreBackupJson',
                'forEachMetadata', 'SmartSelection', 'ensureActive', 'evaluationGeneration']:
    assert snippet in store, snippet
assert 'SmartPlaylists.ID_PREFIX' in local and 'protectedId' in local
assert 'SmartPlaylists.get(browseId)' in local
assert 'ownPlaylistCards + smartCards + localPlaylistItems' in main
for snippet in ['SmartPlaylistsEffect(', 'SmartPlaylistEditor(', 'SmartPlaylists.delete(', 'SmartPlaylists.save(', 'onNewSmartPlaylist']:
    assert snippet in main, snippet
assert library.count('onNewSmartPlaylist = onNewSmartPlaylist') == 3
assert 'playlist.isSmart' in vm and 'SmartPlaylists.progress.value' in vm
assert 'clearListings()' in editor and 'LaunchedEffect(active' in editor
res = root / 'app/src/main/res'
base = {x.attrib['name'] for x in ET.parse(res/'values/strings_wavefold_smart.xml').getroot()}
for file in res.glob('values*/strings_wavefold_smart.xml'):
    names = [x.attrib['name'] for x in ET.parse(file).getroot()]
    assert set(names) == base and len(names) == len(base), file
assert all('http:' not in text and 'https:' not in text for text in [store, editor])
print(f'PASS: smart playlist wiring, backup hooks, cancellation, and {len(base)} resource keys across localized files')
