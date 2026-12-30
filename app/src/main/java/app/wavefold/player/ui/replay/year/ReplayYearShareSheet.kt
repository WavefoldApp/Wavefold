package app.wavefold.player.ui.replay.year

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import app.wavefold.player.R
import app.wavefold.player.ui.replay.ReplayShareStudio
import app.wavefold.player.ui.replay.ReplayShareGalleryPolicy
import app.wavefold.player.ui.replay.renderAdaptiveYearPoster
import java.util.Locale

/** All eligible Recap highlights retain their annual identity in the export gallery. */
@Composable
fun ReplayYearShareSheet(year: ReplayYear, slide: YearSlide, onDismiss: () -> Unit) {
    if (!year.canShare(slide)) {
        LaunchedEffect(year, slide) { onDismiss() }
        return
    }
    val context = LocalContext.current
    val snapshot = remember { year }
    val pages = remember(snapshot) {
        ReplayShareGalleryPolicy.pages(YearSlide.SUMMARY, snapshot.slides, snapshot::canShare)
    }
    ReplayShareStudio(
        title = stringResource(R.string.wavefold_recap_edition_share),
        pageCount = pages.size,
        cachePrefix = "recap",
        initialPage = pages.indexOf(slide).coerceAtLeast(0),
        onDismiss = onDismiss,
        fileLabel = { index -> "${snapshot.year}-${pages[index].name.lowercase(Locale.ROOT)}" },
        render = { index, aspect, previewOnly ->
            renderAdaptiveYearPoster(context, snapshot, pages[index], aspect, previewOnly)
        },
    )
}
