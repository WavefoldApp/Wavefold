package app.wavefold.player.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.unit.dp

internal val HomeCardInset = 24.dp

/**
 * Standard Home shelf for playlists and mixes. Every settled page contains
 * whole cards inside the same horizontal margins, with no truncated preview.
 * Swipe between pages; a short final page retains the same card widths.
 */
@Composable
internal fun <T> HomePlaylistShelf(
    title: String,
    entries: List<T>,
    itemKey: (T) -> Any,
    card: @Composable (T, Modifier) -> Unit,
) {
    if (entries.isEmpty()) return
    val colors = MaterialTheme.colorScheme
    val gap = 12.dp
    BoxWithConstraints(Modifier.fillMaxWidth().padding(horizontal = HomeCardInset)) {
        val columns = ((maxWidth + gap) / (124.dp + gap)).toInt().coerceIn(1, 4)
        val pageCount = (entries.size + columns - 1) / columns
        val pager = rememberPagerState(pageCount = { pageCount })
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(title, style = MaterialTheme.typography.titleLarge, color = colors.onBackground)
            HorizontalPager(
                state = pager,
                modifier = Modifier.fillMaxWidth().clipToBounds(),
                pageSpacing = gap,
                userScrollEnabled = pageCount > 1,
            ) { page ->
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(gap),
                    verticalAlignment = Alignment.Top,
                ) {
                    repeat(columns) { slot ->
                        val entry = entries.getOrNull(page * columns + slot)
                        if (entry != null) {
                            key(itemKey(entry)) { card(entry, Modifier.weight(1f)) }
                        } else {
                            Spacer(Modifier.weight(1f))
                        }
                    }
                }
            }
            if (pageCount in 2..8) {
                Row(
                    Modifier.align(Alignment.CenterHorizontally),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    repeat(pageCount) { page ->
                        Box(Modifier.size(5.dp).background(
                            if (pager.currentPage == page) colors.primary
                            else colors.onSurfaceVariant.copy(alpha = .35f),
                            CircleShape,
                        ))
                    }
                }
            }
        }
    }
}
