package app.wavefold.player

import app.wavefold.player.ui.screens.recentCardHeight
import org.junit.Assert.assertEquals
import org.junit.Test

class RecentCardHeightTest {
    @Test fun shortTextDoesNotForceAnOversizedCard() {
        assertEquals(150, recentCardHeight(126, 14, 26, 18, 48, 9, 24))
    }
    @Test fun longTitleAndArtistFitWithoutClipping() {
        assertEquals(182, recentCardHeight(126, 28, 72, 49, 48, 9, 24))
    }
    @Test fun scaledTextAndLargeArtworkBothSetHeight() {
        assertEquals(224, recentCardHeight(126, 36, 96, 59, 48, 9, 24))
        assertEquals(188, recentCardHeight(164, 14, 26, 18, 48, 9, 24))
    }
}
