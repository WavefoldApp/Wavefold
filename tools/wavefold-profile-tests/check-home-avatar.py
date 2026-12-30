from pathlib import Path
root=Path(__file__).resolve().parents[2]
app=root/'app/src/main/java/app/wavefold/player'
bar=(app/'ui/components/FrostedTopBar.kt').read_text()
main=(app/'MainActivity.kt').read_text()
icons=(root/'sharedUi/src/jvmSharedMain/kotlin/app/wavefold/player/ui/icons/WavefoldIcons.kt').read_text()
avatar=bar.split('fun TopBarAccountButton(',1)[1].split('/**',1)[0]
placeholder=avatar.split('} else {',1)[-1]
assert 'Icons.Rounded.Person' in placeholder and 'CircleShape' not in placeholder
assert '.background(' not in placeholder and '.thumbnailBorder(' not in placeholder
assert 'AsyncImage(' in avatar and '.clip(CircleShape)' in avatar
assert 'framed = !plainActions' in bar and 'if (framed) artworkPageSurface' in bar
assert 'plainActions = selectedTab == TAB_HOME && route == null' in main
assert 'localProfilePhoto == null' in main
assert 'LocalGroups.isArtist(browseId) -> Icons.Rounded.Person' in (app/'ui/screens/DetailScreen.kt').read_text()
assert 'onClick = onClick' in avatar and 'contentDescription = label' in placeholder
print('PASS: unframed Home avatar matching the artist placeholder; real photo, touch target and other page controls preserved.')
