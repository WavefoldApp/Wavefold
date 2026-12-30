package app.wavefold.player.ui.player

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class QueueButtonMotionTest {
    @Test fun movesContinuouslyToExactCenterAndBack() {
        for (width in 240..900) {
            val edgeInset = width / 12f
            val buttonWidth = 44f
            val rest = 20f
            val center = (width - 2 * edgeInset - buttonWidth) / 2
            val startingCenter = width - edgeInset - buttonWidth / 2 - rest
            val samples = (0..100).map {
                width - edgeInset - buttonWidth / 2 - queueButtonOffset(rest, center, it / 100f)
            }
            assertEquals(startingCenter, samples.first(), 0.001f)
            assertEquals(width / 2f, samples.last(), 0.001f)
            assertTrue(samples.zipWithNext().all { (a, b) -> a >= b })
            assertEquals(rest, queueButtonOffset(rest, center, -1f))
            assertEquals(center, queueButtonOffset(rest, center, 2f), 0.001f)
        }
    }
}
