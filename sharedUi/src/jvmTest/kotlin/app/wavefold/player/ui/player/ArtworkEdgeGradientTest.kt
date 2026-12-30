package app.wavefold.player.ui.player

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ArtworkEdgeGradientTest {
    @Test fun solidCoverEdgeStaysTheSameColor() {
        val pink = 0xFFEC167C.toInt()
        assertEquals(List(8) { pink }, smoothEdgeColors(IntArray(1080 * 24) { pink }, 1080, 24, true))
    }

    @Test fun fineVerticalStripesDoNotStretchIntoTheTopBand() {
        val width = 1200
        val depth = 24
        val strip = IntArray(width * depth) { if (it % 2 == 0) 0xFFDC1070.toInt() else 0xFFF02084.toInt() }
        val samples = smoothEdgeColors(strip, width, depth, true)
        for (sample in samples) {
            assertTrue((sample shr 16 and 0xff) in 229..231)
            assertTrue((sample shr 8 and 0xff) in 23..25)
            assertTrue((sample and 0xff) in 121..123)
        }
    }

    @Test fun horizontalColorVariationIsRetainedWithoutPixelColumns() {
        val width = 1080
        val strip = IntArray(width * 24) {
            val red = (it % width) * 220 / (width - 1)
            0xff000020.toInt() or (red shl 16)
        }
        val samples = smoothEdgeColors(strip, width, 24, true).map { it shr 16 and 0xff }
        assertTrue(samples.zipWithNext().all { (a, b) -> b > a })
        assertTrue(samples.last() - samples.first() >= 180)
    }

    @Test fun verticalSideAndOnePixelArtworkAreSafe() {
        val color = 0xFFE9348A.toInt()
        assertEquals(List(8) { color }, smoothEdgeColors(IntArray(16 * 1200) { color },16,1200,false))
        assertEquals(List(8) { color }, smoothEdgeColors(intArrayOf(color),1,1,true))
    }
}
