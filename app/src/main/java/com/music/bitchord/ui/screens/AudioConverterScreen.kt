package com.music.bitchord.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.music.bitchord.R
import com.music.bitchord.data.AudioConversionPolicy
import com.music.bitchord.data.LocalAudioConverter
import com.music.bitchord.data.model.Song
import com.music.bitchord.ui.icons.SfIcons
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Wavefold local export screen. Selecting the output folder starts the explicitly requested job. */
@Composable
internal fun AudioConverterScreen(songs: List<Song>, title: String, contentPadding: PaddingValues) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val colors = MaterialTheme.colorScheme
    val tracks = remember(songs) { songs.filter { AudioConversionPolicy.localUri(it.localUri) }.distinctBy { it.localUri } }
    var selected by rememberSaveable { mutableStateOf(AudioConversionPolicy.Format.MP3) }
    var running by remember { mutableStateOf(false) }
    var task by remember { mutableStateOf<Job?>(null) }
    var current by remember { mutableStateOf<LocalAudioConverter.Progress?>(null) }
    val results = remember { mutableStateListOf<LocalAudioConverter.Result>() }
    var error by remember { mutableStateOf<String?>(null) }
    var cancelled by remember { mutableStateOf(false) }
    val folderPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null && !running) {
            running = true; error = null; cancelled = false; results.clear(); current = null
            val target = selected
            task = scope.launch {
                try {
                    LocalAudioConverter.convert(context.applicationContext, tracks, target, uri,
                        onProgress = { status -> withContext(Dispatchers.Main.immediate) { current = status } },
                        onResult = { result -> withContext(Dispatchers.Main.immediate) { results.add(result) } })
                } catch (e: CancellationException) {
                    cancelled = true
                    throw e
                } catch (e: Exception) {
                    error = e.localizedMessage
                } finally {
                    running = false
                }
            }
        }
    }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(contentPadding)
        .padding(horizontal = 20.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Text(stringResource(R.string.wavefold_convert_audio), style = MaterialTheme.typography.headlineSmall, color = colors.onBackground)
        Text(title, style = MaterialTheme.typography.titleMedium, color = colors.onBackground)
        Text(stringResource(R.string.wavefold_convert_track_count, tracks.size), color = colors.onSurfaceVariant)
        ChoiceGroup(
            header = stringResource(R.string.wavefold_convert_format),
            options = AudioConversionPolicy.Format.entries,
            selected = selected,
            label = { if (it == AudioConversionPolicy.Format.MP3) "MP3 · ≤ 320 kbps" else "FLAC · 24 bit" },
            enabled = { !running },
            footer = stringResource(if (selected == AudioConversionPolicy.Format.MP3)
                R.string.wavefold_convert_mp3_note else R.string.wavefold_convert_flac_note),
            onSelect = { selected = it },
        )
        Text(stringResource(R.string.wavefold_convert_preserve), color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
        SettingsGroup {
            SettingsRow(icon = SfIcons.Folder, title = stringResource(R.string.wavefold_convert_choose_folder),
                enabled = !running && tracks.isNotEmpty() && LocalAudioConverter.available(context),
                onClick = { folderPicker.launch(null) })
            if (running) {
                RowDivider()
                SettingsRow(icon = SfIcons.Revert, title = stringResource(R.string.cancel), onClick = { task?.cancel() })
            }
        }
        if (!LocalAudioConverter.available(context))
            Text(stringResource(R.string.wavefold_convert_unavailable), color = colors.error)
        current?.let { progress ->
            if (running) {
                Text("${progress.index}/${progress.total} · ${progress.song.title}", color = colors.onBackground)
                if (progress.fraction > 0f) LinearProgressIndicator(progress = { progress.fraction }, modifier = Modifier.fillMaxWidth())
                else LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }
        }
        error?.let { Text(it, color = colors.error) }
        if (cancelled) Text(stringResource(R.string.wavefold_convert_cancelled), color = colors.onSurfaceVariant)
        if (results.isNotEmpty()) {
            val saved = results.count { it.state == LocalAudioConverter.State.SAVED }
            Text(stringResource(R.string.wavefold_convert_result, saved, results.size), style = MaterialTheme.typography.titleMedium)
            // Keep the composition bounded for large albums; the full count remains accurate.
            Column(Modifier.fillMaxWidth().background(colors.surfaceContainer, RoundedCornerShape(22.dp)).padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)) {
                results.takeLast(40).forEach { result ->
                    val label = when (result.state) {
                        LocalAudioConverter.State.SAVED -> result.output.orEmpty()
                        LocalAudioConverter.State.SAME_FORMAT -> stringResource(R.string.wavefold_convert_same_format)
                        LocalAudioConverter.State.UNSUPPORTED -> stringResource(R.string.wavefold_convert_unsupported)
                        LocalAudioConverter.State.FAILED -> stringResource(R.string.failed)
                    }
                    Text("${result.song.title} · $label", color = colors.onBackground, style = MaterialTheme.typography.bodyMedium)
                    result.reason?.let { Text(it, color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodySmall) }
                }
            }
        }
    }
}
