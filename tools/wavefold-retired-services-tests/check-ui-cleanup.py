from pathlib import Path
root = Path(__file__).resolve().parents[2]
app = root / 'app/src/main/java/app/wavefold/player'
shared = root / 'sharedUi/src/jvmSharedMain/kotlin/app/wavefold/player/ui'
for path in ['auth/YtMusicLoginScreen.kt', 'ui/components/AccountChannelDialog.kt',
             'ui/components/AccountProfileSelector.kt', 'data/sources/YouTubeSource.kt', 'data/innertube/PlaybackTracker.kt']:
    assert not (app / path).exists(), path
assert 'WebSessionMode' not in (app / 'MainActivity.kt').read_text()
service = (app / 'playback/PlaybackService.kt').read_text()
assert 'PlaybackTracker' not in service and 'ListeningRecorder.onSample' in service and 'scrobbleManager?.onSongStop()' in service
assert 'offerConnection' not in (app / 'ui/onboarding/OnboardingScreen.kt').read_text()
assert 'R.string.prefer_music_only' not in (app / 'ui/screens/SettingsSheet.kt').read_text()
for resource in list((root/'app/src/main/res').glob('values*/strings*.xml')) + list((root/'sharedUi/src/commonMain/composeResources').glob('values*/strings*.xml')):
    assert 'youtube' not in resource.read_text().casefold(), resource
control = (shared / 'components/PillSegmentedControl.kt').read_text()
assert 'Row(Modifier.padding(horizontal = TRACK_PADDING))' in control
assert 'horizontalScroll(scroll, overscrollEffect = null)' in control
assert 'geometry.centeredOffset(selected)' in control
assert '.atX(' not in control
print('PASS: retired sign-in screens and strings absent; measured segments use bounded scroll, no stretch.')
