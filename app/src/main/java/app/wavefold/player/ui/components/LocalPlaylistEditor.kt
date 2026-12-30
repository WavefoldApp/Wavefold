package app.wavefold.player.ui.components

import android.content.ActivityNotFoundException
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddPhotoAlternate

import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme

import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import app.wavefold.player.R
import app.wavefold.player.data.LocalPlaylistCovers
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal data class LocalPlaylistEditTarget(
    val browseId: String,
    val scope: String,
    val title: String,
    val description: String,
    val coverFileName: String?,
    val fallbackArtwork: String?,
    val coverOnly: Boolean = false,
)

@Composable
internal fun LocalPlaylistEditor(
    target: LocalPlaylistEditTarget,
    onDismiss: () -> Unit,
    onSave: (String, String, String?) -> Boolean,
) {
    val context = LocalContext.current.applicationContext
    val coroutine = rememberCoroutineScope()
    var title by rememberSaveable(target.browseId) { mutableStateOf(target.title) }
    var description by rememberSaveable(target.browseId) { mutableStateOf(target.description) }
    var removeCover by rememberSaveable(target.browseId) { mutableStateOf(false) }
    // GetContent grants a temporary URI; never store the URI in the playlist.
    var selection by rememberSaveable(target.browseId) { mutableStateOf<Uri?>(null) }
    var busy by remember { mutableStateOf(false) }
    var error by rememberSaveable(target.browseId) { mutableStateOf(false) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) {
            selection = uri
            removeCover = false
            error = false
        }
    }
    val coverLabel = stringResource(R.string.local_playlist_editor_cover)
    val artwork = selection ?: (if (removeCover) null else
        LocalPlaylistCovers.url(context, target.scope, target.coverFileName)) ?: target.fallbackArtwork

    WavefoldOptionsDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        title = { Text(stringResource(if (target.coverOnly) R.string.local_playlist_editor_cover else R.string.local_playlist_editor_title)) },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth().heightIn(max = 420.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(
                    modifier = Modifier.align(Alignment.CenterHorizontally).size(100.dp)
                        .clip(RoundedCornerShape(20.dp)).background(MaterialTheme.colorScheme.surfaceContainerHighest)
                        .clickable(enabled = !busy, onClickLabel = coverLabel, role = Role.Button) {
                            try {
                                picker.launch("image/*")
                            } catch (_: ActivityNotFoundException) {
                                error = true
                            }
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    if (artwork != null) {
                        AsyncImage(artwork, null, Modifier.size(100.dp), contentScale = ContentScale.Fit)
                    } else {
                        Icon(Icons.Rounded.AddPhotoAlternate, contentDescription = null)
                    }
                }
                TextButton(
                    modifier = Modifier.align(Alignment.CenterHorizontally),
                    enabled = !busy,
                    onClick = {
                        try {
                            picker.launch("image/*")
                        } catch (_: ActivityNotFoundException) {
                            error = true
                        }
                    },
                ) { Text(coverLabel) }
                if (selection != null || (!removeCover && target.coverFileName != null)) {
                    TextButton(enabled = !busy, onClick = {
                        selection = null
                        removeCover = true
                        error = false
                    }) { Text(stringResource(R.string.local_playlist_editor_reset_cover)) }
                }
                if (!target.coverOnly) {
                WavefoldFormField(
                    value = title, onValueChange = { title = it.take(120) },
                    label = stringResource(R.string.local_playlist_editor_name),
                    modifier = Modifier.fillMaxWidth(), enabled = !busy,
                )
                WavefoldFormField(
                    value = description, onValueChange = { description = it.take(1000) },
                    label = stringResource(R.string.local_playlist_editor_description),
                    modifier = Modifier.fillMaxWidth(), minLines = 2, maxLines = 5, enabled = !busy,
                )
                }
                if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                if (error) Text(
                    stringResource(R.string.local_playlist_editor_error),
                    color = MaterialTheme.colorScheme.error,
                )
            }
        },
        confirmButton = {
            TextButton(enabled = !busy && (target.coverOnly || title.isNotBlank()), onClick = {
                val picked = selection
                busy = true
                error = false
                coroutine.launch {
                    try {
                        val imported = picked?.let { uri ->
                            withContext(Dispatchers.IO) { LocalPlaylistCovers.copy(context, target.scope, uri) }
                        }
                        val fileName = imported ?: target.coverFileName.takeUnless { removeCover }
                        if (onSave(title, description, fileName)) onDismiss()
                        else {
                            imported?.let { name ->
                                withContext(Dispatchers.IO) { LocalPlaylistCovers.discard(context, target.scope, name) }
                            }
                            error = true
                        }
                    } catch (_: IOException) {
                        error = true
                    } catch (_: SecurityException) {
                        error = true
                    } finally {
                        busy = false
                    }
                }
            }) { Text(stringResource(R.string.save)) }
        },
        dismissButton = {
            TextButton(enabled = !busy, onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
        },
    )
}
