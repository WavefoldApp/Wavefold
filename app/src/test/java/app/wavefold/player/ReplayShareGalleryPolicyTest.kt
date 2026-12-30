package app.wavefold.player

import app.wavefold.player.ui.replay.ReplayShareGalleryPolicy
import org.junit.Assert.*
import org.junit.Test

class ReplayShareGalleryPolicyTest {
    @Test fun noEmptyOrDuplicateHighlights() {
        val pages = ReplayShareGalleryPolicy.pages("summary", listOf("intro", "songs", "summary", "artists")) {
            it != "intro" && it != "artists"
        }
        assertEquals(listOf("summary", "songs"), pages)
        assertTrue(ReplayShareGalleryPolicy.pages("summary", listOf("intro")) { false }.isEmpty())
        assertEquals(listOf(null, "songs"), ReplayShareGalleryPolicy.pages<String?>(null, listOf("songs", null)) { true })
    }

    @Test fun exportOnlySettledFullSizeSelection() {
        assertTrue(ReplayShareGalleryPolicy.canExport(true, 2, 2, false, false))
        assertFalse(ReplayShareGalleryPolicy.canExport(false, 2, 2, false, false))
        assertFalse(ReplayShareGalleryPolicy.canExport(true, 2, 1, false, false))
        assertFalse(ReplayShareGalleryPolicy.canExport(true, 2, 2, true, false))
        assertFalse(ReplayShareGalleryPolicy.canExport(true, 2, 2, false, true))
    }

    @Test fun thumbnailsStayBoundedAndKeepRatio() {
        listOf(1080 to 1920, 1080 to 1350, 1080 to 1080, 1920 to 1080).forEach { (w, h) ->
            val scale = ReplayShareGalleryPolicy.previewScale(w, h)
            val actualW = (w * scale).toInt()
            val actualH = (h * scale).toInt()
            assertEquals(480, maxOf(actualW, actualH))
            assertEquals(w.toFloat() / h, actualW.toFloat() / actualH, 0.005f)
        }
        assertEquals(1f, ReplayShareGalleryPolicy.previewScale(240, 320), 0f)
    }
}
