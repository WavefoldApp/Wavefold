package app.wavefold.player.ui.player

import app.wavefold.player.ui.graphics.ColorUtils

/**
 * The window's stable hue is selected from the player's own settled still mesh,
 * not from a second thumbnail or from artificially hue-shifted gradient slots.
 * The color family with the most weighted coverage wins, rather than one very
 * saturated pixel. Nearby hues cooperate across the red/360-degree boundary.
 */
internal fun coverThemeAccent(texels: IntArray): Int? {
    if (texels.isEmpty()) return null
    val bins = 24
    val weights = FloatArray(bins)
    val pixelHue = IntArray(texels.size) { -1 }
    val pixelWeight = FloatArray(texels.size)
    val hsl = FloatArray(3)
    var chromatic = 0
    for (i in texels.indices) {
        val c = texels[i]
        val r = (c shr 16) and 255
        val g = (c shr 8) and 255
        val b = c and 255
        val chroma = (maxOf(r, g, b) - minOf(r, g, b)) / 255f
        // Small color casts in nearly monochrome sleeves should remain neutral.
        if (chroma < .055f) continue
        ColorUtils.colorToHSL(c, hsl)
        val bin = (hsl[0] / 15f).toInt() % bins
        val weight = .35f + chroma
        pixelHue[i] = bin
        pixelWeight[i] = weight
        weights[bin] += weight
        chromatic++
    }
    if (chromatic < texels.size * .08f) return null

    val winner = weights.indices.maxBy { bin ->
        weights[bin] + .7f * (weights[(bin + bins - 1) % bins] + weights[(bin + 1) % bins])
    }
    var representative = 0
    var bestDistance = Float.POSITIVE_INFINITY
    // Choose a real sampled hue nearest the weighted family center (not an
    // averaged RGB that can invent grey/brown between unrelated colors).
    for (i in texels.indices) {
        val bin = pixelHue[i]
        if (bin < 0) continue
        val distance = minOf((bin - winner + bins) % bins, (winner - bin + bins) % bins)
        if (distance > 1) continue
        val score = distance - pixelWeight[i] * .25f
        if (score < bestDistance) {
            bestDistance = score
            representative = texels[i]
        }
    }
    ColorUtils.colorToHSL(representative, hsl)
    // Equalize very dark/bright art for legible system surfaces, but retain its
    // hue and approximate saturation. The player keeps its original artwork.
    hsl[1] = hsl[1].coerceIn(.22f, .82f)
    hsl[2] = hsl[2].coerceIn(.36f, .66f)
    return ColorUtils.HSLToColor(hsl)
}
