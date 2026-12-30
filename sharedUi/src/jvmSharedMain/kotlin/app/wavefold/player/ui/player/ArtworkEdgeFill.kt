package app.wavefold.player.ui.player

import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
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

/**
 * Continue the colors of the outermost row or column into just the empty
 * bands. The caller still paints the whole, undistorted cover on top.
 * Draw from the same decoded bitmap: no fetch, readback, blur buffer, or
 * second full-size image, and a square image in a square has no extra draws.
 */
internal fun DrawScope.drawArtworkEdgeFill(image: ImageBitmap) {
    val fit = fittedCoverBounds(image.width, image.height, size) ?: return
    val right = fit.left + fit.width
    val bottom = fit.top + fit.height
    val remainingWidth = size.width.roundToInt() - right
    val remainingHeight = size.height.roundToInt() - bottom
    if (fit.left > 0) drawImage(
        image = image, srcOffset = IntOffset.Zero, srcSize = IntSize(1, image.height),
        dstOffset = IntOffset(0, fit.top), dstSize = IntSize(fit.left, fit.height),
    )
    if (remainingWidth > 0) drawImage(
        image = image, srcOffset = IntOffset(image.width - 1, 0), srcSize = IntSize(1, image.height),
        dstOffset = IntOffset(right, fit.top), dstSize = IntSize(remainingWidth, fit.height),
    )
    if (fit.top > 0) drawImage(
        image = image, srcOffset = IntOffset.Zero, srcSize = IntSize(image.width, 1),
        dstOffset = IntOffset(fit.left, 0), dstSize = IntSize(fit.width, fit.top),
    )
    if (remainingHeight > 0) drawImage(
        image = image, srcOffset = IntOffset(0, image.height - 1), srcSize = IntSize(image.width, 1),
        dstOffset = IntOffset(fit.left, bottom), dstSize = IntSize(fit.width, remainingHeight),
    )
}
