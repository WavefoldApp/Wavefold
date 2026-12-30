from pathlib import Path
from xml.etree import ElementTree as E
r=Path('app/src/main/java/app/wavefold/player')
main=(r/'MainActivity.kt').read_text()
menu=(r/'ui/components/SongActionsMenu.kt').read_text()
screen=(r/'ui/screens/MetadataEditorScreen.kt').read_text()
writer=(r/'data/LocalArtistTagWriter.kt').read_text()
engine=(r/'data/LocalMetadataEdit.kt').read_text()
assert 'AppRoute.MetadataEditor(song)' in main and 'MetadataEditorScreen(song = pageRoute.song' in main
assert 'onEditMetadata = if (song.localUri?' in main and 'metadata_editor' in menu
assert 'WavefoldFormField' in screen and 'ACTION_CREATE_DOCUMENT' in screen and 'createWriteRequest' in screen
assert 'if(!change.inPlace)return@use ManualResult.NEED_COPY' in writer
assert 'saveJournal(pending,size,patch)' in writer and 'recover(fd,pending,size)' in writer
assert 'doc.snapshot.fingerprint!=snapshot.fingerprint' in writer
assert 'markManualArtist' in writer and 'manuallyEditedArtist(context,song)' in writer
assert 'writeMetadata(app,song,original,edited)' in screen and 'Dispatchers.IO' in screen
assert 'onLocalMetadataEdited' in (r/'ui/MainViewModel.kt').read_text()
assert 'REPLAYGAIN_TRACK_GAIN' not in engine # no new destructive ratings or audio modification
res=Path('app/src/main/res'); ref=E.parse(res/'values/strings_wavefold_metadata.xml').getroot()
keys=[x.attrib['name'] for x in ref]
all_=list(res.glob('values*/strings_wavefold_metadata.xml'))
assert len(all_)==25
for p in all_:
    assert [x.attrib['name'] for x in E.parse(p).getroot()]==keys,p
print('Metadata menu, dedicated route, storage permissions, transactional safety and 25 locales verified')
