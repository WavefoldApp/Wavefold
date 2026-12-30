package app.wavefold.player.ui.components

import android.content.ActivityNotFoundException
import android.content.SharedPreferences
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import app.wavefold.player.R
import app.wavefold.player.data.LocalArtistArtwork
import app.wavefold.player.ui.icons.SfIcons
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
internal fun rememberLocalArtistArtwork(browseId: String?): String? {
    val context = LocalContext.current.applicationContext
    val key = LocalArtistArtwork.key(browseId) ?: return null
    val prefs = remember(context) { LocalArtistArtwork.preferences(context) }
    var portrait by remember(context,key) { mutableStateOf(LocalArtistArtwork.url(context,browseId)) }
    DisposableEffect(prefs,key) {
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, changed ->
            if (changed == key || changed == null) portrait = LocalArtistArtwork.url(context,browseId)
        }
        prefs.registerOnSharedPreferenceChangeListener(listener)
        portrait = LocalArtistArtwork.url(context,browseId)
        onDispose { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
    }
    return portrait
}

/** Action inside FrostedTopBar's shared animated capsule; no second background. */
@Composable
internal fun LocalArtistPhotoButton(browseId: String, modifier: Modifier = Modifier) {
    if (LocalArtistArtwork.key(browseId) == null) return
    val context = LocalContext.current.applicationContext
    val scope = rememberCoroutineScope()
    val portrait = rememberLocalArtistArtwork(browseId)
    var busy by remember(browseId) { mutableStateOf(false) }
    var menu by remember(browseId) { mutableStateOf(false) }
    val error = { Toast.makeText(context,R.string.local_profile_photo_error,Toast.LENGTH_SHORT).show() }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null && !busy) {
            busy = true
            scope.launch {
                try { withContext(Dispatchers.IO) { LocalArtistArtwork.save(context,browseId,uri) } }
                catch (_: IOException) { error() }
                catch (_: SecurityException) { error() }
                finally { busy = false }
            }
        }
    }
    val choose = {
        menu = false
        try { picker.launch("image/*") } catch (_: ActivityNotFoundException) { error() }
    }
    Box(modifier) {
        IconButton(
            enabled = !busy,
            onClick = { if (portrait == null) choose() else menu = true },
            modifier = Modifier.size(44.dp),
        ) {
            if (busy) CircularProgressIndicator(Modifier.size(20.dp),color=MaterialTheme.colorScheme.onSurface,strokeWidth=2.dp)
            else Icon(SfIcons.Pencil,stringResource(R.string.local_profile_change_photo),tint=MaterialTheme.colorScheme.onSurface,modifier=Modifier.size(20.dp))
        }
        if (menu && portrait != null) {
            Popup(alignment=Alignment.BottomEnd,onDismissRequest={menu=false},properties=PopupProperties(focusable=true)) {
                Column(Modifier.width(246.dp).iosMenuPanel()) {
                    IosMenuContents {
                        IosMenuRow(stringResource(R.string.local_profile_change_photo),Icons.Rounded.AddPhotoAlternate,choose)
                        IosMenuSeparator()
                        IosMenuRow(stringResource(R.string.local_profile_remove_photo),SfIcons.Trash,{
                            menu=false
                            if (!busy) {
                                busy=true
                                scope.launch {
                                    try { withContext(Dispatchers.IO) { LocalArtistArtwork.remove(context,browseId) } }
                                    catch (_: IOException) { error() }
                                    finally { busy=false }
                                }
                            }
                        },labelColor=MaterialTheme.colorScheme.error,iconTint=MaterialTheme.colorScheme.error)
                    }
                }
            }
        }
    }
}
