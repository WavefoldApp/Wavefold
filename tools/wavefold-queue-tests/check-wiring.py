"""Static guards for Android entry points and user settings; on-device UI is separate."""
from pathlib import Path
root = Path(__file__).resolve().parents[2]
src = root / "app/src/main/java/app/wavefold/player"
settings = (src / "data/settings/AppSettings.kt").read_text()
service = (src / "playback/PlaybackService.kt").read_text()
sheet = (src / "ui/screens/SettingsSheet.kt").read_text()
last = (src / "playback/LastPlayed.kt").read_text()
bounded = (src / "playback/BoundedContextPersistence.kt").read_text()
backup = (src / "data/backup/PortableSettings.kt").read_text()

assert 'val continuePlayback = MutableStateFlow(true)' in settings
assert 'configureContinuePlayback(prefs.getBoolean(KEY_CONTINUE_PLAYBACK, true))' in settings
assert 'prefs.edit().putBoolean(KEY_CONTINUE_PLAYBACK, value).commit()' in settings
assert 'LastPlayed.setEnabled(value)' in settings and 'BoundedContextPersistence.setEnabled(value)' in settings
assert 'if (!value && ::prefs.isInitialized) clearImmediately()' in last
assert 'if (!value && ::prefs.isInitialized) clearImmediately()' in bounded
assert 'R.string.wavefold_continue_playback, R.string.auto_play_on_bluetooth_connection' in sheet
assert 'onCheckedChange = AppSettings::setContinuePlayback' in sheet
assert '"wavefold_continue_playback" to "bool"' in backup
start = service.index('private fun restoreQueueOnColdStart')
end = service.index('private fun restoreBoundedQueue(', start)
restore = service[start:end]
for token in ['if (!AppSettings.continuePlayback.value || queueResumeRestorePending', 'withContext(Dispatchers.IO)', 'QueueResumeAvailability',
              'preferenceRevision', 'queueResumeEditRevision', 'exoPlayer.mediaItemCount != 0',
              'queueResumeAwaitingPlay = true', 'manuallyPaused = true', 'setMediaItems(', 'publishWidgetState(playing = false)']:
    assert token in restore, token
for token in ['.play()', '.prepare()', '.playWhenReady = true']:
    assert token not in restore, token
assert 'restoreQueueOnColdStart(exoPlayer)' in service
assert 'if (context.songs.size > QueueResumePlan.MAX_LOGICAL_TRACKS)' in service
assert 'if (reason == Player.DISCONTINUITY_REASON_SEEK) {\n                // A seek while paused' in service
assert 'queueResumeAwaitingPlay || !MusicOnlyPlayback.isActive()' in service
assert 'removeQueueItemWithUndo' in (src / 'MainActivity.kt').read_text()
assert 'wavefold_queue_progress' in last
assert 'progress.getString(PROGRESS_RECORD,null)!=token' in last
assert 'track.id!=mediaId || track.entryId!=entryId' in last
assert 'BoundedContextPersistence.savePlaybackState(' not in service
assert 'lastQueueProgressAtMs>=3_000L' in service
assert 'queueResumeDeferred=unavailableLocal' in service
assert 'AppSettings.localMusicFolderUri.drop(1)' in service
print('Settings, cold-start gating, opt-out, journal revision/entry, crash recovery, large-context, and existing undo wiring passed')
