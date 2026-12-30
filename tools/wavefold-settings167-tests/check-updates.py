from pathlib import Path
import xml.etree.ElementTree as E

root=Path(__file__).resolve().parents[2]
app=root/'app/src/main'
src=app/'java/app/wavefold/player'
checker=(src/'data/AppUpdateChecker.kt').read_text()
assert 'https://api.github.com/repos/WavefoldApp/Wavefold/releases?per_page=30' in checker
assert 'TeamBitChord/BitChord' not in checker and 'kushagrasinghx/BitChord' not in checker
assert 'verifyInstalledIdentity(context, target)' in checker
assert 'digest != null && Regex("sha256:' in checker and 'url == "$RELEASES_URL/download/$tag/$name"' in checker
assert 'BuildConfig.APPLICATION_ID == PHONE_PACKAGE' in checker
assert 'AppUpdateChecker.check(automatic = true)' in (src/'ui/MainViewModel.kt').read_text()
assert 'delay(120_000L)' in (src/'ui/MainViewModel.kt').read_text()
assert 'Cache-Control' in checker and 'invokeOnCancellation { call.cancel() }' in checker
assert 'AppUpdateChecker.init(this)' in (src/'WavefoldApplication.kt').read_text()
assert '.getString(CHANNEL_KEY, null)' in checker and '.putString(CHANNEL_KEY, channel.name)' in checker
assert 'UpdateChannel.BETA ->' in checker and 'UpdateChannel.EXPERIMENTAL ->' in checker
assert 'Build.SUPPORTED_ABIS.toList(), _channel.value' in checker
assert '!isNewer(version, current)' in checker and 'WavefoldReleaseVersion.parse' in checker
screen=(src/'ui/screens/WavefoldUpdatesScreen.kt').read_text()
assert 'AppUpdateChecker.REPOSITORY_URL' in screen and 'AppUpdateChecker.RELEASES_URL' in screen
assert 'scope.launch { AppUpdateChecker.check() }' in screen
assert 'onOpenUpdate' in screen
assert 'AppUpdateChecker.channel.collectAsStateWithLifecycle()' in screen
assert 'ChoiceGroup(' in screen and 'options = AppUpdateChecker.UpdateChannel.entries' in screen
assert 'AppUpdateChecker.selectChannel(context.applicationContext, selected)' in screen
settings=(src/'ui/screens/SettingsSheet.kt').read_text()
assert 'subtitle = stringResource(R.string.wavefold_update_source), onClick = onUpdates' in settings
main=(src/'MainActivity.kt').read_text()
assert 'onUpdates = { navigator.push(AppRoute.Updates) }' in main
assert 'WavefoldUpdatesScreen(contentPadding = listPadding' in main
assert 'AppUpdateChecker.startDownload(context, update)' in main
assert 'AppUpdateChecker.installApk(context, it.file, update)' in main
assert '_available.value != expected' in checker and '_download.value != DownloadState.Ready(file)' in checker
base=E.parse(app/'res/values/strings_wavefold_updates.xml').getroot()
keys={el.attrib['name'] for el in base}
files=list((app/'res').glob('values*/strings_wavefold_updates.xml'))
assert len(files)==25 and len(keys)==13
for f in files:
    assert {x.attrib['name'] for x in E.parse(f).getroot()}==keys,f
print("PASS: official repository only, verified APK flow, navigation, persisted Stable/Beta/Experimental channels, auto/manual check, 25 localized resources")
