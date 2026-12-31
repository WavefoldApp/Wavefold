package app.wavefold.player.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import android.text.format.Formatter
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.Surface
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.semantics.Role
import app.wavefold.player.BuildConfig
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.halilibo.richtext.markdown.Markdown
import com.halilibo.richtext.ui.RichTextStyle
import com.halilibo.richtext.ui.material3.RichText
import app.wavefold.player.R
import app.wavefold.player.data.AppUpdateChecker

/** UIAlertController's own metrics: fixed narrow width, 14pt corner, 44pt rows. */
internal val ALERT_WIDTH = 270.dp
internal val ALERT_CORNER = 14.dp
internal val ACTION_HEIGHT = 44.dp

/**
 * The dim behind the alert. Flat on purpose — the glass is the card, and
 * blurring the wallpaper *behind* it too leaves nothing for the card to be
 * frosted against, which is what made this read as a grey box before.
 */
internal val SCRIM_COLOR = Color.Black.copy(alpha = 0.28f)

/** Rounded, self-contained update card. The old alert helpers below remain
 * available to unrelated dialogs. Downloads still use the verified installer.
 */
@Composable
fun UpdateAvailableDialog(
    version: String,
    notes: String?,
    onDismiss: () -> Unit,
    onDownload: () -> Unit,
    onCancelDownload: () -> Unit,
    onInstall: () -> Unit,
    onOpenReleasePage: () -> Unit,
    modifier: Modifier = Modifier,
    apkSize: Long? = null,
    hasApk: Boolean = true,
) {
    val state by AppUpdateChecker.download.collectAsStateWithLifecycle()
    val channel by AppUpdateChecker.channel.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(28.dp)
    val header: @Composable () -> Unit = {
        Row(verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(Modifier.size(50.dp).clip(RoundedCornerShape(15.dp))
                .background(colors.primary.copy(alpha = 0.16f)), contentAlignment = Alignment.Center) {
                Icon(painterResource(R.drawable.ic_logo), null, tint = colors.primary, modifier = Modifier.size(30.dp))
            }
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.software_update), style = MaterialTheme.typography.headlineSmall,
                    color = colors.onSurface)
                Text("Wavefold $version", style = MaterialTheme.typography.titleMedium, color = colors.primary)
            }
        }
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp))
            .background(colors.surfaceVariant).padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("Wavefold ${BuildConfig.VERSION_NAME} → $version",
                style = MaterialTheme.typography.bodyMedium, color = colors.onSurface)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(stringResource(channel.updateChannelLabel()),
                    style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceVariant)
                apkSize?.takeIf { it > 0 }?.let {
                    Text(Formatter.formatShortFileSize(context, it), style = MaterialTheme.typography.labelMedium,
                        color = colors.onSurfaceVariant)
                }
            }
            Text(when (state) {
                is AppUpdateChecker.DownloadState.Downloading -> stringResource(R.string.update_downloading_body, version)
                is AppUpdateChecker.DownloadState.Ready -> stringResource(R.string.update_ready_body, version)
                is AppUpdateChecker.DownloadState.Failed -> stringResource(R.string.update_failed_body, version)
                else -> stringResource(R.string.update_available_body, version)
            }, style = MaterialTheme.typography.bodyMedium, color = colors.onSurface)
            val downloading = state as? AppUpdateChecker.DownloadState.Downloading
            if (downloading != null) {
                val fraction = downloading.fraction.takeIf { it.isFinite() && it >= 0f }?.coerceIn(0f, 1f)
                if (fraction == null) {
                    LinearProgressIndicator(Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)))
                } else {
                    Box(Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp))
                        .background(colors.onSurface.copy(alpha = 0.14f))) {
                        Box(Modifier.fillMaxWidth(fraction).height(6.dp).clip(RoundedCornerShape(3.dp))
                            .background(colors.primary))
                    }
                    Text(java.text.NumberFormat.getPercentInstance().format(fraction.toDouble()),
                        style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceVariant)
                }
            }
            if (state is AppUpdateChecker.DownloadState.Failed) Text(
                (state as AppUpdateChecker.DownloadState.Failed).message,
                style = MaterialTheme.typography.bodySmall, color = colors.error,
            )
        }
    }
    val description: @Composable () -> Unit = {
        if (!notes.isNullOrBlank()) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.whats_new), style = MaterialTheme.typography.titleMedium,
                    color = colors.onSurface)
                CompositionLocalProvider(LocalContentColor provides colors.onSurface) {
                    RichText(style = RichTextStyle.Default) { Markdown(notes.take(24_000)) }
                }
            }
        }
    }
    val actions: @Composable () -> Unit = {
        when (state) {
            is AppUpdateChecker.DownloadState.Downloading -> {
                UpdateCardAction(stringResource(R.string.cancel), false, onCancelDownload)
                UpdateCardAction(stringResource(R.string.later), false, onDismiss)
            }
            is AppUpdateChecker.DownloadState.Ready -> {
                UpdateCardAction(stringResource(R.string.install_now), true, onInstall)
                UpdateCardAction(stringResource(R.string.later), false, onDismiss)
            }
            is AppUpdateChecker.DownloadState.Failed -> {
                UpdateCardAction(stringResource(R.string.try_again), true, onDownload)
                UpdateCardAction(stringResource(R.string.open_releases_page), false, onOpenReleasePage)
                UpdateCardAction(stringResource(R.string.later), false, onDismiss)
            }
            else -> {
                UpdateCardAction(stringResource(if (hasApk) R.string.download_now else R.string.open_releases_page),
                    true, onDownload)
                UpdateCardAction(stringResource(R.string.remind_me_later), false, onDismiss)
            }
        }
    }
    // A platform dialog owns its window and system insets. No dependency
    // on a Haze source or the Home content underneath.
    Dialog(onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = true)) {
        BoxWithConstraints(Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
            contentAlignment = Alignment.Center) {
            val cardHeight = maxHeight
            val compact = maxHeight < 440.dp || LocalDensity.current.fontScale > 1.35f
            Surface(modifier = modifier.widthIn(max = 420.dp).fillMaxWidth().heightIn(max = cardHeight),
                shape = shape, color = colors.surface.copy(alpha = 1f)) {
                if (compact) {
                    Column(Modifier.verticalScroll(rememberScrollState()).padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        header()
                        actions()
                        description()
                    }
                } else {
                    Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(14.dp)) {
                            header()
                            description()
                        }
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) { actions() }
                    }
                }
            }
        }
    }
}

