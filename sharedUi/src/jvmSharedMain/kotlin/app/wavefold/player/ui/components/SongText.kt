package app.wavefold.player.ui.components

import androidx.compose.foundation.border
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import app.wavefold.player.data.model.Song
import app.wavefold.player.ui.graphics.fadingEdges

fun Modifier.thumbnailBorder(shape: Shape): Modifier = composed {
    this.border(
        width = 1.dp,
        color = if (isSystemInDarkTheme()) Color.White.copy(alpha = 0.15f) else Color.Black.copy(alpha = 0.15f),
        shape = shape
    )
}

/** Song title without content-rating badge. */
@Composable
fun ExplicitSongTitle(
    song: Song,
    style: TextStyle,
    color: Color,
    modifier: Modifier = Modifier,
    badgeColor: Color = color,
    fadeOverflow: Boolean = false,
) {
    Row(modifier = modifier, verticalAlignment = Alignment.CenterVertically) {
        if (fadeOverflow) {
            FadingLine(text = song.title, style = style, color = color, modifier = Modifier.weight(1f, fill = false))
        } else {
            Text(
                text = song.title,
                style = style,
                color = color,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false),
            )
        }
    }
}

/** Shared release/card title. */
@Composable
fun ExplicitContentTitle(title: String, explicit: Boolean, style: TextStyle, color: Color,
    modifier: Modifier = Modifier, badgeColor: Color = color, maxLines: Int = 1, textAlign: TextAlign? = null) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        Text(title, style = style, color = color, maxLines = maxLines, overflow = TextOverflow.Ellipsis,
            textAlign = textAlign, modifier = Modifier.weight(1f, fill = false))
    }
}

/** Home artwork subtitle. */
@Composable
fun ExplicitHomeSubtitle(text: String, explicit: Boolean, style: TextStyle, color: Color,
    maxLines: Int = 1) {
    Text(text, style = style, color = color, maxLines = maxLines, overflow = TextOverflow.Ellipsis)
}

/**
 * One line of text that, where it is too long for its width, fades out at its
 * end rather than ending in an ellipsis — see [fadingEdges].
 */
@Composable
fun FadingLine(text: String, style: TextStyle, color: Color, modifier: Modifier = Modifier) {
    var overflowing by remember { mutableStateOf(false) }
    Text(
        text = text,
        style = style,
        color = color,
        maxLines = 1,
        softWrap = false,
        overflow = TextOverflow.Clip,
        onTextLayout = { overflowing = it.didOverflowWidth },
        // Only where it overflows: the fade is a layer of its own, and a line
        // that fits has nothing to fade.
        modifier = modifier.then(if (overflowing) Modifier.fadingEdges(LINE_FADE, end = FullFade) else Modifier),
    )
}

/**
 * Text over at most [maxLines] lines that, where it is too long for them, fades
 * out at the end of its last line rather than ending in an ellipsis.
 *
 * A clipped paragraph would wrap its last line short at a word, leaving it
 * nowhere near the edge it fades at. So the lines before the last are set as
 * the paragraph sets them and the rest runs on unbroken as a [FadingLine].
 * Give [style] a line height trimmed of nothing (`LineHeightStyle.Trim.None`)
 * so the lines set apart sit the same distance apart as lines set together.
 */
@Composable
fun FadingText(text: String, style: TextStyle, color: Color, maxLines: Int, modifier: Modifier = Modifier) {
    val measurer = rememberTextMeasurer()
    BoxWithConstraints(modifier) {
        val maxWidth = constraints.maxWidth
        val layout = remember(text, style, maxWidth) {
            measurer.measure(text, style, constraints = Constraints(maxWidth = maxWidth))
        }
        if (layout.lineCount <= maxLines) {
            Text(text = text, style = style, color = color)
        } else {
            val lastStart = layout.getLineStart(maxLines - 1)
            Column {
                Text(text = text.substring(0, lastStart).trimEnd(), style = style, color = color, maxLines = maxLines - 1)
                FadingLine(text = text.substring(lastStart), style = style, color = color)
            }
        }
    }
}

/**
 * How far a line too long for its space takes to fade out: measured off Apple
 * Music's mini player, about 37pt, ending at the edge of the line's space.
 */
val LINE_FADE = 36.dp

private val FullFade = { 1f }
