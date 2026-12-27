from pathlib import Path
import xml.etree.ElementTree as ET
from collections import Counter
import re
root=Path('app/src/main/java/com/music/bitchord')
main=(root/'MainActivity.kt').read_text(); route=(root/'ui/navigation/AppNavigator.kt').read_text()
vm=(root/'ui/MainViewModel.kt').read_text(); menu=(root/'ui/components/BrowseActionsMenu.kt').read_text()
screen=(root/'ui/screens/MetadataEditorScreen.kt').read_text(); writer=(root/'data/LocalArtistTagWriter.kt').read_text()
assert 'data class BatchMetadataEditor' in route and 'pageRoute is AppRoute.BatchMetadataEditor' in main
assert 'onSaved = viewModel::onLocalMetadataEditedBatch' in main and 'fun onLocalMetadataEditedBatch' in vm
assert 'onEditBatchMetadata = if (' in main and 'target.browseId?.startsWith("local:") == true' in main and 'target.browseId != "local:all"' in main
assert 'distinctBy { it.localUri }' in main and 'onEditBatchMetadata?.let' in menu
assert 'previewBatchMetadata(app,song,values)' in screen and 'execute(ready)' in screen and 'writeBatchMetadata(app,item,values)' in screen
assert 'Dispatchers.IO+NonCancellable' in screen and 'publishBatchMetadata(app,saved)' in screen
assert 'item.confirmedFields!=values' in writer and 'publish=false' in writer
assert 'snapshot.fingerprint' in writer
p=Path('app/src/main/res')
files=sorted(p.glob('values*/strings_wavefold_metadata.xml'))
default={e.attrib['name']: e.text for e in ET.parse(p/'values/strings_wavefold_metadata.xml').getroot() if e.attrib.get('name','').startswith('metadata_batch_')}
assert len(default)==13 and len(files)==25
for f in files:
 seen={e.attrib['name']:e.text for e in ET.parse(f).getroot() if e.attrib.get('name','').startswith('metadata_batch_')}
 assert seen.keys()==default.keys(),f
 for k,v in seen.items(): assert Counter(re.findall(r'%\d+\$[sd]',v))==Counter(re.findall(r'%\d+\$[sd]',default[k])), (f,k)
print('Batch route, local-only scope, confirmed edits, native writer, single reindex and 25 locale keys verified')
