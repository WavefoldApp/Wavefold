package app.wavefold.player.ui.replay

import app.wavefold.player.R

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import app.wavefold.player.data.stats.ReplaySummary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.Locale

/** The gallery starts at the requested highlight; only real listening data is offered. */
@Composable
fun ReplayShareSheet(
    summary: ReplaySummary,
    holder: String,
    memberSince: String?,
    page: ReplayStoryPage?,
    onDismiss: () -> Unit,
) {
    if (!summary.canShareReplayPage(page)) {
        LaunchedEffect(summary, page) { onDismiss() }
        return
    }
    val context = LocalContext.current
    val snapshot = remember { summary }
    val pages = remember(snapshot) {
        ReplayShareGalleryPolicy.pages<ReplayStoryPage?>(null, ReplayStoryPage.ordered) {
            snapshot.canShareReplayPage(it)
        }
    }
    val initial = pages.indexOf(page).coerceAtLeast(0)
    ReplayShareStudio(
        title = stringResource(R.string.share_my_replay),
        pageCount = pages.size,
        cachePrefix = "replay",
        initialPage = initial,
        onDismiss = onDismiss,
        fileLabel = { index -> "${snapshot.label}-${pages[index]?.name?.lowercase(Locale.ROOT) ?: "overview"}" },
        render = { index, aspect, previewOnly ->
            renderAdaptiveReplayPoster(context, snapshot, holder, pages[index], aspect, previewOnly, memberSince)
        },
    )
}

@Composable
internal fun ShareAction(
    label: String,
    icon: ImageVector,
    /** The one that sends it, which is the one that should be reached for. */
    accent: Boolean,
    enabled: Boolean,
    /**
     * The picture has been written out: the button turns into a check and says
     * so, rather than sitting there offering to do it again.
     */
    saved: Boolean = false,
    /** What it says once [saved]; falls back to [label] when null. */
    savedLabel: String? = null,
    /**
     * A non-accent button's fill in place of the theme's, with white on it —
     * for a sheet drawn on the player's dark frost rather than on the theme.
     */
    plainFill: Color? = null,
    /**
     * Working on it — a video being made and written out: a spinner and
     * [busyLabel] in place of the icon and label, until [saved] or back.
     */
    busy: Boolean = false,
    busyLabel: String? = null,
    progress: Int? = null,
    studioStyle: Boolean = false,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val background = when {
        accent -> MaterialTheme.colorScheme.primary
        plainFill != null -> plainFill
        else -> MaterialTheme.colorScheme.surfaceVariant
    }
    val foreground = when {
        accent -> MaterialTheme.colorScheme.onPrimary
        plainFill != null -> Color.White
        else -> MaterialTheme.colorScheme.onSurface
    }
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(if (studioStyle) 22.dp else 14.dp))
            .background(
                if (plainFill != null && !accent) {
                    background.copy(alpha = background.alpha * if (enabled) 1f else 0.4f)
                } else {
                    background.copy(alpha = if (enabled) 1f else 0.4f)
                },
            )
            .clickable(enabled = enabled, onClick = onClick)
            // The sides carried nothing but the label's own advance, so the
            // words sat against the pill's edges; the vertical rhythm is the
            // one the Replay's buttons use.
            .padding(horizontal = if (studioStyle) 12.dp else 18.dp, vertical = 15.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // The icon and the word crossfade rather than swap on a frame, so the
        // change reads as the button settling into its new state instead of
        // flickering between two unrelated ones.
        val state = when {
            busy -> ActionState.BUSY
            saved -> ActionState.SAVED
            else -> ActionState.IDLE
        }
        Crossfade(targetState = state, label = "shareAction") { now ->
            Row(
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (now == ActionState.BUSY) {
                    if (progress != null && progress > 0) {
                        CircularProgressIndicator(
                            progress = { progress / 100f },
                            modifier = Modifier.size(17.dp),
                            strokeWidth = 2.dp,
                            color = foreground,
                        )
                    } else {
                        CircularProgressIndicator(
                            modifier = Modifier.size(17.dp),
                            strokeWidth = 2.dp,
                            color = foreground,
                        )
                    }
                } else {
                    Icon(
                        imageVector = if (now == ActionState.SAVED) Icons.Rounded.Check else icon,
                        contentDescription = null,
                        tint = foreground,
                        modifier = Modifier.size(19.dp),
                    )
                }
                Spacer(Modifier.width(8.dp))
                Text(
                    text = when (now) {
                        ActionState.BUSY -> busyLabel ?: label
                        ActionState.SAVED -> savedLabel ?: label
                        ActionState.IDLE -> label
                    },
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.W700,
                    color = foreground,
                    maxLines = if (studioStyle) 2 else 1,
                    textAlign = TextAlign.Center,
                    overflow = TextOverflow.Ellipsis,
                )
                if (now == ActionState.BUSY && progress != null && progress > 0) {
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "$progress%",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = foreground,
                    )
                }
            }
        }
    }
}

