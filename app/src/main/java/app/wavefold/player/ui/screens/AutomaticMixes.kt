package app.wavefold.player.ui.screens

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalConfiguration
import app.wavefold.player.data.settings.AppSettings
import app.wavefold.player.data.stats.ByWavefoldTrack
import app.wavefold.player.data.stats.SeasonCalendar
import app.wavefold.player.data.stats.southernHemisphere
import androidx.compose.runtime.remember
import app.wavefold.player.data.stats.byWavefoldRanking
import app.wavefold.player.data.titleResource
import app.wavefold.player.data.descriptionResource
import app.wavefold.player.ui.theme.rememberWavefoldDay
import java.util.Locale
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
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
    val moment = rememberWavefoldDay()
    val day = moment.date
    val zone = moment.zone
    val region = android.content.res.Resources.getSystem().configuration.locales[0].country
    val season = remember(day, zone, region) {
        val canonical = android.icu.util.TimeZone.getCanonicalID(zone.id) ?: zone.id
        SeasonCalendar(zone).selection(day,
            southernHemisphere(zone.id, region) || southernHemisphere(canonical, region))
    }
    val liked by OfflinePlaylists.liked.collectAsStateWithLifecycle()
    val hideExplicit by AppSettings.hideExplicitContent.collectAsStateWithLifecycle()
    val locale = LocalConfiguration.current.locales.get(0)?.toLanguageTag()
    LaunchedEffect(active) { if (active) onLoad() }
    LaunchedEffect(active, indexed, day, zone, season, liked, hideExplicit, locale) {
        if (!active) return@LaunchedEffect
        if (indexed == null) {
            OfflinePlaylists.publishMixes(emptyList())
            return@LaunchedEffect
        }
        val available = withContext(Dispatchers.Default) {
            indexed.asSequence().filter { song ->
                !song.isPodcast && (!hideExplicit || song.isExplicit != true) &&
                    song.localUri?.let { it.startsWith("content://") || it.startsWith("file://") } == true
            }.associateBy { it.videoId }
        }
        ListeningStats.localHomeRevision.collectLatest {
            delay(150)
            val scores = ListeningStats.localHomeScores(available.keys)
            val mixes = withContext(Dispatchers.Default) {
                val originals = automaticMixRanking(scores).map { (kind, ids) ->
                    OfflinePlaylist(
                        id = OfflinePlaylists.MIX_PREFIX + kind,
                        title = context.getString(if (kind == "repeat") R.string.wavefold_loop_mix else R.string.wavefold_replay_mix),
                        songs = ids.mapNotNull(available::get),
                        description = context.getString(if (kind == "repeat") R.string.wavefold_repeat_mix_description else R.string.wavefold_replay_mix_description),
                    )
                }
                val work = currentCoroutineContext()
                val editorial = byWavefoldRanking(
                    tracks = available.values.asSequence().map { song ->
                        ByWavefoldTrack(song.videoId,
                            (song.localAlbumArtist?.takeIf { it.isNotBlank() } ?: song.artist).trim().lowercase(Locale.ROOT),
                            song.localUri?.let { it in liked } == true)
                    },
                    scores = scores, day = day, zone = zone, season = season, cancelCheck = { work.ensureActive() },
                ).map { (kind, ids) ->
                    OfflinePlaylist(
                        id = OfflinePlaylists.BY_WAVEFOLD_PREFIX + kind.key,
                        title = context.getString(kind.titleResource()),
                        songs = ids.mapNotNull(available::get),
                        description = context.getString(kind.descriptionResource()),
                    )
                }
                originals + editorial
            }
            OfflinePlaylists.publishMixes(mixes)
        }
    }
}
