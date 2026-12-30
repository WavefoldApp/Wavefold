package app.wavefold.player.ui.replay

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.wavefold.player.R
import app.wavefold.player.data.stats.ReplaySummary
import app.wavefold.player.ui.components.PAGE_GUTTER
import app.wavefold.player.ui.icons.WavefoldIcons
import java.text.NumberFormat
import java.time.LocalDate
import java.util.Locale

/** One calm visual overview, independent of the credit-card view in Library. */
@Composable
internal fun ReplayOverview(
    summary: ReplaySummary,
    dark: Boolean,
    onOpenStory: (ReplayStoryPage) -> Unit,
) {
    val context = LocalContext.current
    val today = LocalDate.now()
    val buckets = remember(summary, today) { editorialBuckets(summary.period, summary.dailyListening, today, Locale.getDefault()) }
    val numberFormat = NumberFormat.getIntegerInstance()
    val heroInk = Color.White
    val heroAccent = Color(0xFFFFB6D4)
    Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = PAGE_GUTTER + 4.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(
            Modifier.fillMaxWidth()
                .clip(RoundedCornerShape(26.dp))
                .background(
                    Brush.linearGradient(
                        if (dark) listOf(Color(0xFF652C50), Color(0xFF37223F), Color(0xFF261D39))
                        else listOf(Color(0xFF923D6A), Color(0xFF66365F), Color(0xFF4A3057)),
                    ),
                )
                .clickable { onOpenStory(ReplayStoryPage.MINUTES) }
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    stringResource(R.string.minutes_listened).uppercase(Locale.getDefault()),
                    color = heroAccent,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.W700,
                    letterSpacing = 1.1.sp,
                    modifier = Modifier.weight(1f),
                )
                Icon(
                    WavefoldIcons.ChevronRight,
                    contentDescription = null,
                    tint = heroInk.copy(alpha = 0.65f),
                    modifier = Modifier.size(18.dp),
                )
            }
            Text(
                stringResource(R.string.minutes_grouped_short, numberFormat.format(summary.minutes)),
                style = MaterialTheme.typography.displaySmall,
                color = heroInk,
                fontWeight = FontWeight.W800,
            )
            Text(
                listOf(summary.localizedLabel(context), context.replayCount(summary.totalPlays, R.plurals.replay_play_count))
                    .joinToString(" · "),
                style = MaterialTheme.typography.bodyMedium,
                color = heroInk.copy(alpha = 0.8f),
            )
            if (buckets.isNotEmpty()) {
                EditorialTimeChart(buckets, heroInk, heroAccent)
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            EditorialMetric(
                stringResource(R.string.songs),
                numberFormat.format(summary.distinctSongs),
                dark,
                Modifier.weight(1f),
            ) { onOpenStory(ReplayStoryPage.SONGS) }
            EditorialMetric(
                stringResource(R.string.artists),
                numberFormat.format(summary.distinctArtists),
                dark,
                Modifier.weight(1f),
            ) { onOpenStory(ReplayStoryPage.ARTISTS) }
        }
    }
}

@Composable
private fun EditorialMetric(
    title: String,
    count: String,
    dark: Boolean,
    modifier: Modifier,
    onClick: () -> Unit,
) {
    val ink = if (dark) Color.White else Color.Black
    Column(
        modifier.clip(RoundedCornerShape(22.dp))
            .background(ink.copy(alpha = 0.095f))
            .clickable(onClick = onClick)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                title,
                style = MaterialTheme.typography.labelLarge,
                color = ink.copy(alpha = 0.75f),
                modifier = Modifier.weight(1f),
            )
            Icon(
                WavefoldIcons.ChevronRight,
                contentDescription = null,
                modifier = Modifier.size(14.dp),
                tint = ink.copy(alpha = 0.5f),
            )
        }
        Text(
            count,
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.W800,
            color = ink,
        )
    }
}

@Composable
private fun EditorialTimeChart(
    buckets: List<EditorialBucket>,
    ink: Color,
    accent: Color,
) {
    val context = LocalContext.current
    val maximum = buckets.mapNotNull { it.ms }.maxOrNull()?.coerceAtLeast(1L) ?: 1L
    Row(
        Modifier.fillMaxWidth().height(108.dp),
        horizontalArrangement = Arrangement.spacedBy(if (buckets.size > 7) 3.dp else 7.dp),
        verticalAlignment = Alignment.Bottom,
    ) {
        buckets.forEach { bucket ->
            val value = bucket.ms
            val description = value?.let { "${bucket.accessibleLabel}, ${formatListening(context, it)}" } ?: bucket.accessibleLabel
            Column(
                Modifier.weight(1f).semantics { contentDescription = description },
                verticalArrangement = Arrangement.spacedBy(6.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(
                    Modifier.fillMaxWidth()
                        .height(80.dp),
                    contentAlignment = Alignment.BottomCenter,
                ) {
                    Box(
                        Modifier.fillMaxWidth()
                            .height(if (value == null || value == 0L) 3.dp else (4f + 76f * value / maximum).dp)
                            .clip(RoundedCornerShape(5.dp))
                            .background(accent.copy(alpha = if (value == null) 0.15f else if (value == 0L) 0.35f else 0.9f)),
                    )
                }
                Text(
                    bucket.label,
                    maxLines = 1,
                    overflow = TextOverflow.Clip,
                    style = MaterialTheme.typography.labelSmall,
                    color = ink.copy(alpha = 0.75f),
                )
            }
        }
    }
}
