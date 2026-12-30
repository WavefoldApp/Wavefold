package app.wavefold.player.ui.replay.year

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import app.wavefold.player.data.stats.RecapEditionArtwork

/** Static contours: no blur, per-frame loops or artwork extraction in the story backdrop. */
@Composable
internal fun RecapEditionBackdrop(year: Int, modifier: Modifier = Modifier, slideIndex: Int = 0) {
    val edition = remember(year) { RecapEditionArtwork.forYear(year) }
    val light = Color(edition.light)
    val dark = Color(edition.dark)
    Box(modifier.background(Brush.verticalGradient(listOf(dark, Color(edition.mid), dark)))) {
        Canvas(Modifier.matchParentSize()) {
            drawRect(Brush.radialGradient(listOf(light.copy(alpha = .62f), Color.Transparent),
                center = Offset(size.width * (.35f + (slideIndex % 3) * .15f), size.height * .66f),
                radius = maxOf(size.width, size.height) * .70f))
            repeat(11) { strand ->
                val path = Path()
                repeat(49) { step ->
                    val x = step / 48f
                    val y = edition.contour(x, strand) + 0.07f * (slideIndex % 3)
                    val point = Offset(x * size.width, y * size.height)
                    if (step == 0) path.moveTo(point.x, point.y) else path.lineTo(point.x, point.y)
                }
                drawPath(path, Color(edition.accent).copy(alpha = .14f), style = Stroke(.8.dp.toPx()))
            }
        }
    }
}
