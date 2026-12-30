package app.wavefold.player.ui.replay.year

import android.content.Intent
import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.IosShare
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.wavefold.player.R
import app.wavefold.player.ui.replay.ShareAction
import app.wavefold.player.ui.replay.ReplayImageAspect
import app.wavefold.player.ui.replay.ReplayImageFileType
import app.wavefold.player.ui.replay.ReplayShareFormatControls
import app.wavefold.player.ui.replay.rememberReplayFormattedImage
import app.wavefold.player.ui.replay.renderAdaptiveYearPoster
import app.wavefold.player.ui.replay.cacheForSharing
import app.wavefold.player.ui.replay.saveToGallery
import app.wavefold.player.ui.replay.sendIntent
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Sharing a card of the year story: the card itself, as it stood when it had
 * finished playing, not one of the ordinary Replay's posters.
 *
 * The card is laid out at full story size and drawn into a layer that the
 * preview shows scaled down, and once its artwork has had a moment to arrive
 * that layer is read back as the picture. So what is sent is what was seen,
 * at the phone's own resolution, with nothing drawn twice by hand.
 */
@Composable
fun ReplayYearShareSheet(year: ReplayYear, slide: YearSlide, onDismiss: () -> Unit) {
    if (!year.canShare(slide)) {
        LaunchedEffect(year, slide) { onDismiss() }
        return
    }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val layer = rememberGraphicsLayer()
    var original by remember(year, slide) { mutableStateOf<Bitmap?>(null) }
    var aspect by remember { mutableStateOf(ReplayImageAspect.STORY) }
    var fileType by remember { mutableStateOf(ReplayImageFileType.PNG) }
    var saved by remember(aspect, fileType) { mutableStateOf(false) }
    var writing by remember { mutableStateOf(false) }
    var exportFailed by remember(aspect, fileType) { mutableStateOf(false) }
    var adapted by remember(year, slide, aspect) { mutableStateOf<Bitmap?>(null) }
    var renderFailed by remember(year, slide, aspect) { mutableStateOf(false) }
    val storyPicture = rememberReplayFormattedImage(
        original.takeIf { aspect == ReplayImageAspect.STORY }, ReplayImageAspect.STORY)
    val picture = if (aspect == ReplayImageAspect.STORY) storyPicture else adapted

    LaunchedEffect(year, slide, aspect) {
        if (aspect == ReplayImageAspect.STORY) {
            if (original != null) return@LaunchedEffect
            // Story images retain the fully rendered story. Other formats
            // reflow the underlying data onto their exact target canvas.
            delay(SETTLE_MS)
            original = runCatching {
                layer.toImageBitmap().asAndroidBitmap().copy(Bitmap.Config.ARGB_8888, false)
            }.onFailure { renderFailed = true }.getOrNull()
        } else {
            adapted = runCatching { renderAdaptiveYearPoster(context, year, slide, aspect) }
                .onFailure { renderFailed = true }.getOrNull()
        }
    }

    Column(
        Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp)
            .padding(bottom = 20.dp),
    ) {
        Text(
            text = stringResource(R.string.share_my_replay),
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.W800,
            color = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier.padding(bottom = 4.dp),
        )
        Text(
            text = stringResource(R.string.replay_share_card_description),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(16.dp))

        BoxWithConstraints(
            Modifier
                .fillMaxWidth(if (aspect == ReplayImageAspect.STORY) 0.38f else 0.62f)
                .align(Alignment.CenterHorizontally)
                .aspectRatio(aspect.ratio)
                .clip(RoundedCornerShape(18.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant),
            contentAlignment = Alignment.Center,
        ) {
            val captured = picture
            if (captured != null) {
                Image(
                    bitmap = captured.asImageBitmap(),
                    contentDescription = stringResource(R.string.your_replay),
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize(),
                )
            } else if (renderFailed) {
                Text(stringResource(R.string.couldnt_draw_picture), color = MaterialTheme.colorScheme.error)
            } else if (aspect == ReplayImageAspect.STORY && original == null) {
                // The card at full size, shrunk to the preview; the layer it is
                // recorded into sits inside the shrinking, so it keeps every pixel.
                val scale = minOf(maxWidth / CARD_WIDTH.dp, maxHeight / CARD_HEIGHT.dp)
                YearCardStill(
                    year = year,
                    slide = slide,
                    modifier = Modifier
                        .requiredSize(CARD_WIDTH.dp, CARD_HEIGHT.dp)
                        .graphicsLayer {
                            scaleX = scale
                            scaleY = scale
                        }
                        .drawWithContent {
                            layer.record { this@drawWithContent.drawContent() }
                            drawLayer(layer)
                        }
                        .clipToBounds(),
                )
                CircularProgressIndicator(Modifier.align(Alignment.Center))
            } else {
                CircularProgressIndicator(Modifier.align(Alignment.Center))
            }
        }

        Spacer(Modifier.height(14.dp))
        ReplayShareFormatControls(aspect, { if (!writing) aspect = it }, fileType, { if (!writing) fileType = it })
        if (exportFailed) Text(stringResource(R.string.replay_export_failed), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
        Spacer(Modifier.height(16.dp))

        val ready = picture != null
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            ShareAction(
                label = if (saved) stringResource(R.string.saved) else stringResource(R.string.save),
                icon = Icons.Rounded.Download,
                accent = false,
                enabled = ready && !saved && !writing,
                modifier = Modifier.weight(1f),
            ) {
                val image = picture ?: return@ShareAction
                val chosenType = fileType
                val chosenAspect = aspect
                writing = true
                scope.launch {
                    try {
                        saved = saveToGallery(context, image, "${year.year}-${slide.name.lowercase()}-${chosenAspect.slug}", fileType = chosenType)
                        exportFailed = !saved
                    } finally { writing = false }
                }
            }
            ShareAction(
                label = stringResource(R.string.share),
                icon = Icons.Rounded.IosShare,
                accent = true,
                enabled = ready && !writing,
                modifier = Modifier.weight(1f),
            ) {
                val image = picture ?: return@ShareAction
                val chosenType = fileType
                val chosenAspect = aspect
                writing = true
                scope.launch {
                    try {
                        val uri = cacheForSharing(context, image, "replay-year-${chosenAspect.slug}.${chosenType.extension}", chosenType)
                        if (uri == null) {
                            exportFailed = true
                            return@launch
                        }
                        context.startActivity(
                            Intent.createChooser(sendIntent(uri, chosenType), context.getString(R.string.share_your_replay)),
                        )
                        onDismiss()
                    } catch (_: android.content.ActivityNotFoundException) {
                        exportFailed = true
                    } finally { writing = false }
                }
            }
        }
    }
}

/** The card's size as the picture is drawn, in dp: a phone's width, at the story's 9:16. */
private const val CARD_WIDTH = 405f
private const val CARD_HEIGHT = 720f

private const val SETTLE_MS = 1_200L