private enum class ActionState { IDLE, BUSY, SAVED }

internal fun sendIntent(uri: Uri) = sendIntent(uri, ReplayImageFileType.PNG)

internal fun sendIntent(uri: Uri, fileType: ReplayImageFileType) = Intent(Intent.ACTION_SEND)
    .setType(fileType.mime)
    .putExtra(Intent.EXTRA_STREAM, uri)
    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)

/**
 * Writes the poster somewhere another app can read it.
 *
 * The app's own cache, exposed through a [FileProvider] rather than by handing
 * out a `file://` path: that has been illegal since API 24, and a content URI is
 * what lets the read grant travel with the intent and expire with it — the other
 * app gets this one picture and nothing else in the folder.
 *
 * Shared with the lyrics card, which writes under its own [fileName] so the two
 * hand-offs can't overwrite each other while the receiving app is still reading.
 */
internal suspend fun cacheForSharing(
    context: Context,
    bitmap: Bitmap,
    fileName: String = "replay.png",
    fileType: ReplayImageFileType = ReplayImageFileType.PNG,
): Uri? = withContext(Dispatchers.IO) {
    runCatching {
        val folder = File(context.cacheDir, SHARE_FOLDER).apply { mkdirs() }
        // One name, overwritten: the folder is a hand-off point, not an album,
        // and a file per share would accumulate megabytes nobody ever looks at.
        val file = File(folder, fileName)
        FileOutputStream(file).use { check(bitmap.compress(fileType.compressFormat, fileType.quality, it)) }
        FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    }.getOrNull()
}

/**
 * Saves the poster to the device's pictures, where a gallery will find it.
 *
 * Through MediaStore, which from API 29 needs no permission at all for a row the
 * app created. Below that it writes into the public Pictures folder directly,
 * which is why the legacy branch exists — and why saving is offered rather than
 * assumed: on an older device it can fail on a permission this app doesn't ask
 * for until a download is started.
 */
internal suspend fun saveToGallery(
    context: Context,
    bitmap: Bitmap,
    label: String,
    prefix: String = "wavefold-replay",
    fileType: ReplayImageFileType = ReplayImageFileType.PNG,
): Boolean = withContext(Dispatchers.IO) {
    val name = "$prefix-${label.replace(' ', '-').lowercase(Locale.ROOT)}.${fileType.extension}"
    runCatching {
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, name)
            put(MediaStore.Images.Media.MIME_TYPE, fileType.mime)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                put(
                    MediaStore.Images.Media.RELATIVE_PATH,
                    "${Environment.DIRECTORY_PICTURES}/Wavefold",
                )
            }
        }
        val uri = context.contentResolver
            .insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
            ?: error("no row")
        context.contentResolver.openOutputStream(uri)?.use {
            check(bitmap.compress(fileType.compressFormat, fileType.quality, it))
        } ?: error("no stream")
        true
    }.getOrDefault(false)
}

private const val SHARE_FOLDER = "shared"
