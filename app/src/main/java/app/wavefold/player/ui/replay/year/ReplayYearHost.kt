package app.wavefold.player.ui.replay.year

import androidx.activity.compose.BackHandler
import app.wavefold.player.ui.components.WavefoldOptionsDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.wavefold.player.data.OfflinePlaylists
import app.wavefold.player.data.LocalMediaRepository
import app.wavefold.player.data.LocalPlaylistCovers
import app.wavefold.player.data.stats.ListeningStats
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.CancellationException
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import app.wavefold.player.R

/**
 * The year story and its share sheet, as the app mounts them over everything.
 *
 * A function of its own rather than more of the app's body, which is already
 * as large as one JVM method is allowed to be. Back unwinds them in the order
 * they opened: the share sheet first, then the story.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ReplayYearHost(replay: ReplayYearAvailability, open: Boolean, onClose: () -> Unit) {
    var sharing by rememberSaveable { mutableStateOf<YearSlide?>(null) }
    val year = replay.story
    LaunchedEffect(replay.offeredYear) {
        if (replay.offeredYear == null) sharing = null
    }
    if (replay.offeredYear == null) return
    if (year == null) {
        if (open) {
            if (!replay.loading && !replay.failed) {
                val saved by OfflinePlaylists.playlists.collectAsStateWithLifecycle()
                BackHandler(onBack = onClose)
                ReplayEmptyPage(
                    nextYear = replay.offeredYear + 1,
                    firstRecap = saved.none { it.isRecap },
                    onClose = onClose,
                )
            } else {
                WavefoldOptionsDialog(
                    onDismissRequest = onClose,
                    title = { Text(stringResource(R.string.replay_year_open, replay.offeredYear.toString())) },
                    text = { Text(stringResource(
                        if (replay.loading) R.string.local_home_replay_year_loading else R.string.wavefold_recap_read_error
                    )) },
                    confirmButton = {
                        TextButton(onClick = onClose) { Text(stringResource(R.string.close)) }
                    },
                )
            }
        }
        return
    }

    LaunchedEffect(year, sharing) {
        if (sharing?.let { !year.canShare(it) } == true) sharing = null
    }
    BackHandler(enabled = open && sharing == null, onBack = onClose)
    BackHandler(enabled = sharing != null) { sharing = null }

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val savedPlaylists by OfflinePlaylists.playlists.collectAsStateWithLifecycle()
    val existing = savedPlaylists.firstOrNull { it.id == OfflinePlaylists.RECAP_PREFIX + year.year }
    var saving by remember(year.year) { mutableStateOf(false) }
    var saveStatus by remember(year.year, open) { mutableStateOf<Int?>(null) }
    val alreadySaved = existing != null || saveStatus == R.string.wavefold_recap_saved
    if (open) {
        ReplayYearStories(
            year = year,
            onClose = onClose,
            onShare = { slide -> if (year.canShare(slide)) sharing = slide },
            paused = sharing != null || saving,
            savePlaylistLabel = if (alreadySaved) null else stringResource(
                if (saving) R.string.wavefold_recap_saving else R.string.wavefold_recap_save
            ),
            savePlaylistMessage = if (alreadySaved) stringResource(R.string.wavefold_recap_saved)
                else saveStatus?.let { stringResource(it) },
            onSavePlaylist = if (saving || alreadySaved) null else {
                {
                    saving = true
                    saveStatus = null
                    scope.launch {
                        try {
                            val ok = withContext(Dispatchers.IO) {
                                val history = ListeningStats.recapTracks(year.year)
                                val indexed = LocalMediaRepository.getIndexedLocalMusicOrNull(context).orEmpty()
                                    .associateBy { it.videoId }
                                val songs = history.map { indexed[it.videoId] ?: it }
                                val cover = existing?.coverFileName ?: if (songs.isEmpty()) null else
                                    runCatching { LocalPlaylistCovers.recap(context, year.year) }.getOrNull()
                                OfflinePlaylists.saveRecap(year.year, context.getString(R.string.wavefold_recap_title, year.year), songs, cover)
                            }
                            saveStatus = if (ok) R.string.wavefold_recap_saved else R.string.wavefold_recap_no_tracks
                        } catch (cancelled: CancellationException) {
                            throw cancelled
                        } catch (_: Exception) {
                            saveStatus = R.string.wavefold_recap_save_error
                        } finally {
                            saving = false
                        }
                    }
                }
            },
        )
    }
    // Its own sheet: a card of the year story is shared as that card, as it
    // stood when it finished, not as one of the ordinary Replay's posters.
    sharing?.takeIf(year::canShare)?.let { slide ->
        ModalBottomSheet(
            onDismissRequest = { sharing = null },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = MaterialTheme.colorScheme.background,
        ) {
            ReplayYearShareSheet(year = year, slide = slide, onDismiss = { sharing = null })
        }
    }
}
