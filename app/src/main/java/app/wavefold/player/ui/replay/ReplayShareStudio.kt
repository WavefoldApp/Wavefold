package app.wavefold.player.ui.replay

import android.content.Intent
import android.graphics.Bitmap
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.wavefold.player.R
import app.wavefold.player.data.settings.AppSettings
import app.wavefold.player.ui.icons.WavefoldIcons
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

/** Full-window editorial gallery. Small neighboring previews never become export files.
 * Only the settled page is rendered at export resolution, and all actions are locked
 * while a page is moving, rendering, or being written.
 */
@Composable
internal fun ReplayShareStudio(
    title: String,
    pageCount: Int,
    cachePrefix: String,
    initialPage: Int,
    onDismiss: () -> Unit,
    fileLabel: (Int) -> String,
    render: suspend (Int, ReplayImageAspect, Boolean) -> Bitmap,
) {
    if (pageCount == 0) return
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val pager = rememberPagerState(initialPage = initialPage, pageCount = { pageCount })
    var aspect by remember { mutableStateOf(ReplayImageAspect.STORY) }
    var fileType by remember { mutableStateOf(ReplayImageFileType.PNG) }
    val selected = pager.settledPage
    var picture by remember(selected, aspect) { mutableStateOf<Bitmap?>(null) }
    var renderFailed by remember(selected, aspect) { mutableStateOf(false) }
    var saved by remember(selected, aspect, fileType) { mutableStateOf(false) }
    var exportFailed by remember(selected, aspect, fileType) { mutableStateOf(false) }
    var writing by remember { mutableStateOf(false) }
    val renderPage by rememberUpdatedState(render)
    LaunchedEffect(selected, aspect) {
        try {
            picture = renderPage(selected, aspect, false)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            renderFailed = true
        }
    }
    val stationary = !pager.isScrollInProgress && pager.currentPage == selected
    val ready = ReplayShareGalleryPolicy.canExport(picture != null, pager.currentPage,
        selected, pager.isScrollInProgress, writing)

    // Sampling the exported background (not loading the album again) keeps
    // the surround in tune with the selected image and costs one pixel read.
    val base = Color(0xFF161217)
    val tint = remember(picture) {
        picture?.let { lerp(base, Color(it.getPixel(it.width / 8, it.height / 16)), .55f) } ?: base
    }
    val reduceMotion by AppSettings.reduceAnimation.collectAsStateWithLifecycle()
    val animatedTint by animateColorAsState(tint,
        animationSpec = if (reduceMotion) snap() else tween(220), label = "shareBackdrop")
    val ink = Color(0xFFFFF0F4)
    val panel = Color(0xFF352D3A)
    Dialog(
        onDismissRequest = { if (!writing) onDismiss() },
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
            dismissOnClickOutside = false,
            dismissOnBackPress = !writing,
        ),
    ) {
        MaterialTheme(colorScheme = darkColorScheme(
            primary = ink, onPrimary = base, background = base, onBackground = ink,
            surface = panel, onSurface = ink, surfaceVariant = panel,
            onSurfaceVariant = Color(0xFFD1C2CF), outlineVariant = Color(0xFF615261),
        )) {
            BoxWithConstraints(
                Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(animatedTint, base)))
                    .statusBarsPadding().navigationBarsPadding(),
                contentAlignment = Alignment.TopCenter,
            ) {
                val availableHeight = maxHeight
                val studioWidth = minOf(maxWidth, 600.dp)
                val posterWidth = minOf(studioWidth * .73f,
                    (availableHeight - 250.dp).coerceIn(180.dp, 520.dp) * aspect.ratio)
                val posterHeight = posterWidth / aspect.ratio
                val peek = (studioWidth - posterWidth) / 2
                Column(
                    Modifier.width(studioWidth).verticalScroll(rememberScrollState()).padding(bottom = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        IconButton(onClick = onDismiss, enabled = !writing,
                            modifier = Modifier.clip(RoundedCornerShape(24.dp)).background(panel)) {
                            Icon(Icons.Rounded.Close, stringResource(R.string.close_replay), tint = ink)
                        }
                        Text(title, Modifier.weight(1f).padding(horizontal = 8.dp),
                            style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold,
                            color = ink, textAlign = TextAlign.Center)
                        Spacer(Modifier.size(48.dp))
                    }
                    HorizontalPager(
                        state = pager,
                        contentPadding = PaddingValues(horizontal = peek),
                        pageSpacing = 16.dp,
                        userScrollEnabled = !writing,
                        modifier = Modifier.fillMaxWidth().height(posterHeight),
                    ) { index ->
                        // Render only pages composed by the pager. Side previews
                        // have a 480px edge; the exported bitmap is separate.
                        var thumbnail by remember(index, aspect) { mutableStateOf<Bitmap?>(null) }
                        LaunchedEffect(index, aspect, index == selected) {
                            if (index == selected || thumbnail != null) return@LaunchedEffect
                            try {
                                thumbnail = renderPage(index, aspect, true)
                            } catch (cancelled: CancellationException) {
                                throw cancelled
                            } catch (_: Exception) {
                                // A neighboring thumbnail is optional; the selected
                                // full-size render reports its own error.
                            }
                        }
                        val current = if (index == selected) picture ?: thumbnail else thumbnail
                        val shape = RoundedCornerShape(20.dp)
                        Box(
                            Modifier.fillMaxWidth().height(posterHeight).clip(shape).background(panel)
                                .border(1.dp, ink.copy(alpha = .22f), shape),
                            contentAlignment = Alignment.Center,
                        ) {
                            if (current != null) Image(
                                current.asImageBitmap(), "$title · ${index + 1}/$pageCount",
                                Modifier.fillMaxSize(), contentScale = ContentScale.Fit,
                            ) else if (index == selected && renderFailed) {
                                Text(stringResource(R.string.couldnt_draw_picture),
                                    Modifier.padding(14.dp), textAlign = TextAlign.Center)
                            } else CircularProgressIndicator(Modifier.size(26.dp))
                        }
                    }
                    if (pageCount > 1) {
                        Row(horizontalArrangement = Arrangement.spacedBy(5.dp),
                            verticalAlignment = Alignment.CenterVertically) {
                            repeat(pageCount) { index ->
                                Box(Modifier.width(if (index == pager.currentPage) 12.dp else 5.dp)
                                    .height(5.dp).clip(RoundedCornerShape(3.dp))
                                    .background(ink.copy(alpha = if (index == pager.currentPage) 1f else .32f)))
                            }
                        }
                    }
                    Column(Modifier.fillMaxWidth().padding(horizontal = 18.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        ReplayShareFormatControls(aspect, { if (!writing) aspect = it }, fileType,
                            { if (!writing) fileType = it }, enabled = !writing && stationary)
                        if (exportFailed) Text(stringResource(R.string.replay_export_failed),
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically) {
                            IconButton(
                                enabled = ready && !saved,
                                modifier = Modifier.size(width = 62.dp, height = 54.dp)
                                    .clip(RoundedCornerShape(20.dp)).background(panel),
                                onClick = {
                                    val image = picture ?: return@IconButton
                                    val chosenType = fileType
                                    val label = "${fileLabel(selected)}-${aspect.slug}"
                                    writing = true
                                    scope.launch {
                                        try {
                                            saved = saveToGallery(context, image, label, fileType = chosenType)
                                            exportFailed = !saved
                                        } finally { writing = false }
                                    }
                                },
                            ) {
                                Icon(if (saved) Icons.Rounded.Check else WavefoldIcons.Download,
                                    stringResource(if (saved) R.string.saved else R.string.save))
                            }
                            ShareAction(
                                label = stringResource(R.string.share),
                                icon = WavefoldIcons.Share,
                                accent = true,
                                enabled = ready,
                                busy = writing,
                                studioStyle = true,
                                modifier = Modifier.weight(1f),
                            ) {
                                val image = picture ?: return@ShareAction
                                val chosenType = fileType
                                val label = "$cachePrefix-${selected}-${aspect.slug}.${chosenType.extension}"
                                writing = true
                                scope.launch {
                                    try {
                                        val uri = cacheForSharing(context, image, label, chosenType)
                                        if (uri == null) exportFailed = true
                                        else {
                                            context.startActivity(Intent.createChooser(sendIntent(uri, chosenType), title))
                                            onDismiss()
                                        }
                                    } catch (_: android.content.ActivityNotFoundException) {
                                        exportFailed = true
                                    } finally { writing = false }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
