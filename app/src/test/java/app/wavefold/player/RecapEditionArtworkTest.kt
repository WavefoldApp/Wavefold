package app.wavefold.player

import app.wavefold.player.data.stats.RecapEditionArtwork
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RecapEditionArtworkTest {
    @Test fun editionIsStableAndYearSpecific() {
        val year = RecapEditionArtwork.forYear(2026)
        assertEquals(year, RecapEditionArtwork.forYear(2026))
        assertNotEquals(year, RecapEditionArtwork.forYear(2027))
        assertEquals(8, (2026..2033).map { RecapEditionArtwork.forYear(it).accent }.distinct().size)
        assertNotEquals(year.contour(.5f, 6), RecapEditionArtwork.forYear(2034).contour(.5f, 6), .0001f)
    }

    @Test fun allContourPointsStayInArtwork() {
        for (year in 2026..2050) for (line in 0..11) for (x in 0..64) {
            val y = RecapEditionArtwork.forYear(year).contour(x / 64f, line)
            assertTrue(y in 0f..1f)
        }
    }
}
