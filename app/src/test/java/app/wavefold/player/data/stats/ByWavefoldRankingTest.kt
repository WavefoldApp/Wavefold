package app.wavefold.player.data.stats

import java.time.LocalDate
import java.time.ZoneId
import org.junit.Assert.*
import org.junit.Test

class ByWavefoldRankingTest {
    private val day = LocalDate.of(2026, 12, 30)
    private val zone = ZoneId.of("America/Sao_Paulo")
    private val tracks = (0 until 120).map { ByWavefoldTrack("track-$it", "artist-${it % 15}", it == 2) }

    @Test fun coldStartUsesOnlyLocalCatalogueAndHasDailyVariety() {
        val picks = byWavefoldRanking(tracks.asSequence(), emptyList(), day, zone)
        assertEquals(6, picks.size)
        assertFalse(ByWavefoldMix.REDISCOVER in picks)
        assertTrue(picks.values.all { it.size == 30 && it.distinct().size == 30 })
        assertEquals(picks, byWavefoldRanking(tracks.reversed().asSequence(), emptyList(), day, zone))
        assertNotEquals(picks, byWavefoldRanking(tracks.asSequence(), emptyList(), day.plusDays(1), zone))
        assertTrue(byWavefoldRanking(emptySequence(), emptyList(), day, zone).isEmpty())
    }

    @Test fun actualListeningTimeAndRediscoveryAreRespected() {
        val older = day.minusDays(25).atTime(9, 0).atZone(zone).toInstant().toEpochMilli()
        val recent = day.atTime(10, 0).atZone(zone).toInstant().toEpochMilli()
        val scores = listOf(
            LocalHomeScore("track-0", recent, 40, 20, 30, listOf(0, 40, 0, 0)),
            LocalHomeScore("track-1", older, 20, 0, 1),
        )
        val picks = byWavefoldRanking(tracks.asSequence(), scores, day, zone)
        assertEquals("track-0", picks.getValue(ByWavefoldMix.MORNING).first())
        assertEquals(listOf("track-1"), picks.getValue(ByWavefoldMix.REDISCOVER))
        assertFalse("track-0" in picks.getValue(ByWavefoldMix.DISCOVERY))
        assertFalse("track-1" in picks.getValue(ByWavefoldMix.DISCOVERY))
    }

    @Test fun seasonalSelectionAndQuarterAreIndependent() {
        val south = SeasonCalendar(zone).selection(day, southern = true)
        assertEquals(WavefoldSeason.SUMMER, south.season)
        assertEquals(WavefoldSeason.WINTER, south.northernSeason)
        val north = SeasonCalendar(ZoneId.of("America/New_York")).selection(day, southern = false)
        assertEquals(WavefoldSeason.WINTER, north.season)
        assertTrue(southernHemisphere("America/Sao_Paulo", "US"))
        assertTrue(southernHemisphere("Australia/Sydney", "GB"))
        assertFalse(southernHemisphere("Europe/London", "BR"))
        assertFalse(southernHemisphere("America/Boa_Vista", "BR"))
        assertTrue(southernHemisphere("Etc/UTC", "BR"))
        val scores = listOf(
            LocalHomeScore("track-0", 1, 20, 0, 1, quarterPlays = 15, seasonPlays = listOf(0, 0, 0, 50)),
            LocalHomeScore("track-1", 1, 100, 0, 0, quarterPlays = 0, seasonPlays = listOf(80, 0, 0, 0)),
            LocalHomeScore("track-2", 1, 2, 1, 1, quarterPlays = 2),
        )
        val picks = byWavefoldRanking(tracks.asSequence(), scores, day, zone, season = south)
        assertEquals(listOf("track-0", "track-2"), picks.getValue(ByWavefoldMix.QUARTER))
        assertEquals("track-0", picks.getValue(ByWavefoldMix.SUMMER).first())
        assertFalse(ByWavefoldMix.WINTER in picks)
        assertFalse(ByWavefoldMix.SPRING in picks)
        assertFalse(ByWavefoldMix.AUTUMN in picks)
        val calendar = SeasonCalendar(zone)
        assertEquals(WavefoldSeason.AUTUMN, calendar.northernSeason(LocalDate.of(2026, 12, 20)))
        assertEquals(WavefoldSeason.WINTER, calendar.northernSeason(LocalDate.of(2026, 12, 22)))
        assertEquals(WavefoldSeason.SPRING, calendar.northernSeason(LocalDate.of(2027, 4, 1)))
        assertEquals(WavefoldSeason.SUMMER, calendar.northernSeason(LocalDate.of(2027, 7, 1)))
    }

    @Test fun boundedSelectionAndDayParts() {
        assertEquals(listOf(4L, 3L, 0L, 2L), mergeDayPartCounts(listOf(1, 2, 0, 2), listOf(3, 1)))
        assertEquals(WavefoldDayPart.DAWN, WavefoldDayPart.atHour(0))
        assertEquals(WavefoldDayPart.MORNING, WavefoldDayPart.atHour(6))
        assertEquals(WavefoldDayPart.AFTERNOON, WavefoldDayPart.atHour(12))
        assertEquals(WavefoldDayPart.NIGHT, WavefoldDayPart.atHour(18))
        assertTrue(byWavefoldRanking(tracks.asSequence(), emptyList(), day, zone, limit=999).values.all { it.size<=50 })
        assertTrue(byWavefoldRanking(tracks.asSequence(), emptyList(), day, zone, limit=0).isEmpty())
    }
}
