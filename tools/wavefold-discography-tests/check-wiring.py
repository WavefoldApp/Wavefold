from pathlib import Path
from xml.etree import ElementTree as E
a=Path('app/src/main/java/com/music/bitchord')
s=(a/'data/DiscographyOrder.kt').read_text()
g=(a/'data/LocalGroups.kt').read_text()
d=(a/'ui/screens/DetailScreen.kt').read_text()
assert 'LocalMusicSort.DISCOGRAPHY -> sortedByDiscography()' in g
assert 'rawSongs.visibleSongs(hideExplicit).sortedForLibrary(folderSort)' in d
assert 'LocalReleaseKind.stored(song.localReleaseType)' in s
assert 'LocalReleaseKind.fromTitle(song.albumName)' in s
assert 'LocalReleaseKind.SINGLE.name' in s and 'byType' in s
assert 'compareValues(a.date, b.date)' in s and 'compareValues(a.discNumber' in s
assert 'LocalAlbumCredit.resolve(ordered)' in s
assert 'localDateAddedSeconds' not in s and 'localDateModifiedSeconds' not in s
p=Path('app/src/main/res')
locs=list(p.glob('values*/strings_wavefold_discography.xml'))
assert len(locs)==25
for file in locs:
 assert E.parse(file).getroot().find("string[@name='sort_discography']") is not None
print('PASS: existing local folder sort, all release types, date/disc ordering, 25 locale labels')
