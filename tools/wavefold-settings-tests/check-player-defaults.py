from pathlib import Path
root = Path(__file__).resolve().parents[2]
settings = (root/'app/src/main/java/app/wavefold/player/data/settings/AppSettings.kt').read_text()
for name, key, value in (
    ('hideVolumeBar','KEY_HIDE_VOLUME_BAR','true'),
    ('hidePlayerHandle','KEY_HIDE_PLAYER_HANDLE','true'),
    ('hideSongStatus','KEY_HIDE_SONG_STATUS','true'),
    ('animatedCanvas','KEY_ANIMATED_CANVAS','false'),
    ('disableArtistVideo','KEY_DISABLE_ARTIST_VIDEO','true'),
    ('showTotalDuration','KEY_SHOW_TOTAL_DURATION','true'),
    ('compactBarOnScroll','KEY_COMPACT_BAR_ON_SCROLL','true'),
    ('hapticFeedbackEnabled','KEY_HAPTIC_FEEDBACK','true'),
):
    assert f'val {name} = MutableStateFlow({value})' in settings
    assert f'{name}.value = prefs.getBoolean({key}, {value})' in settings
    assert f'prefs.edit().putBoolean({key}, value).apply()' in settings
print('PASS: new-install defaults are consistent before and after preferences load; explicit preferences still win.')
