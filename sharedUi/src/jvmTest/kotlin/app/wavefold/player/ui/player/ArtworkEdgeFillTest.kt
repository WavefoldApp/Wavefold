package app.wavefold.player.ui.player

import androidx.compose.ui.geometry.Size
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ArtworkEdgeFillTest {
    @Test fun squareDoesNotNeedFiller() {
        assertEquals(FittedCoverBounds(0, 0, 300, 300), fittedCoverBounds(1080, 1080, Size(300f, 300f)))
    }

    @Test fun portraitKeepsItsFullHeightAndCentersInSideFiller() {
        assertEquals(FittedCoverBounds(75, 0, 150, 300), fittedCoverBounds(500, 1000, Size(300f, 300f)))
    }

    @Test fun landscapeKeepsItsFullWidthAndCentersInTopAndBottomFiller() {
        assertEquals(FittedCoverBounds(0, 75, 300, 150), fittedCoverBounds(1000, 500, Size(300f, 300f)))
    }

    @Test fun onePixelRoundingAndEmptyFramesAreSafe() {
        assertEquals(FittedCoverBounds(1, 0, 300, 300), fittedCoverBounds(600, 600, Size(301f, 300f)))
        assertNull(fittedCoverBounds(500, 500, Size(0f, 300f)))
        assertNull(fittedCoverBounds(0, 500, Size(300f, 300f)))
    }
}
