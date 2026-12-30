package app.wavefold.player.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.wavefold.player.BuildConfig
import app.wavefold.player.R
import app.wavefold.player.data.AppUpdateChecker
import app.wavefold.player.ui.icons.SfIcons
import kotlinx.coroutines.launch

/** An explicit software update page. Network checks never gate local playback. */
@Composable
fun WavefoldUpdatesScreen(contentPadding: PaddingValues, onOpenUpdate: () -> Unit) {
    val state by AppUpdateChecker.checkState.collectAsStateWithLifecycle()
    val update by AppUpdateChecker.available.collectAsStateWithLifecycle()
    val channel by AppUpdateChecker.channel.collectAsStateWithLifecycle()
    val download by AppUpdateChecker.download.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val uri = LocalUriHandler.current

    LaunchedEffect(Unit) {
        if (AppUpdateChecker.checkState.value == AppUpdateChecker.CheckState.Idle) AppUpdateChecker.check()
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(contentPadding)) {
        SettingsPageTitle(stringResource(R.string.wavefold_updates))
        SettingsGroup(header = "Wavefold", topSpacing = 4.dp) {
            Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Wavefold ${BuildConfig.VERSION_NAME}", style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface)
                Text(stringResource(if (channel == AppUpdateChecker.UpdateChannel.BETA) R.string.wavefold_update_beta else R.string.wavefold_update_stable),
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                val status = when (state) {
                    AppUpdateChecker.CheckState.Idle -> stringResource(R.string.wavefold_update_check)
                    AppUpdateChecker.CheckState.Checking -> stringResource(R.string.wavefold_update_checking)
                    AppUpdateChecker.CheckState.Current -> stringResource(R.string.wavefold_update_current)
                    AppUpdateChecker.CheckState.Available -> update?.let { stringResource(R.string.update_available, it.version) }.orEmpty()
                    AppUpdateChecker.CheckState.Failed -> stringResource(R.string.wavefold_update_error)
                    AppUpdateChecker.CheckState.Unsupported -> stringResource(R.string.wavefold_update_test_build)
                }
                Text(status, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface)
            }
            if (update != null) {
                SettingsRowGap()
                SettingsRow(icon = SfIcons.Download, title = stringResource(R.string.software_update),
                    subtitle = "Wavefold ${update?.version}", onClick = onOpenUpdate)
            }
            if (AppUpdateChecker.supported) {
                SettingsRowGap()
                SettingsRow(icon = SfIcons.Cached, title = stringResource(R.string.wavefold_update_check),
                    enabled = state != AppUpdateChecker.CheckState.Checking &&
                        download !is AppUpdateChecker.DownloadState.Downloading &&
                        download !is AppUpdateChecker.DownloadState.Ready,
                    onClick = { scope.launch { AppUpdateChecker.check() } })
            }
        }
        if (AppUpdateChecker.supported) {
            ChoiceGroup(
                header = stringResource(R.string.wavefold_update_channel),
                options = AppUpdateChecker.UpdateChannel.entries,
                selected = channel,
                label = {
                    stringResource(
                        if (it == AppUpdateChecker.UpdateChannel.BETA) R.string.wavefold_update_beta
                        else R.string.wavefold_update_stable,
                    )
                },
                enabled = { state != AppUpdateChecker.CheckState.Checking &&
                    download !is AppUpdateChecker.DownloadState.Downloading },
                footer = stringResource(R.string.wavefold_update_channel_help),
            ) { selected ->
                scope.launch { AppUpdateChecker.selectChannel(context.applicationContext, selected) }
            }
        }
        SettingsGroup(header = "GitHub") {
            SettingsRow(icon = SfIcons.Info, title = stringResource(R.string.wavefold_update_repository),
                subtitle = "WavefoldApp/Wavefold", onClick = { uri.openUri(AppUpdateChecker.REPOSITORY_URL) })
            SettingsRowGap()
            SettingsRow(icon = SfIcons.Download, title = stringResource(R.string.open_releases_page),
                onClick = { uri.openUri(AppUpdateChecker.RELEASES_URL) })
        }
        Spacer(Modifier.height(20.dp))
    }
}
