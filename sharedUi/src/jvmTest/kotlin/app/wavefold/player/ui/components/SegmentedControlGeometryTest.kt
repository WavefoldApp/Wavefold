package app.wavefold.player.ui.components

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class SegmentedControlGeometryTest {
    @Test
    fun labelsOccupyExactContentWidthAtEveryScreenSize() {
        val labels = listOf(92.3f, 83.1f, 76.7f, 95.2f, 69.5f)
        for (viewport in 240..1600) {
            for (scale in listOf(0.8f, 1f, 1.3f, 2f)) {
                val geometry = segmentGeometry(viewport, 9, labels.map { it * scale })
                assertEquals(9, geometry.starts.first())
                assertEquals(geometry.contentWidth, geometry.widths.sum() + 18)
                for (index in 0 until labels.lastIndex) {
                    assertEquals(geometry.starts[index] + geometry.widths[index], geometry.starts[index + 1])
                }
                assertEquals(geometry.contentWidth - 9, geometry.starts.last() + geometry.widths.last())
                assertTrue(geometry.contentWidth >= viewport)
                for (index in labels.indices) {
                    assertTrue(geometry.centeredOffset(index) in 0..geometry.scrollRange)
                }
                if (geometry.scrollRange == 0) assertEquals(viewport, geometry.contentWidth)
            }
        }
    }

    @Test
    fun firstAndLastTabsHaveNoExtraneousSpaceAtScrollLimits() {
        val geometry = segmentGeometry(340, 4, listOf(100f, 92f, 89f, 108f, 80f))
        assertEquals(0, geometry.centeredOffset(0))
        assertEquals(geometry.scrollRange, geometry.centeredOffset(4))
        assertEquals(4, geometry.contentWidth - geometry.starts.last() - geometry.widths.last())
    }
}
