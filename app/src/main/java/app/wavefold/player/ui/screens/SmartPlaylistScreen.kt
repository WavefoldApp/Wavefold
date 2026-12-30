package app.wavefold.player.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.wavefold.player.R
import app.wavefold.player.data.OfflinePlaylist
import app.wavefold.player.data.OfflinePlaylists
import app.wavefold.player.data.SmartFrequencyWindow
import app.wavefold.player.data.SmartPlaylistDefinition
import app.wavefold.player.data.SmartPlaylistRules
import app.wavefold.player.data.SmartPlaylists
import app.wavefold.player.data.SmartQuality
import app.wavefold.player.data.model.ShelfItem
import app.wavefold.player.data.model.Song
import app.wavefold.player.data.model.UiState
import app.wavefold.player.data.stats.ListeningStats
import app.wavefold.player.ui.components.WavefoldFormField
import app.wavefold.player.ui.components.WavefoldOptionsDialog
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow
import java.time.Duration
import java.time.LocalDate
import java.time.ZonedDateTime

/** Runs off-screen too, but only while foreground and only if rules exist. */
@Composable
internal fun SmartPlaylistsEffect(library: StateFlow<UiState<List<Song>>>, active: Boolean, onLoad: () -> Unit) {
    val context = LocalContext.current.applicationContext
    val definitions by SmartPlaylists.definitions.collectAsStateWithLifecycle()
    val state by library.collectAsStateWithLifecycle()
    val revision by ListeningStats.localHomeRevision.collectAsStateWithLifecycle()
    val needsFrequency = definitions.any { it.rules.needsFrequency }
    var day by remember { mutableStateOf(LocalDate.now()) }
    val indexed = (state as? UiState.Success)?.data
    LaunchedEffect(state is UiState.Loading) {
        if (state is UiState.Loading) SmartPlaylists.clearListings()
    }
    LaunchedEffect(active, definitions.isNotEmpty()) {
        if (active && definitions.isNotEmpty()) onLoad()
    }
    // A rolling window changes even if no song is played that day. Wake exactly
    // at the next local midnight, never poll frequently or while backgrounded.
    LaunchedEffect(active, needsFrequency) {
        if (!active || !needsFrequency) return@LaunchedEffect
        while (true) {
            val now = ZonedDateTime.now()
            day = now.toLocalDate()
            delay(Duration.between(now, day.plusDays(1).atStartOfDay(now.zone)).toMillis().coerceAtLeast(1000))
        }
    }
    LaunchedEffect(active, definitions, indexed, state is UiState.Error, revision.takeIf { needsFrequency }, day.takeIf { needsFrequency }) {
        if (!active || definitions.isEmpty()) return@LaunchedEffect
        // Coalesce progressive library emissions and settled listening events.
        delay(350)
        if (indexed != null) SmartPlaylists.evaluate(context, definitions, indexed)
        else if (state is UiState.Error) SmartPlaylists.evaluate(context, definitions, emptyList())
    }
}

@Composable
internal fun smartPlaylistCards(playlists: List<OfflinePlaylist>, progress: Int?): List<ShelfItem> =
    playlists.map { playlist ->
        val subtitle = if (progress != null) stringResource(R.string.smart_playlist_updating, progress)
            else androidx.compose.ui.res.pluralStringResource(R.plurals.song_count_plural, playlist.songs.size, playlist.songs.size)
        ShelfItem(title = playlist.title, subtitle = subtitle,
            thumbnailUrl = OfflinePlaylists.artwork(playlist), videoId = null, browseId = playlist.browseId)
    }

