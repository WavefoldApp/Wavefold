package app.wavefold.player.data.stats

import app.wavefold.player.DeviceResourceBudget
import app.wavefold.player.data.model.HomeLayout
import app.wavefold.player.data.model.HomeSectionPref
import app.wavefold.player.data.model.arrange
import app.wavefold.player.data.model.editableSections
import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth

/** Synthetic, offline regressions for recent Wavefold local-only behavior. */
class WavefoldLocalRegressionTest {
    private val natural = LocalHomeKind.entries.map { HomeSectionPref(it.layoutKey(), it.name) }

    @Test fun localHomeDefaultKeepsThreeIndependentShelves() {
        assertEquals(3, natural.map { it.key }.distinct().size)
        assertEquals(natural, HomeLayout.Default.arrange(natural))
    }

    @Test fun savedOrderAndHiddenShelfSurviveLegacyEntries() {
        val saved = HomeLayout(listOf(HomeSectionPref("top_picks", "legacy", false),
            natural[2], natural[0].copy(visible = false), natural[1]))
        assertEquals(listOf(natural[2].key, natural[1].key), saved.arrange(natural).map { it.key })
        assertEquals(listOf(natural[2].key, natural[0].key, natural[1].key),
            saved.editableSections(natural).filter { it.key in natural.map { item -> item.key } }.map { it.key })
        assertEquals(listOf(natural[2].key, natural[1].key), saved.arrange(natural.drop(1)).map { it.key })
    }

    @Test fun emptyListeningHistoryDoesNotFabricateMixes() {
        assertTrue(localHomeRanking(emptyList()).isEmpty())
        assertTrue(automaticMixRanking(listOf(LocalHomeScore("unplayed", 0, 0, 0, 0))).isEmpty())
    }

    @Test fun rankingUsesPlaysAndRecencyIndependently() {
        val a = LocalHomeScore("a", 20, 5, 2, 2)
        val b = LocalHomeScore("b", 30, 8, 1, 4)
        val shelves = localHomeRanking(listOf(a,b))
        assertEquals(LocalHomeKind.entries, shelves.map { it.kind })
        assertEquals(listOf("a"), shelves[0].ids)
        assertEquals(listOf("b","a"), shelves[1].ids)
        assertEquals(listOf("b","a"), shelves[2].ids)
        assertEquals(mapOf("repeat" to listOf("a"), "replay" to listOf("b","a")), automaticMixRanking(listOf(a,b)))
    }

    @Test fun tiedScoresHaveDeterministicOrderAndBoundedShelfSize() {
        val songs = (0 until 10_000).reversed().map { LocalHomeScore("%05d".format(java.util.Locale.ROOT,it),5,3,2,1) }
        val expected = (0 until 20).map { "%05d".format(java.util.Locale.ROOT,it) }
        assertTrue(localHomeRanking(songs).all { it.ids == expected })
        assertEquals(expected.take(3), automaticMixRanking(songs,3).getValue("repeat"))
    }

    @Test fun recapUsesDecember7CutoffAndNoCalendarOverlap() {
        for (year in 2024..2032) {
            assertEquals(LocalDate.of(year-1,12,8), RecapCycle.start(year))
            assertEquals(LocalDate.of(year,12,7), RecapCycle.end(year))
            assertEquals(13, RecapCycle.months(year).size)
            assertEquals(YearMonth.of(year-1,12),RecapCycle.months(year).first())
            assertEquals(YearMonth.of(year,12),RecapCycle.months(year).last())
            assertEquals(year+1,RecapCycle.yearFor(RecapCycle.end(year).plusDays(1)))
            var day=RecapCycle.start(year)
            while(day <= RecapCycle.end(year)) {
                assertEquals(year,RecapCycle.yearFor(day))
                day=day.plusDays(1)
            }
        }
    }

    @Test fun fourGiBPhoneHasBoundedArtworkAndWorkers() {
        val budget=DeviceResourceBudget.forDevice(false,4L*1024*1024*1024,512)
        assertTrue(budget.constrained)
        assertEquals(2,budget.tagWorkers)
        assertTrue(budget.artworkBytes <= 32L*1024*1024)
    }

    @Test fun strongerDeviceKeepsHigherButBoundedBudget() {
        val budget=DeviceResourceBudget.forDevice(false,8L*1024*1024*1024,1024)
        assertFalse(budget.constrained)
        assertEquals(3,budget.tagWorkers)
        assertTrue(budget.artworkBytes <= 80L*1024*1024)
    }

    @Test fun lowRamAndUnknownMemoryUseConservativeBounds() {
        assertTrue(DeviceResourceBudget.forDevice(true,12L*1024*1024*1024,512).constrained)
        val fallback=DeviceResourceBudget.forDevice(false,0,0)
        assertTrue(fallback.constrained)
        assertTrue(fallback.artworkBytes in 1_048_576L..33_554_432L)
    }
}
