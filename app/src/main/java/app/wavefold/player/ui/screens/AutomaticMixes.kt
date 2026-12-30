package app.wavefold.player.ui.screens

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.getValue
import app.wavefold.player.R
import app.wavefold.player.data.OfflinePlaylist
import app.wavefold.player.data.OfflinePlaylists
import app.wavefold.player.data.model.Song
import app.wavefold.player.data.model.UiState
import app.wavefold.player.data.stats.ListeningStats
import app.wavefold.player.data.stats.automaticMixRanking
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.withContext

/** Reuse the library index and cached listening stats. No network, polling or
 * new scan on a playback frame; refresh on opening and settled play events. */
@Composable
internal fun AutomaticMixesEffect(
    library: StateFlow<UiState<List<Song>>>,
    active: Boolean,
    onLoad: () -> Unit,
) {
    val context = LocalContext.current
    val state by library.collectAsStateWithLifecycle()
    val indexed = (state as? UiState.Success)?.data
    LaunchedEffect(active) { if (active) onLoad() }
    LaunchedEffect(active, indexed) {
        if (!active) return@LaunchedEffect
        if (indexed == null) {
            OfflinePlaylists.publishMixes(emptyList())
            return@LaunchedEffect
        }
        val available = withContext(Dispatchers.Default) { indexed.filter { it.localUri != null }.associateBy { it.videoId } }
        ListeningStats.localHomeRevision.collectLatest {
            delay(150)
            val scores = ListeningStats.localHomeScores(available.keys)
            val mixes = withContext(Dispatchers.Default) {
                automaticMixRanking(scores).map { (kind, ids) ->
                    OfflinePlaylist(
                        id = OfflinePlaylists.MIX_PREFIX + kind,
                        title = context.getString(if (kind == "repeat") R.string.wavefold_loop_mix else R.string.wavefold_replay_mix),
                        songs = ids.mapNotNull(available::get),
                        description = context.getString(if (kind == "repeat") R.string.wavefold_repeat_mix_description else R.string.wavefold_replay_mix_description),
                    )
                }
            }
            OfflinePlaylists.publishMixes(mixes)
        }
    }
}