@Composable
internal fun SmartPlaylistEditor(
    target: SmartPlaylistDefinition?,
    onDismiss: () -> Unit,
    onSave: (String, SmartPlaylistRules) -> Boolean,
) {
    val key = target?.id ?: "new"
    val initial = target?.rules ?: SmartPlaylistRules()
    var title by rememberSaveable(key) { mutableStateOf(target?.title.orEmpty()) }
    var artist by rememberSaveable(key) { mutableStateOf(initial.artist) }
    var genre by rememberSaveable(key) { mutableStateOf(initial.genre) }
    var yearStart by rememberSaveable(key) { mutableStateOf(initial.yearStart?.toString().orEmpty()) }
    var yearEnd by rememberSaveable(key) { mutableStateOf(initial.yearEnd?.toString().orEmpty()) }
    var quality by rememberSaveable(key) { mutableStateOf(initial.quality?.name.orEmpty()) }
    var minPlays by rememberSaveable(key) { mutableStateOf(initial.minPlays?.toString().orEmpty()) }
    var maxPlays by rememberSaveable(key) { mutableStateOf(initial.maxPlays?.toString().orEmpty()) }
    var window by rememberSaveable(key) { mutableStateOf(initial.frequencyWindow.name) }
    var failed by rememberSaveable(key) { mutableStateOf(false) }
    val rules = SmartPlaylistRules(
        artist = artist.trim(), genre = genre.trim(),
        yearStart = yearStart.toIntOrNull(), yearEnd = yearEnd.toIntOrNull(),
        quality = quality.takeIf(String::isNotEmpty)?.let(SmartQuality::valueOf),
        minPlays = minPlays.toLongOrNull(), maxPlays = maxPlays.toLongOrNull(),
        frequencyWindow = SmartFrequencyWindow.valueOf(window),
    )
    val validNumbers = (yearStart.isBlank() || rules.yearStart != null) &&
        (yearEnd.isBlank() || rules.yearEnd != null) &&
        (minPlays.isBlank() || rules.minPlays != null) && (maxPlays.isBlank() || rules.maxPlays != null)
    WavefoldOptionsDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(if (target == null) R.string.smart_playlist_create else R.string.smart_playlist_edit)) },
        text = {
            Column(
                Modifier.fillMaxWidth().heightIn(max = 460.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(stringResource(R.string.smart_playlist_desc), color = MaterialTheme.colorScheme.onSurfaceVariant)
                WavefoldFormField(title, { title = it.take(120); failed = false }, stringResource(R.string.local_playlist_editor_name))
                WavefoldFormField(artist, { artist = it.take(120) }, stringResource(R.string.smart_playlist_artist))
                WavefoldFormField(genre, { genre = it.take(120) }, stringResource(R.string.smart_playlist_genre))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    WavefoldFormField(yearStart, { yearStart = it.filter(Char::isDigit).take(4) }, stringResource(R.string.smart_playlist_year_start), Modifier.weight(1f))
                    WavefoldFormField(yearEnd, { yearEnd = it.filter(Char::isDigit).take(4) }, stringResource(R.string.smart_playlist_year_end), Modifier.weight(1f))
                }
                Text(stringResource(R.string.smart_playlist_quality), style = MaterialTheme.typography.labelMedium)
                SmartChoices(
                    listOf(
                        "" to stringResource(R.string.smart_playlist_any),
                        SmartQuality.LOSSLESS.name to stringResource(R.string.smart_playlist_lossless),
                        SmartQuality.HIGH.name to stringResource(R.string.smart_playlist_high),
                        SmartQuality.STANDARD.name to stringResource(R.string.smart_playlist_standard),
                    ), quality, { quality = it },
                )
                Text(stringResource(R.string.smart_playlist_quality_hint), color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall)
                Text(stringResource(R.string.smart_playlist_frequency), style = MaterialTheme.typography.labelMedium)
                SmartChoices(
                    listOf(
                        SmartFrequencyWindow.ALL.name to stringResource(R.string.smart_playlist_all_time),
                        SmartFrequencyWindow.MONTH.name to stringResource(R.string.smart_playlist_month),
                        SmartFrequencyWindow.FORTNIGHT.name to stringResource(R.string.smart_playlist_fortnight),
                    ), window, { window = it },
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    WavefoldFormField(minPlays, { minPlays = it.filter(Char::isDigit).take(7) }, stringResource(R.string.smart_playlist_min_plays), Modifier.weight(1f))
                    WavefoldFormField(maxPlays, { maxPlays = it.filter(Char::isDigit).take(7) }, stringResource(R.string.smart_playlist_max_plays), Modifier.weight(1f))
                }
                Text(stringResource(R.string.smart_playlist_frequency_hint), color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall)
                if (!validNumbers || (rules.hasConditions && !rules.isValid())) {
                    Text(stringResource(R.string.smart_playlist_invalid), color = MaterialTheme.colorScheme.error)
                }
                if (failed) Text(stringResource(R.string.smart_playlist_save_error), color = MaterialTheme.colorScheme.error)
            }
        },
        confirmButton = {
            TextButton(enabled = title.isNotBlank() && validNumbers && rules.isValid(), onClick = {
                if (onSave(title, rules)) onDismiss() else failed = true
            }) { Text(stringResource(R.string.save)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

@Composable
private fun SmartChoices(choices: List<Pair<String, String>>, selectedKey: String, onSelect: (String) -> Unit) {
    val colors = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        choices.forEach { (key, label) ->
            val selected = selectedKey == key
            Text(label,
                color = if (selected) colors.onSurface else colors.onSurfaceVariant,
                style = MaterialTheme.typography.labelLarge,
                modifier = Modifier
                    .background(if (selected) colors.surfaceContainerHighest else colors.surfaceVariant, RoundedCornerShape(14.dp))
                    .clickable(role = Role.RadioButton) { onSelect(key) }
                    .semantics { this.selected = selected }
                    .padding(horizontal = 12.dp, vertical = 10.dp))
        }
    }
}
