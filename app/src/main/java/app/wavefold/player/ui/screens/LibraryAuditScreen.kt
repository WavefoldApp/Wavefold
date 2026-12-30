package app.wavefold.player.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.wavefold.player.R
import app.wavefold.player.data.LocalLibraryAudit
import app.wavefold.player.data.LocalAuditFileReader
import app.wavefold.player.data.LocalFileComparison
import app.wavefold.player.data.LocalMediaRepository
import app.wavefold.player.data.model.Song
import app.wavefold.player.data.settings.AppSettings
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** On-demand advisory audit. Neither this screen nor its engine can write tags or remove files. */
@Composable
internal fun LibraryAuditScreen(contentPadding: PaddingValues) {
    val context = LocalContext.current.applicationContext
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val lifecycleState by lifecycle.currentStateFlow.collectAsState()
    val active = lifecycleState.isAtLeast(Lifecycle.State.STARTED)
    val folder by AppSettings.localMusicFolderUri.collectAsStateWithLifecycle()
    val filter by AppSettings.filterNonMusicAudio.collectAsStateWithLifecycle()
    var revision by remember { mutableIntStateOf(0) }
    var snapshot by remember(folder, filter, revision) { mutableStateOf<List<Song>?>(null) }
    var failure by remember(folder, filter, revision) { mutableStateOf<Int?>(null) }
    var selected by remember { mutableStateOf(LocalLibraryAudit.Kind.DUPLICATES) }
    var offsets by remember(folder, filter, revision) { mutableStateOf(emptyMap<LocalLibraryAudit.Kind, Int>()) }
    var report by remember(folder, filter, revision) { mutableStateOf<LocalLibraryAudit.Report?>(null) }
    var scanning by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()
    // Uses the same local disk/memory index as the library. Do not call the
    // ViewModel's online metadata/advisory pipeline from this new entry point.
    LaunchedEffect(active, folder, filter, revision) {
        if (!active || snapshot != null) return@LaunchedEffect
        if (!LocalMediaRepository.hasStoragePermission(context)) {
            failure = R.string.storage_required_read
            return@LaunchedEffect
        }
        try {
            val songs = if (revision == 0) LocalMediaRepository.getIndexedLocalMusicOrNull(context)
                else LocalMediaRepository.refreshLocalMusic(context)
            if (songs == null) failure = R.string.wavefold_audit_failed
            else { snapshot = songs; failure = null }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            failure = R.string.wavefold_audit_failed
        }
    }
    LaunchedEffect(active, snapshot, offsets) {
        val songs = snapshot ?: return@LaunchedEffect
        if (!active) return@LaunchedEffect
        scanning = true
        try {
            report = withContext(Dispatchers.Default) { LocalLibraryAudit.scan(songs, offsets) }
            failure = null
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            failure = R.string.wavefold_audit_failed
        } finally { scanning = false }
    }

    val page = report?.pages?.get(selected)
    val offset = offsets[selected] ?: 0
    val busy = failure == null && (report == null || scanning)
    LaunchedEffect(selected, offsets) { listState.scrollToItem(0) }

    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = contentPadding,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item {
            Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.wavefold_audit_title), style = MaterialTheme.typography.headlineMedium)
                Text(stringResource(R.string.wavefold_audit_intro), color = MaterialTheme.colorScheme.onSurfaceVariant)
                report?.let { Text(stringResource(R.string.wavefold_audit_scanned, it.scanned)) }
                if (busy) Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(Modifier.padding(vertical = 5.dp))
                    Text(stringResource(R.string.wavefold_audit_scanning))
                }
                failure?.let { Text(stringResource(it), color = MaterialTheme.colorScheme.error) }
                TextButton(enabled = !busy, onClick = { revision++ }) {
                    Text(stringResource(R.string.wavefold_audit_refresh))
                }
            }
        }
        if (report != null) {
            item {
                SettingsGroup(topSpacing = 0.dp) {
                    LocalLibraryAudit.Kind.entries.forEachIndexed { index, kind ->
                        if (index > 0) SettingsRowGap()
                        SettingsRow(
                            title = stringResource(categoryTitle(kind)),
                            subtitle = stringResource(categoryHint(kind)),
                            value = report?.pages?.get(kind)?.total?.toString(),
                            badge = if (kind == selected) stringResource(R.string.wavefold_audit_selected) else null,
                            badgeBelowTitle = true,
                            enabled = !busy,
                            onClick = { selected = kind },
                        )
                    }
                }
            }
            if (!busy && failure == null && page != null) {
                item {
                    Column(Modifier.padding(horizontal = 20.dp, vertical = 8.dp)) {
                        Text(stringResource(categoryTitle(selected)), style = MaterialTheme.typography.titleLarge)
                        Text(stringResource(categoryAdvice(selected)), color = MaterialTheme.colorScheme.onSurfaceVariant,
                            style = MaterialTheme.typography.bodyMedium)
                        if (page.total == 0) Text(stringResource(R.string.wavefold_audit_no_results),
                            modifier = Modifier.padding(top = 12.dp))
                    }
                }
                itemsIndexed(page.findings, key = { index, _ -> "$revision:${selected.name}:$offset:$index" }) { _, finding ->
                    AuditFinding(selected, finding, active)
                }
                if (page.total > LocalLibraryAudit.PAGE_SIZE) item {
                    Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp),
                        horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        TextButton(enabled = offset > 0, onClick = { offsets = offsets + (selected to (offset - 1)) }) {
                            Text(stringResource(R.string.widget_previous))
                        }
                        Text(stringResource(R.string.wavefold_audit_page, offset + 1,
                            (page.total - 1) / LocalLibraryAudit.PAGE_SIZE + 1))
                        TextButton(enabled = (offset + 1L) * LocalLibraryAudit.PAGE_SIZE < page.total,
                            onClick = { offsets = offsets + (selected to (offset + 1)) }) {
                            Text(stringResource(R.string.widget_next))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AuditFinding(kind: LocalLibraryAudit.Kind, finding: LocalLibraryAudit.Finding, active: Boolean) {
    var expanded by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val trackLabel = stringResource(R.string.sort_track_number)
    var requested by remember(finding.rows) { mutableStateOf(false) }
    var comparing by remember(finding.rows) { mutableStateOf(false) }
    var comparison by remember(finding.rows) { mutableStateOf<List<LocalFileComparison.Result>?>(null) }
    LaunchedEffect(requested, expanded, active, finding.rows) {
        if (!requested || !expanded || !active) return@LaunchedEffect
        comparing = true
        try {
            comparison = LocalAuditFileReader.compare(context.applicationContext, finding.rows)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } finally {
            comparing = false
            requested = false
        }
    }
    SettingsGroup(topSpacing = 0.dp) {
        SettingsRow(
            title = finding.title,
            subtitle = buildString {
                append(finding.artist)
                finding.rows.firstOrNull()?.albumName?.takeIf { kind != LocalLibraryAudit.Kind.FRAGMENTED }?.let { append(" · "); append(it) }
            },
            value = finding.count.takeIf { kind != LocalLibraryAudit.Kind.INCOMPLETE }?.toString(),
            onClick = { expanded = !expanded; if (!expanded) requested = false },
        )
        if (expanded) Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (finding.fields.isNotEmpty()) {
                Text(finding.fields.joinToString(" • ") { field -> contextFieldLabel(field, context) },
                    style = MaterialTheme.typography.labelLarge)
            }
            if (kind != LocalLibraryAudit.Kind.INCOMPLETE) {
                Text(stringResource(R.string.wavefold_audit_examples, finding.rows.size, finding.count),
                    style = MaterialTheme.typography.labelMedium)
            }
            if (kind == LocalLibraryAudit.Kind.DUPLICATES) {
                Text(stringResource(R.string.wavefold_audit_compare_scope, finding.rows.size),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (comparing) CircularProgressIndicator(modifier = Modifier.padding(end = 8.dp))
                    TextButton(onClick = {
                        if (comparing || requested) requested = false else {
                            comparison = null
                            requested = true
                        }
                    }) { Text(stringResource(if (comparing || requested) R.string.cancel else R.string.wavefold_audit_compare)) }
                }
            }
            finding.rows.forEachIndexed { index, song ->
                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(song.title, style = MaterialTheme.typography.titleSmall)
                    Text(listOfNotNull(song.artist, song.localAlbumArtist?.takeIf { it != song.artist },
                        song.localReleaseDate, song.durationText,
                        song.trackNumber?.let { track ->
                            trackLabel + " " +
                                (song.discNumber?.let { "$it/" }.orEmpty()) + track
                        }).joinToString(" · "), style = MaterialTheme.typography.bodySmall)
                    SelectionContainer {
                        Text(song.localPath ?: song.localUri.orEmpty(), style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    comparison?.getOrNull(index)?.let { result ->
                        val label = when (result.state) {
                            LocalFileComparison.State.IDENTICAL -> stringResource(R.string.wavefold_audit_compare_identical, result.group ?: 1)
                            LocalFileComparison.State.DIFFERENT -> stringResource(R.string.wavefold_audit_compare_different)
                            LocalFileComparison.State.UNAVAILABLE -> stringResource(R.string.wavefold_audit_compare_unavailable)
                            LocalFileComparison.State.UNCONFIRMED -> stringResource(R.string.wavefold_audit_compare_unconfirmed)
                        }
                        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurface)
                    }
                }
            }
        }
    }
}

private fun categoryTitle(kind: LocalLibraryAudit.Kind): Int = when(kind) {
    LocalLibraryAudit.Kind.DUPLICATES -> R.string.wavefold_audit_duplicates
    LocalLibraryAudit.Kind.INCOMPLETE -> R.string.wavefold_audit_incomplete
    LocalLibraryAudit.Kind.FRAGMENTED -> R.string.wavefold_audit_fragmented
}
private fun categoryHint(kind: LocalLibraryAudit.Kind): Int = when(kind) {
    LocalLibraryAudit.Kind.DUPLICATES -> R.string.wavefold_audit_duplicates_hint
    LocalLibraryAudit.Kind.INCOMPLETE -> R.string.wavefold_audit_incomplete_hint
    LocalLibraryAudit.Kind.FRAGMENTED -> R.string.wavefold_audit_fragmented_hint
}
private fun categoryAdvice(kind: LocalLibraryAudit.Kind): Int = when(kind) {
    LocalLibraryAudit.Kind.DUPLICATES -> R.string.wavefold_audit_duplicates_advice
    LocalLibraryAudit.Kind.INCOMPLETE -> R.string.wavefold_audit_incomplete_advice
    LocalLibraryAudit.Kind.FRAGMENTED -> R.string.wavefold_audit_fragmented_advice
}

private fun contextFieldLabel(field: LocalLibraryAudit.Field, context: android.content.Context): String =
    context.getString(when(field) {
        LocalLibraryAudit.Field.TITLE -> R.string.wavefold_audit_field_title
        LocalLibraryAudit.Field.FILENAME_TITLE -> R.string.wavefold_audit_field_filename_title
        LocalLibraryAudit.Field.ARTIST -> R.string.wavefold_audit_field_artist
        LocalLibraryAudit.Field.ALBUM -> R.string.wavefold_audit_field_album
        LocalLibraryAudit.Field.DURATION -> R.string.wavefold_audit_field_duration
        LocalLibraryAudit.Field.TRACK_NUMBER -> R.string.wavefold_audit_field_track
        LocalLibraryAudit.Field.RELEASE_DATE -> R.string.wavefold_audit_field_release_date
    })
