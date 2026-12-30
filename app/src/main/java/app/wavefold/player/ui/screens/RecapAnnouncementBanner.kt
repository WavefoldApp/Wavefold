package app.wavefold.player.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.wavefold.player.R
import app.wavefold.player.data.stats.RecapEditionArtwork
import app.wavefold.player.ui.icons.WavefoldIcons

/** The Home announcement shares the story and playlist cover's annual edition.
 *  Its artwork is static, cached by layout size and year, with no decoding or blur.
 *  The entire card is one action, including its visual CTA.
 */
@Composable
internal fun RecapAnnouncementBanner(badge: ReplayYearBadge) {
    val edition = remember(badge.year) { RecapEditionArtwork.forYear(badge.year) }
    val ink = Color(0xFFFFF4FA)
    val accent = Color(edition.accent)
    val shape = RoundedCornerShape(24.dp)
    val scale = LocalDensity.current.fontScale
    val yearDescription = stringResource(R.string.wavefold_recap_title, badge.year)
    BoxWithConstraints(
        Modifier.fillMaxWidth().padding(horizontal = 20.dp)
            .recapArtwork(edition, shape)
            .clickable(role = Role.Button, onClick = badge.onOpen)
            .heightIn(min = 162.dp)
            .padding(18.dp),
    ) {
        // Avoid fixed-height clipping or unreadable year typography on narrow
        // devices, long translations and accessibility font scales.
        if (maxWidth < 280.dp || scale > 1.25f) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(yearDescription, color = accent, style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.ExtraBold)
                RecapAnnouncementCopy(ink, accent, Color(edition.dark), Modifier.fillMaxWidth(), showLabel = false)
            }
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                RecapAnnouncementCopy(ink, accent, Color(edition.dark), Modifier.weight(1f))
                Column(
                    modifier = Modifier.width(90.dp).clearAndSetSemantics { contentDescription = yearDescription },
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    val year = badge.year.toString()
                    Text(year.take(2), color = ink, fontSize = 54.sp, lineHeight = 52.sp,
                        letterSpacing = (-3).sp, fontWeight = FontWeight.ExtraBold, textAlign = TextAlign.Center)
                    Text(year.drop(2), color = accent, fontSize = 54.sp, lineHeight = 52.sp,
                        letterSpacing = (-3).sp, fontWeight = FontWeight.ExtraBold, textAlign = TextAlign.Center)
                }
            }
        }
    }
}

@Composable
private fun RecapAnnouncementCopy(
    ink: Color,
    accent: Color,
    dark: Color,
    modifier: Modifier,
    showLabel: Boolean = true,
) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(7.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (showLabel) Text(stringResource(R.string.wavefold_recap), color = accent,
                style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, letterSpacing = 1.4.sp)
            Text(stringResource(R.string.wavefold_recap_home_new),
                modifier = Modifier.clip(RoundedCornerShape(50)).background(accent.copy(alpha = .16f))
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                color = ink, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
        }
        Text(stringResource(R.string.wavefold_recap_home_headline), color = ink,
            style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        Text(stringResource(R.string.wavefold_recap_home_subtitle), color = ink.copy(alpha = .88f),
            style = MaterialTheme.typography.bodySmall)
        Row(
            modifier = Modifier.clip(RoundedCornerShape(50)).background(ink)
                .padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(stringResource(R.string.wavefold_recap_home_open), modifier = Modifier.weight(1f, fill = false), color = dark,
                style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
            Icon(WavefoldIcons.ChevronRight, contentDescription = null, tint = dark, modifier = Modifier.size(18.dp))
        }
    }
}


/** Once viewed, the big announcement becomes a compact seasonal access row. */
@Composable
internal fun RecapRevisitCard(badge: ReplayYearBadge) {
    val edition = remember(badge.year) { RecapEditionArtwork.forYear(badge.year) }
    val ink = Color(0xFFFFF4FA)
    val accent = Color(edition.accent)
    val scale = LocalDensity.current.fontScale
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 20.dp)
            .recapArtwork(edition, RoundedCornerShape(19.dp))
            .clickable(role = Role.Button, onClick = badge.onOpen)
            .heightIn(min = 78.dp).padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (scale <= 1.15f) {
            Box(Modifier.size(58.dp).clip(RoundedCornerShape(12.dp))
                .background(Color(edition.dark).copy(alpha = .55f)).clearAndSetSemantics {},
                contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    val year = badge.year.toString()
                    Text(year.take(2), color = ink, fontSize = 23.sp, lineHeight = 22.sp,
                        fontWeight = FontWeight.ExtraBold)
                    Text(year.drop(2), color = accent, fontSize = 23.sp, lineHeight = 22.sp,
                        fontWeight = FontWeight.ExtraBold)
                }
            }
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(stringResource(R.string.wavefold_recap_title, badge.year), color = ink,
                style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Text(stringResource(R.string.wavefold_recap_home_revisit), color = ink.copy(alpha = .88f),
                style = MaterialTheme.typography.bodySmall)
        }
        Icon(WavefoldIcons.ChevronRight, contentDescription = null, tint = ink, modifier = Modifier.size(24.dp))
    }
}

/** Same annual contours and palette, shared by both Home presentations. */
private fun Modifier.recapArtwork(edition: RecapEditionArtwork, shape: RoundedCornerShape): Modifier {
    val accent = Color(edition.accent)
    return this
            .clip(shape)
            .background(Brush.linearGradient(listOf(Color(edition.dark), Color(edition.mid), Color(edition.light))))
            .drawWithCache {
                val contours = List(8) { strand ->
                    Path().apply {
                        for (step in 0..48) {
                            val x = step / 48f
                            val y = edition.contour(x, strand) * 1.30f
                            if (step == 0) moveTo(0f, y * size.height)
                            else lineTo(x * size.width, y * size.height)
                        }
                    }
                }
                val stroke = Stroke(.85.dp.toPx())
                onDrawBehind {
                    contours.forEachIndexed { i, path ->
                        drawPath(path, accent.copy(alpha = .11f + i * .016f), style = stroke)
                    }
                }
            }
            .border(1.dp, accent.copy(alpha = .22f), shape)

}
