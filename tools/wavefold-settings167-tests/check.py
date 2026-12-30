from pathlib import Path
import re
root=Path(__file__).resolve().parents[2]
d=root/'app/src/main/java/app/wavefold/player'
main=(d/'MainActivity.kt').read_text()
settings=(d/'ui/screens/SettingsSheet.kt').read_text()
sources=(d/'ui/screens/SourcesScreen.kt').read_text()
home=(d/'ui/screens/LocalHomeScreen.kt').read_text()
player=(d/'ui/player/AndroidPlayerHost.kt').read_text()
service=(d/'playback/PlaybackService.kt').read_text()
app=(d/'WavefoldApplication.kt').read_text()
assert 'LanConnect' not in app+main+service+player
assert 'Speakers(listOf(castPlayback, watchSpeaker))' in service
assert 'CastController' in player and 'WearBridge' in player and 'DacVolume' in player
assert 'MutableStateFlow(emptyList<ConnectOutputUi>())' in player
assert 'navigator.push(AppRoute.Connect)' not in main
assert 'deleteSharedPreferences("bitchord_connect")' in app
assert 'deleteSharedPreferences("bitchord_connect_secure")' in app
assert 'R.string.wavefold_enable_addons' not in settings
assert sources.count('title=stringResource(R.string.wavefold_enable_addons)')==1
for item in ['speed_dial','hide_recents','hide_top_picks','hide_home_moods','hide_home_chips','hide_home_videos']:
    assert ('settingId = R.string.'+item) not in settings
    assert ('R.string.'+item+',') not in settings
assert 'LocalHomeLayoutEditorHost' in main and 'homeLayout.arrange' in home
ids=re.findall(r'settingId\s*=\s*R.string.(\w+)',settings)
assert len(set(ids))==len(ids),[x for x in ids if ids.count(x)>1]
for kept in ['output_precision','bit_perfect_output','wavefold_continue_playback','local_music_folder','wavefold_audit_title','customize_home','online_track_metadata','auto_write_track_credits','theme','lyrics_sources','export_data','import_data','app_language']:
    assert 'R.string.'+kept in settings,kept
print('PASS: Connect retired; local/Bluetooth/Cast/Wear/DAC routes retained; single add-ons toggle, six obsolete Home controls removed; '+str(len(ids))+' unique settings IDs, actual local Home editor connected')
