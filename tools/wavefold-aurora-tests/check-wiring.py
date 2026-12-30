from pathlib import Path
from xml.etree import ElementTree as ET
root = Path(__file__).resolve().parents[2]
app = root / 'app/src/main/java/app/wavefold/player'
shared = root / 'sharedUi/src/jvmSharedMain/kotlin/app/wavefold/player/ui'
main = (app / 'MainActivity.kt').read_text()
search = (app / 'ui/screens/AuroraSearchScreen.kt').read_text()
catalog = (app / 'data/AuroraSearchCatalog.kt').read_text()
player = (shared / 'player/NowPlayingScreen.kt').read_text()
theme = (app / 'ui/theme/Theme.kt').read_text()
assert 'TAB_SEARCH -> if (searchSource == SearchSource.LIBRARY)' in main
assert 'AuroraSearchScreen(' in main and 'else SearchScreen(' in main
assert 'withContext(Dispatchers.Default)' in search and 'SearchHistory.recordLocalQuery' in search
assert 'LocalGroups.albumsOf("local:all", rows, emptyList())' in catalog
assert 'LocalReleaseKind.classifyRelease(release.songs)' in catalog
assert 'PlaybackQualityLabel(' not in player
assert 'val hidePlayerHandle by' in player and 'if (!hidePlayerHandle)' in player
assert 'val fullBleedArt by PlayerSettings.fullBleedArtwork' in player
assert 'position = player.position, durationMs = player.durationMs' in main
assert '0xFF161217' in theme and '0xFFFAF3EA' in theme
assert 'WavefoldOptionsDialog(' in (app/'ui/components/LocalPlaylistEditor.kt').read_text()
res = root / 'app/src/main/res'
keys = {'aurora_search_all', 'aurora_search_hint', 'aurora_search_explore', 'aurora_search_best'}
files = sorted(res.glob('values*/strings_aurora.xml'))
assert len(files) == 25, len(files)
for file in files:
    assert {x.get('name') for x in ET.parse(file).getroot()} == keys, file
print(f'PASS: Aurora local search, full release classification, two themes, player settings, 25 locale files')
