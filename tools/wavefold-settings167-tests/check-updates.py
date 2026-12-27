from pathlib import Path
import xml.etree.ElementTree as E

root=Path(__file__).resolve().parents[2]
app=root/'app/src/main'
src=app/'java/com/music/bitchord'
checker=(src/'data/AppUpdateChecker.kt').read_text()
assert 'https://api.github.com/repos/WavefoldApp/Wavefold/releases?per_page=30' in checker
assert 'TeamBitChord/BitChord' not in checker and 'kushagrasinghx/BitChord' not in checker
assert 'verifyInstalledIdentity(context, target)' in checker
assert 'digest != null && Regex("sha256:' in checker and 'url == "$RELEASES_URL/download/$tag/$name"' in checker
assert 'BuildConfig.APPLICATION_ID == PHONE_PACKAGE' in checker
assert 'AppUpdateChecker.check()' in (src/'ui/MainViewModel.kt').read_text()
screen=(src/'ui/screens/WavefoldUpdatesScreen.kt').read_text()
assert 'AppUpdateChecker.REPOSITORY_URL' in screen and 'AppUpdateChecker.RELEASES_URL' in screen
assert 'scope.launch { AppUpdateChecker.check() }' in screen
assert 'onOpenUpdate' in screen
settings=(src/'ui/screens/SettingsSheet.kt').read_text()
assert 'subtitle = stringResource(R.string.wavefold_update_source), onClick = onUpdates' in settings
main=(src/'MainActivity.kt').read_text()
assert 'onUpdates = { navigator.push(AppRoute.Updates) }' in main
assert 'WavefoldUpdatesScreen(contentPadding = listPadding' in main
base=E.parse(app/'res/values/strings_wavefold_updates.xml').getroot()
keys={el.attrib['name'] for el in base}
files=list((app/'res').glob('values*/strings_wavefold_updates.xml'))
assert len(files)==25 and len(keys)==9
for f in files:
    assert {x.attrib['name'] for x in E.parse(f).getroot()}==keys,f
print("PASS: official repository only, verified APK flow, navigation, auto/manual check, 25 localized resources")
