from pathlib import Path
base=Path('app/src/main/java/app/wavefold/player')
repo=(base/'data/LocalMediaRepository.kt').read_text()
cat=(base/'data/LocalCatalogueAdvisory.kt').read_text()
vm=(base/'ui/MainViewModel.kt').read_text()
work=(base/'ui/screens/LocalLibraryWork.kt').read_text()
detail=(base/'ui/screens/DetailScreen.kt').read_text()
folder=(base/'ui/screens/LocalFolder.kt').read_text()
home=(base/'ui/screens/LocalHomeScreen.kt').read_text()
main=(base/'MainActivity.kt').read_text()
assert 'LocalTagDiskCache.read(context,song)' in repo and 'LocalTagDiskCache.write(context,pending)' in repo
assert 'awaitAll().flatten()' in repo and 'delay(5)' in repo
assert 'GAP_MS = 3100L' in cat and 'invokeOnCancellation { call.cancel() }' in cat
assert 'artistReleases(context,lead,quick,"US",budget)' in cat and 'albumIdsForLookup(album,lead,rows)' in cat
assert 'for (group in groups)' in cat and 'connectionChanges(getApplication<Application>())' in vm
assert 'previous == incoming' in vm and 'delay(750)' in vm
assert 'LocalCatalogueScanPlan.walk(' not in vm and 'catalogue.enrich(' not in vm and 'viewModel.onLocalCatalogueForeground()' in main
assert 'remember(scope) { mutableStateOf<T?>(null) }' in work and 'LaunchedEffect(scope, inputs.asList())' in work
assert 'localBackgroundValueRetained(localPageScope to hideExplicit' in detail
assert 'localBackgroundValueRetained(Triple(localPageScope, query, hideExplicit)' in detail
assert 'localBackgroundValueRetained(scope, LocalSnapshotIdentity(songs)' in folder
assert 'stableLocalTrackKeys(songs)' in folder
assert 'remember(homeScope)' in home and 'remember(available) { mutableStateOf' not in home
assert 'LocalGroups.artistDestinations(song,known)' in detail and 'LinkAnnotation.Clickable(' in detail
assert 'findUniqueArtistPageId(name)' in main
print('PASS: import, disk cache, throttling, cancellation, retained lists, scope reset and artist links wired into app.')
