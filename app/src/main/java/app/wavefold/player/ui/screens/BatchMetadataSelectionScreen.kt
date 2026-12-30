package app.wavefold.player.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.selection.triStateToggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import app.wavefold.player.R
import app.wavefold.player.data.BatchMetadataTargets
import app.wavefold.player.data.model.Song
import app.wavefold.player.data.model.UiState
import app.wavefold.player.ui.components.WavefoldFormField
import app.wavefold.player.ui.icons.SfIcons
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.coroutines.coroutineContext

/**
 * Pick any local tracks and/or complete releases, then send one immutable
 * file selection to the existing preview/confirmation editor. The catalogue
 * and search are indexed off-main; the list only composes visible rows.
 */
@Composable
internal fun BatchMetadataSelectionScreen(
    library: UiState<List<Song>>,
    seed: List<Song>,
    restoredSelection: Map<String, Song>?,
    onSelectionChanged: (Map<String, Song>) -> Unit,
    contentPadding: PaddingValues,
    onRetry: () -> Unit,
    onContinue: (List<Song>) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val scope = rememberCoroutineScope()
    val libraryRows = (library as? UiState.Success)?.data.orEmpty()
    var selected by remember(seed) { mutableStateOf(restoredSelection ?: BatchMetadataTargets.selection(seed)) }
    var mode by rememberSaveable { mutableStateOf(BatchMetadataTargets.Mode.TRACKS.name) }
    var query by rememberSaveable { mutableStateOf("") }
    var changingSelection by remember { mutableStateOf(false) }
    val modeValue = BatchMetadataTargets.Mode.valueOf(mode)

    val tracks by produceState<List<Song>?>(null, libraryRows, seed) {
        value = withContext(Dispatchers.Default) {
            val ctx = coroutineContext
            BatchMetadataTargets.tracks(libraryRows, seed) { ctx.ensureActive() }
        }
    }
    var releaseCache by remember { mutableStateOf<ReleaseCache?>(null) }
    LaunchedEffect(tracks, modeValue != BatchMetadataTargets.Mode.TRACKS) {
        val source = tracks ?: return@LaunchedEffect
        if (modeValue == BatchMetadataTargets.Mode.TRACKS) {
            if (releaseCache?.source !== source) releaseCache = null
            return@LaunchedEffect
        }
        if (releaseCache?.source === source) return@LaunchedEffect
        val groups = withContext(Dispatchers.Default) {
            val ctx = coroutineContext
            BatchMetadataTargets.group(source) { ctx.ensureActive() }
        }
        releaseCache = ReleaseCache(source, groups)
    }
    val result by produceState<SelectionRows?>(null, tracks, releaseCache, query, modeValue) {
        value = null
        val source = tracks ?: return@produceState
        if (query.isNotBlank()) delay(115)
        value = withContext(Dispatchers.Default) {
            val terms = BatchMetadataTargets.terms(query)
            val ctx = coroutineContext
            if (modeValue == BatchMetadataTargets.Mode.TRACKS) {
                SelectionRows.Tracks(if (terms.isEmpty()) source else source.filterIndexed { i, song ->
                    if (i % 256 == 0) ctx.ensureActive()
                    BatchMetadataTargets.matches(song, terms)
                })
            } else {
                val releases = releaseCache?.takeIf { it.source === source }?.groups?.releases(modeValue)
                    ?: return@withContext null
                SelectionRows.Releases(if (terms.isEmpty()) releases else releases.filterIndexed { i, release ->
                    if (i % 256 == 0) ctx.ensureActive()
                    BatchMetadataTargets.matches(release, terms)
                })
            }
        }
    }

    fun toggle(tracks: List<Song>) {
        if (changingSelection) return
        changingSelection = true
        val before = selected
        scope.launch {
            try {
                selected = withContext(Dispatchers.Default) {
                    val ctx = coroutineContext
                    BatchMetadataTargets.toggle(before, tracks) { ctx.ensureActive() }
                }
                onSelectionChanged(selected)
            } finally {
                changingSelection = false
            }
        }
    }

    Column(
        Modifier.fillMaxSize().padding(contentPadding).padding(horizontal = 20.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(stringResource(R.string.metadata_batch_select_title), color = colors.onBackground,
            style = MaterialTheme.typography.headlineSmall)
        Text(stringResource(R.string.metadata_batch_select_hint), color = colors.onSurfaceVariant,
            style = MaterialTheme.typography.bodyMedium)
        WavefoldFormField(query, { query = it.take(160) }, stringResource(R.string.search))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf(
                BatchMetadataTargets.Mode.TRACKS to R.string.songs,
                BatchMetadataTargets.Mode.ALBUMS to R.string.albums,
                BatchMetadataTargets.Mode.EPS to R.string.wavefold_artist_eps,
                BatchMetadataTargets.Mode.SINGLES to R.string.wavefold_artist_singles,
            ).forEach { (entry, label) ->
                val active = modeValue == entry
                Box(Modifier.weight(1f).clip(RoundedCornerShape(14.dp))
                    .background(if (active) colors.primaryContainer else colors.surfaceContainer)
                    .toggleable(active, role = Role.RadioButton, onValueChange = { mode = entry.name })
                    .padding(vertical = 9.dp, horizontal = 3.dp), contentAlignment = Alignment.Center) {
                    Text(stringResource(label), maxLines = 1, overflow = TextOverflow.Ellipsis,
                        color = if (active) colors.onPrimaryContainer else colors.onSurfaceVariant,
                        style = MaterialTheme.typography.labelMedium)
                }
            }
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.metadata_batch_scope, selected.size), color = colors.onSurface,
                style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
            if (selected.isNotEmpty()) {
                MetadataAction(stringResource(R.string.metadata_batch_clear_selection),
                    enabled = !changingSelection, primary = false, modifier = Modifier.widthIn(max = 138.dp)) {
                    selected = emptyMap()
                    onSelectionChanged(selected)
                }
            }
        }
        if (library is UiState.Error) {
            Text(library.message, style = MaterialTheme.typography.bodyMedium, color = colors.error)
            MetadataAction(stringResource(R.string.retry), true, false, onClick = onRetry)
        }
        val rows = result
        LazyColumn(Modifier.weight(1f).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            if (library == UiState.Loading && tracks.isNullOrEmpty()) {
                item {
                    Box(Modifier.fillMaxWidth().padding(20.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(Modifier.size(25.dp), strokeWidth = 2.dp)
                    }
                }
            } else when (rows) {
                null -> item {
                    Box(Modifier.fillMaxWidth().padding(20.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(Modifier.size(25.dp), strokeWidth = 2.dp)
                    }
                }
                is SelectionRows.Tracks -> {
                    if (rows.values.isEmpty()) item { SelectionEmpty() }
                    items(rows.values, key = { "track:" + BatchMetadataTargets.identity(it) }) { song ->
                        val id = checkNotNull(BatchMetadataTargets.identity(song))
                        SelectionRow(song.title, song.artist, song.thumbnailUrl,
                            if (id in selected) ToggleableState.On else ToggleableState.Off,
                            !changingSelection) { toggle(listOf(song)) }
                    }
                }
                is SelectionRows.Releases -> {
                    if (rows.values.isEmpty()) item { SelectionEmpty() }
                    items(rows.values, key = { "release:" + it.key }) { release ->
                        val count = release.tracks.count { BatchMetadataTargets.identity(it) in selected }
                        val state = when (count) {
                            0 -> ToggleableState.Off
                            release.tracks.size -> ToggleableState.On
                            else -> ToggleableState.Indeterminate
                        }
                        val total = pluralStringResource(R.plurals.track_count_plural, release.tracks.size, release.tracks.size)
                        val subtitle = listOf(release.artist,
                            if (count > 0) "$count / $total" else total)
                            .filter(String::isNotBlank).joinToString(" · ")
                        SelectionRow(release.title, subtitle, release.cover, state, !changingSelection) {
                            toggle(release.tracks)
                        }
                    }
                }
            }
        }
        MetadataAction(stringResource(R.string.metadata_batch_title), selected.isNotEmpty() && !changingSelection,
            true) { onContinue(selected.values.toList()) }
    }
}

private class ReleaseCache(val source: List<Song>, val groups: BatchMetadataTargets.Releases)

private sealed interface SelectionRows {
    data class Tracks(val values: List<Song>) : SelectionRows
    data class Releases(val values: List<BatchMetadataTargets.Release>) : SelectionRows
}

@Composable
private fun SelectionEmpty() {
    Text(stringResource(R.string.no_tracks_here), color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(16.dp))
}

@Composable
private fun SelectionRow(
    title: String, subtitle: String, cover: String?, state: ToggleableState,
    enabled: Boolean, onToggle: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val active = state != ToggleableState.Off
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp))
        .background(if (active) colors.primaryContainer else colors.surfaceContainer)
        .triStateToggleable(state = state, enabled = enabled, role = Role.Checkbox, onClick = onToggle).padding(11.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
        AsyncImage(model = cover, contentDescription = null, contentScale = ContentScale.Crop,
            modifier = Modifier.size(48.dp).clip(RoundedCornerShape(10.dp)).background(colors.surfaceContainerHighest))
        Column(Modifier.weight(1f)) {
            Text(title, color = if (active) colors.onPrimaryContainer else colors.onSurface,
                style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(subtitle, color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodySmall,
                maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        Box(Modifier.size(25.dp).clip(RoundedCornerShape(8.dp))
            .background(if (active) colors.primary else colors.surfaceContainerHighest),
            contentAlignment = Alignment.Center) {
            when (state) {
                ToggleableState.On -> Icon(SfIcons.Check, contentDescription = null,
                    tint = colors.onPrimary, modifier = Modifier.size(16.dp))
                ToggleableState.Indeterminate -> Box(Modifier.width(13.dp).height(2.dp).background(colors.onPrimary))
                ToggleableState.Off -> Unit
            }
        }
    }
}
