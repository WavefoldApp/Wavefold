package app.wavefold.player

import app.wavefold.player.data.profile.SeasonalCelebration
import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate

class SeasonalCelebrationTest {
    private fun d(s: String) = LocalDate.parse(s)
    @Test fun recapDaysKeepNormalIconAndHolidaysRemain() {
        val cases = mapOf("2026-12-07" to null, "2026-12-08" to null,
            "2026-12-24" to SeasonalCelebration.CHRISTMAS, "2026-12-25" to SeasonalCelebration.CHRISTMAS,
            "2026-12-26" to null, "2026-12-31" to SeasonalCelebration.NEW_YEAR,
            "2027-01-01" to SeasonalCelebration.NEW_YEAR, "2027-01-02" to null,
            "2026-10-31" to SeasonalCelebration.HALLOWEEN, "2027-03-28" to SeasonalCelebration.EASTER,
            "2025-04-20" to SeasonalCelebration.EASTER, "2026-04-05" to SeasonalCelebration.EASTER)
        cases.forEach { (date,season) -> assertEquals(date, season, SeasonalCelebration.on(d(date))) }
    }
    @Test fun recapWindowDoesNotChangeWhileIconsStayNormal() {
        for (day in 8..23) {
            val date = LocalDate.of(2026, 12, day)
            assertNull(SeasonalCelebration.on(date))
            assertEquals(2026, SeasonalCelebration.recapYear(date))
        }
        for (day in 26..30) {
            val date = LocalDate.of(2026, 12, day)
            assertNull(SeasonalCelebration.on(date))
            assertEquals(2026, SeasonalCelebration.recapYear(date))
        }
        assertEquals(d("2026-12-24"), SeasonalCelebration.nextChange(d("2026-12-08")))
        assertEquals(d("2026-12-31"), SeasonalCelebration.nextChange(d("2026-12-26")))
    }
    @Test fun boundaryWakeSkipsDaysWithoutChange() {
        assertEquals(d("2026-12-26"), SeasonalCelebration.nextChange(d("2026-12-25")))
        assertEquals(d("2027-01-02"), SeasonalCelebration.nextChange(d("2026-12-31")))
        assertEquals(d("2026-04-05"), SeasonalCelebration.nextChange(d("2026-01-02")))
        assertEquals(2026, SeasonalCelebration.recapYear(d("2026-12-31")))
        assertNull(SeasonalCelebration.recapYear(d("2027-01-01")))
    }
}
