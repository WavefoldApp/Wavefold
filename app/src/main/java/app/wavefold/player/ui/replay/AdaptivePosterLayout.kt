package app.wavefold.player.ui.replay

/** A native layout in the selected output canvas, not a scaled story rectangle. */
internal data class PosterPanel(val left: Float, val top: Float, val right: Float, val bottom: Float)
internal data class PosterRowPlacement(val artTop: Float, val titleTop: Float, val subtitleTop: Float, val textBottom: Float)
internal object AdaptivePosterLayout {
    /** One common vertical centre for the artwork and measured title/subtitle stack. */
    fun placeRow(top: Float, height: Float, art: Float, title: Float, subtitle: Float, gap: Float): PosterRowPlacement {
        val centre = top + height / 2f
        val spacing = if (title > 0 && subtitle > 0) gap else 0f
        val textTop = centre - (title + spacing + subtitle) / 2f
        return PosterRowPlacement(centre - art / 2f, textTop, textTop + title + spacing,
            textTop + title + spacing + subtitle)
    }

    fun plan(width: Int, height: Int, panels: Int): List<PosterPanel> {
        if (panels <= 0) return emptyList()
        val short = minOf(width, height).toFloat()
        val margin = short * .055f
        val gap = short * .025f
        val top = short * .235f
        val bottom = height - short * .085f
        val columns = when {
            panels == 1 -> 1
            width > height && panels == 3 -> 3
            else -> 2
        }
        val rows = (panels + columns - 1) / columns
        val paneW = (width - 2 * margin - (columns - 1) * gap) / columns
        val paneH = (bottom - top - (rows - 1) * gap) / rows
        return List(panels) { index ->
            val row = index / columns
            val col = index % columns
            val left = margin + col * (paneW + gap)
            val y = top + row * (paneH + gap)
            PosterPanel(left, y, left + paneW, y + paneH)
        }
    }
}
