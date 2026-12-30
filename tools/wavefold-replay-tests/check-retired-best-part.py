from pathlib import Path
root=Path(__file__).resolve().parents[2]
app=root/'app/src/main/java/app/wavefold/player'
player=root/'sharedUi/src/jvmSharedMain/kotlin/app/wavefold/player/ui/player'
assert not (app/'ui/replay/year/BestPart.kt').exists()
assert not (app/'ui/replay/year/BestParts.kt').exists()
for p in [player/'PlayerControls.kt',player/'NowPlayingScreen.kt',player/'PlayerHost.kt',app/'ui/player/AndroidPlayerHost.kt',app/'data/settings/AppSettings.kt',app/'ui/screens/SettingsSheet.kt',app/'ui/replay/year/ReplayYearStories.kt']:
    assert 'BestPart' not in p.read_text() and 'show_best_part' not in p.read_text(), p
audio=(app/'ui/replay/year/ReplayYearAudio.kt').read_text()
stories=(app/'ui/replay/year/ReplayYearStories.kt').read_text()
assert 'Downloads.verifiedSavedUri' in audio and 'AudioCache.opusShareSource' not in audio
assert 'player.clipFor(it, 0L)' in stories and 'player.prime' in stories
print('PASS: Best Part removed from player, settings, host and Recap lookup; Recap plays local excerpts.')