@Composable
internal fun UpdateCardAction(label: String, primary: Boolean, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Box(
        Modifier.fillMaxWidth().heightIn(min = 48.dp).clip(RoundedCornerShape(16.dp))
            .background(if (primary) colors.primary else colors.surfaceVariant)
            .clickable(role = Role.Button, onClick = onClick).padding(horizontal = 14.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, style = MaterialTheme.typography.titleMedium,
            color = if (primary) colors.onPrimary else colors.onSurface, textAlign = TextAlign.Center)
    }
}

/**
 * Full-bleed action row. Tinted rather than filled, so the two read as equals
 * in weight and only the font differentiates the default action — the alert's
 * whole point is that neither choice is a trap.
 *
 * [destructive] is the one exception to that: an action that deletes something
 * is red in this lineage, because the point there *is* to break the symmetry.
 * It stays a plain row rather than a filled button, so it reads as a warning
 * and not as the thing to press.
 */
@Composable
internal fun AlertAction(
    label: String,
    emphasised: Boolean,
    onClick: () -> Unit,
    enabled: Boolean = true,
    destructive: Boolean = false,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(ACTION_HEIGHT)
            // iOS washes the whole row instead of drawing a ripple inside it.
            .background(
                if (pressed) MaterialTheme.colorScheme.onSurface.copy(alpha = 0.09f) else Color.Transparent,
            )
            .clickable(
                enabled = enabled,
                indication = null,
                interactionSource = interactionSource,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge.copy(
                fontSize = 17.sp,
                fontWeight = if (emphasised) FontWeight.W600 else FontWeight.W400,
            ),
            color = (if (destructive) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary)
                .copy(alpha = if (enabled) 1f else 0.4f),
        )
    }
}

/** Hairline separator — [HorizontalDivider][androidx.compose.material3.HorizontalDivider]'s 1dp reads as a bar at this scale. */
@Composable
internal fun AlertRule(modifier: Modifier = Modifier) {
    Box(
        modifier
            .fillMaxWidth()
            .height(0.5.dp)
            .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.14f)),
    )
}
