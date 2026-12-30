package app.wavefold.player

import app.wavefold.player.data.stats.RecapBannerPolicy
import org.junit.Assert.*
import org.junit.Test

class RecapBannerPolicyTest {
    @Test fun cardOnlyShownForUnseenOfferedEdition() {
        assertFalse(RecapBannerPolicy.visible(null, false))
        assertTrue(RecapBannerPolicy.visible(2026, false))
        assertFalse(RecapBannerPolicy.visible(2026, true))
        assertTrue(RecapBannerPolicy.visible(2027, false))
        assertNotEquals(RecapBannerPolicy.preferenceKey(2026), RecapBannerPolicy.preferenceKey(2027))
    }

    @Test fun compactCardOnlyAfterViewingDuringSeason() {
        for (year in listOf(null, 2026, 2027)) for (viewed in listOf(false, true)) {
            val full = RecapBannerPolicy.visible(year, viewed)
            val compact = RecapBannerPolicy.compactVisible(year, viewed)
            assertFalse(full && compact)
            assertEquals(year != null, full || compact)
            assertEquals(year != null && viewed, compact)
        }
    }

    @Test fun loadingFailureOrClosingDoesNotConsumeAnnouncement() {
        assertNull(RecapBannerPolicy.markViewed(2026, true, false, false))
        assertNull(RecapBannerPolicy.markViewed(2026, true, true, true))
        assertNull(RecapBannerPolicy.markViewed(2026, false, true, false))
        assertNull(RecapBannerPolicy.markViewed(null, true, true, false))
        assertEquals(2026, RecapBannerPolicy.markViewed(2026, true, true, false))
    }
}
