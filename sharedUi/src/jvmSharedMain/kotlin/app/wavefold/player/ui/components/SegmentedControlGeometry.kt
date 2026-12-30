package app.wavefold.player.ui.components

import kotlin.math.roundToInt

/** Exact pixel widths for the scroll container, labels and sliding indicator. */
internal data class SegmentedControlGeometry(
    val starts: List<Int>,
    val widths: List<Int>,
    val contentWidth: Int,
    val viewportWidth: Int,
) {
    val scrollRange: Int get() = (contentWidth - viewportWidth).coerceAtLeast(0)

    fun centeredOffset(index: Int): Int =
        (starts[index] + widths[index] / 2f - viewportWidth / 2f)
            .roundToInt().coerceIn(0, scrollRange)
}

internal fun segmentGeometry(
    viewport: Int,
    inset: Int,
    naturalWidths: List<Float>,
): SegmentedControlGeometry {
    require(naturalWidths.isNotEmpty())
    val room = (viewport - 2 * inset).coerceAtLeast(0)
    val needed = naturalWidths.sum()
    val widths = when {
        needed > room -> naturalWidths
        naturalWidths.max() * naturalWidths.size <= room ->
            List(naturalWidths.size) { room.toFloat() / naturalWidths.size }
        else -> naturalWidths.map { it + (room - needed) / naturalWidths.size }
    }
    val boundaries = widths.runningFold(inset.toFloat()) { start, width -> start + width }
        .map { it.roundToInt() }
    return SegmentedControlGeometry(
        starts = boundaries.dropLast(1),
        widths = boundaries.zipWithNext { left, right -> right - left },
        contentWidth = boundaries.last() + inset,
        viewportWidth = viewport,
    )
}
