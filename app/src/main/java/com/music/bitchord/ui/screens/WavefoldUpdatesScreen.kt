package com.music.bitchord.ui.screens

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
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.music.bitchord.BuildConfig
import com.music.bitchord.R
import com.music.bitchord.data.AppUpdateChecker
import com.music.bitchord.ui.icons.SfIcons
import kotlinx.coroutines.launch

/** An explicit software update page. Network checks never gate local playback. */
@Composable
fun WavefoldUpdatesScreen(contentPadding: PaddingValues, onOpenUpdate: () -> Unit) {
    val state by AppUpdateChecker.checkState.collectAsStateWithLifecycle()
    val update by AppUpdateChecker.available.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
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
                Text(stringResource(if (AppUpdateChecker.betaChannel) R.string.wavefold_update_beta else R.string.wavefold_update_stable),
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
                RowDivider()
                SettingsRow(icon = SfIcons.Download, title = stringResource(R.string.software_update),
                    subtitle = "Wavefold ${update?.version}", onClick = onOpenUpdate)
            }
            if (AppUpdateChecker.supported) {
                RowDivider()
                SettingsRow(icon = SfIcons.Cached, title = stringResource(R.string.wavefold_update_check),
                    enabled = state != AppUpdateChecker.CheckState.Checking,
                    onClick = { scope.launch { AppUpdateChecker.check() } })
            }
        }
        SettingsGroup(header = "GitHub") {
            SettingsRow(icon = SfIcons.Info, title = stringResource(R.string.wavefold_update_repository),
                subtitle = "WavefoldApp/Wavefold", onClick = { uri.openUri(AppUpdateChecker.REPOSITORY_URL) })
            RowDivider()
            SettingsRow(icon = SfIcons.Download, title = stringResource(R.string.open_releases_page),
                onClick = { uri.openUri(AppUpdateChecker.RELEASES_URL) })
        }
        Spacer(Modifier.height(20.dp))
    }
}
