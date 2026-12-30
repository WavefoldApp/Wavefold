package app.wavefold.player.ui.player

import androidx.compose.ui.geometry.Size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

/** Bounds of the unaltered image at ContentScale.Fit, centered in its tile. */
internal data class FittedCoverBounds(val left: Int, val top: Int, val width: Int, val height: Int)

internal fun fittedCoverBounds(imageWidth: Int, imageHeight: Int, frame: Size): FittedCoverBounds? {
    if (imageWidth <= 0 || imageHeight <= 0 || frame.width < 1f || frame.height < 1f) return null
    val scale = minOf(frame.width / imageWidth, frame.height / imageHeight)
    val width = (imageWidth * scale).roundToInt().coerceIn(1, frame.width.roundToInt())
    val height = (imageHeight * scale).roundToInt().coerceIn(1, frame.height.roundToInt())
    return FittedCoverBounds(
        left = ((frame.width - width) / 2f).roundToInt(),
        top = ((frame.height - height) / 2f).roundToInt(),
        width = width,
        height = height,
    )
}

/** Low-resolution edge colors, prepared once rather than read during drawing. */
internal data class ArtworkEdgePalette(
    val top: List<Color>,
    val bottom: List<Color>,
    val left: List<Color>,
    val right: List<Color>,
)

@Composable
internal fun rememberArtworkEdgePalette(image: ImageBitmap?): ArtworkEdgePalette? {
    var palette by remember(image) { mutableStateOf<ArtworkEdgePalette?>(null) }
    LaunchedEffect(image) {
        if (image != null) {
            palette = withContext(Dispatchers.Default) {
                // A non-readable placeholder must not bring the player down.
                runCatching { readArtworkEdges(image) }.getOrNull()
            }
        }
    }
    return palette
}

private fun readArtworkEdges(image: ImageBitmap): ArtworkEdgePalette {
    val w = image.width
    val h = image.height
    val depth = (minOf(w, h) / 24).coerceIn(1, 32)
    fun sample(x: Int, y: Int, width: Int, height: Int, horizontal: Boolean): List<Color> {
        val strip = IntArray(width * height)
        image.readPixels(strip, startX = x, startY = y, width = width, height = height)
        return smoothEdgeColors(strip, width, height, horizontal).map { Color(it) }
    }
    return ArtworkEdgePalette(
        top = sample(0, 0, w, depth, true),
        bottom = sample(0, h - depth, w, depth, true),
        left = sample(0, 0, depth, h, false),
        right = sample(w - depth, 0, depth, h, false),
    )
}

/**
 * Fill only the unused bands with smooth, overlapping edge-color gradients.
 * Never stretch a one-pixel source row or column. The original image remains
 * at ContentScale.Fit, with its aspect ratio and all details intact.
 */
internal fun DrawScope.drawArtworkEdgeFill(image: ImageBitmap, palette: ArtworkEdgePalette?) {
    if (palette == null) return
    val fit = fittedCoverBounds(image.width, image.height, size) ?: return
    val left = fit.left.toFloat()
    val top = fit.top.toFloat()
    val right = left + fit.width
    val bottom = top + fit.height
    val w = size.width
    val h = size.height

    fun band(colors: List<Color>, x: Float, y: Float, width: Float, height: Float, horizontal: Boolean) {
        if (width <= 0f || height <= 0f) return
        val start = Offset(x, y)
        val end = if (horizontal) Offset(x + width, y) else Offset(x, y + height)
        drawRect(
            brush = Brush.linearGradient(colors, start = start, end = end),
            topLeft = start,
            size = Size(width, height),
        )
    }

    band(palette.left, 0f, top, left, fit.height.toFloat(), false)
    band(palette.right, right, top, w - right, fit.height.toFloat(), false)
    band(palette.top, left, 0f, fit.width.toFloat(), top, true)
    band(palette.bottom, left, bottom, fit.width.toFloat(), h - bottom, true)
}
