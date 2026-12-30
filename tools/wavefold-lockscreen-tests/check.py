"""The app uses Android's system media controls, no overlay Activity."""
from pathlib import Path
import re
r=Path(__file__).resolve().parents[2]
p=r/'app/src/main/java/app/wavefold/player'
manifest=(r/'app/src/main/AndroidManifest.xml').read_text()
settings=(p/'data/settings/AppSettings.kt').read_text()
sheet=(p/'ui/screens/SettingsSheet.kt').read_text()
service=(p/'playback/PlaybackService.kt').read_text()
assert 'LockScreenActivity' not in manifest and 'SYSTEM_ALERT_WINDOW' not in manifest
assert not list((p/'ui/lockscreen').glob('*.kt'))
assert 'lockScreenPlayer' not in settings and 'KEY_LOCK_SCREEN_' not in settings
assert 'SettingsCategory.LOCK_SCREEN' not in sheet and 'R.string.lock_screen' not in sheet
assert 'screenStateReceiver' not in service and 'LockScreenController' not in service
assert 'MediaSessionService' in service and 'ic_notification_logo' in service and 'notificationButtons(' in service
assert 'androidx.media3.session.MediaSessionService' in manifest
assert not (r/'sharedUi/src/androidMain/kotlin/app/wavefold/player/ui/player/LockScreenNowPlaying.kt').exists()
for f in (r/'app/src/main/res').glob('values*/strings*.xml'):
    assert not re.search(r'<string name="lock_screen(?:_|")',f.read_text())
print('PASS: custom lock screen, options, overlay permission and screen receiver removed; media session/notification retained.')
