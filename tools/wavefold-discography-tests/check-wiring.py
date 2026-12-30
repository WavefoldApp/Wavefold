from pathlib import Path
from xml.etree import ElementTree as E
a=Path('app/src/main/java/app/wavefold/player')
s=(a/'data/DiscographyOrder.kt').read_text()
g=(a/'data/LocalGroups.kt').read_text()
d=(a/'ui/screens/DetailScreen.kt').read_text()
assert 'LocalMusicSort.DISCOGRAPHY -> sortedByDiscography()' in g
assert 'rawSongs.visibleSongs(hideExplicit).sortedForLibrary(folderSort)' in d
assert 'LocalReleaseKind.authoritative(song)' in s
assert 'LocalReleaseKind.SINGLE.name' in s and 'byType' in s
assert 'compareValues(a.dateKey, b.dateKey)' in s and 'compareValues(a.discNumber' in s
assert 'LocalAlbumCredit.resolve(ordered)' in s
assert 'LocalReleaseKind.classifyRelease(releaseTracks)' in d
assert 'val releaseTracks = (page.songs as? UiState.Success)?.data.orEmpty()' in d
assert 'LocalReleaseKind.EP -> stringResource(R.string.wavefold_release_ep)' in d
assert 'LocalReleaseKind.SINGLE -> stringResource(R.string.shelf_single)' in d
assert 'if (localRelease)' in d and 'null -> null' in d
assert 'localDateAddedSeconds' not in s and 'localDateModifiedSeconds' not in s
p=Path('app/src/main/res')
locs=list(p.glob('values*/strings_wavefold_discography.xml'))
assert len(locs)==25
for file in locs:
 assert E.parse(file).getroot().find("string[@name='sort_discography']") is not None
release_locs=list(p.glob('values*/strings_wavefold_artist_releases.xml'))
assert len(release_locs)==25
for file in release_locs:
 assert E.parse(file).getroot().find("string[@name='wavefold_release_ep']") is not None
 assert any(E.parse(f).getroot().find("string[@name='shelf_single']") is not None for f in file.parent.glob('*.xml'))
print('PASS: folder sort and shared edition header, all release types, date/disc ordering, 25 locale labels')
