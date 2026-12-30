package app.wavefold.player.ui.replay.year

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.wavefold.player.R
import app.wavefold.player.data.stats.RecapEditionArtwork

/** The same two-line year mark on the Home banner, revisit card and Recap itself. */
@Composable
internal fun RecapEditionYearStamp(
    year: Int,
    fontSize: TextUnit,
    lineHeight: TextUnit,
    modifier: Modifier = Modifier,
    letterSpacing: TextUnit = TextUnit.Unspecified,
) {
    val edition = remember(year) { RecapEditionArtwork.forYear(year) }
    val ink = Color(0xFFFFF4FA)
    val accent = Color(edition.accent)
    val digits = year.toString()
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(digits.take(2), color = ink, fontSize = fontSize, lineHeight = lineHeight,
            letterSpacing = letterSpacing, fontWeight = FontWeight.ExtraBold, textAlign = TextAlign.Center)
        Text(digits.drop(2), color = accent, fontSize = fontSize, lineHeight = lineHeight,
            letterSpacing = letterSpacing, fontWeight = FontWeight.ExtraBold, textAlign = TextAlign.Center)
    }
}

/** Artwork for an edition even if no listening history or generated cover exists. */
@Composable
internal fun RecapEditionIdentityCard(year: Int, modifier: Modifier = Modifier) {
    val edition = remember(year) { RecapEditionArtwork.forYear(year) }
    val description = stringResource(R.string.wavefold_recap_title, year)
    val shape = RoundedCornerShape(24.dp)
    BoxWithConstraints(
        modifier.clip(shape).border(1.dp, Color(edition.accent).copy(alpha = .24f), shape)
            .clearAndSetSemantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        RecapEditionBackdrop(year, Modifier.fillMaxSize())
        // The artwork scales as a whole rather than letting enlarged system text
        // clip the year in a fixed square; surrounding prose remains scalable.
        val fontScale = LocalDensity.current.fontScale.coerceAtLeast(1f)
        val artworkSide = minOf(maxWidth.value, maxHeight.value)
        val digitSize = (artworkSide * .37f / fontScale).sp
        val lineHeight = (artworkSide * .35f / fontScale).sp
        val labelSize = (artworkSide * .065f / fontScale).sp
        Column(
            Modifier.padding(12.dp), horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(stringResource(R.string.wavefold_recap), color = Color(edition.accent),
                style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold,
                fontSize = labelSize,
                letterSpacing = 1.4.sp)
            RecapEditionYearStamp(year, digitSize, lineHeight,
                letterSpacing = (-2).sp)
        }
    }
}
