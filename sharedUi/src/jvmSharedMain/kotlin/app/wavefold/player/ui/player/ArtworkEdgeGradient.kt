package app.wavefold.player.ui.player

/**
 * Reduce a shallow strip to a few overlapping color samples. Averaging both
 * axes removes JPEG-grain and per-pixel columns before the artwork is extended.
 * The small gradient preserves the sleeve's color distribution without copying
 * its typography or stretching a single noisy edge pixel into a long stripe.
 */
internal fun smoothEdgeColors(
    pixels: IntArray,
    width: Int,
    height: Int,
    horizontal: Boolean,
    sampleCount: Int = 8,
): List<Int> {
    require(width > 0 && height > 0 && pixels.size >= width * height && sampleCount >= 2)
    val length = if (horizontal) width else height
    val depth = if (horizontal) height else width
    val radius = (length / sampleCount).coerceAtLeast(1)
    return List(sampleCount) { index ->
        val center = (length - 1) * index / (sampleCount - 1)
        val from = (center - radius).coerceAtLeast(0)
        val to = (center + radius).coerceAtMost(length - 1)
        var red = 0L
        var green = 0L
        var blue = 0L
        var alpha = 0L
        var weight = 0L
        for (along in from..to) {
            val w = (radius + 1 - kotlin.math.abs(center - along)).toLong()
            for (across in 0 until depth) {
                val pixel = pixels[if (horizontal) across * width + along else along * width + across]
                red += (pixel shr 16 and 0xff) * w
                green += (pixel shr 8 and 0xff) * w
                blue += (pixel and 0xff) * w
                alpha += (pixel ushr 24) * w
                weight += w
            }
        }
        ((alpha / weight).toInt() shl 24) or ((red / weight).toInt() shl 16) or
            ((green / weight).toInt() shl 8) or (blue / weight).toInt()
    }
}
