package app.wavefold.player

import app.wavefold.player.data.stats.ReplayPeriod
import app.wavefold.player.ui.replay.editorialBuckets
import java.time.LocalDate
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ReplayChartBucketsTest {
    @Test fun weekIncludesSundayAndMarksFutureDaysUnavailable() {
        val buckets = editorialBuckets(
            ReplayPeriod.THIS_WEEK,
            mapOf("2026-12-26" to 90L, "2026-12-27" to 100L, "2026-12-30" to 20L, "2026-12-31" to 500L),
            LocalDate.of(2026, 12, 30),
            Locale.US,
        )
        assertEquals(7, buckets.size)
        assertEquals(listOf(100L, 0L, 0L, 20L, null, null, null), buckets.map { it.ms })
        assertEquals("Sunday", buckets.first().accessibleLabel)
    }

    @Test fun monthlyBinsCoverEveryDayOfLeapMonth() {
        val buckets = editorialBuckets(
            ReplayPeriod.THIS_MONTH,
            (1..29).associate { "2024-02-%02d".format(Locale.US, it) to 1L },
            LocalDate.of(2024, 2, 29),
            Locale.US,
        )
        assertEquals(listOf(7L, 7L, 7L, 7L, 1L), buckets.map { it.ms })
        assertEquals("29", buckets.last().label)
    }

    @Test fun yearlyBinsRespectPeriodBoundaries() {
        val buckets = editorialBuckets(
            ReplayPeriod.THIS_YEAR,
            mapOf("2025-12-31" to 50L, "2026-01-01" to 10L, "2026-02-01" to 20L, "2026-03-01" to 999L),
            LocalDate.of(2026, 2, 15),
            Locale.US,
        )
        assertEquals(12, buckets.size)
        assertEquals(listOf(10L, 20L), buckets.take(2).map { it.ms })
        assertTrue(buckets.drop(2).all { it.ms == null })
    }

    @Test fun unavailableOrUnsupportedBreakdownsAreNotInvented() {
        val today = LocalDate.of(2026, 12, 30)
        assertTrue(editorialBuckets(ReplayPeriod.THIS_WEEK, emptyMap(), today, Locale.US).isEmpty())
        val days = mapOf(today.toString() to 50L)
        assertTrue(editorialBuckets(ReplayPeriod.TODAY, days, today, Locale.US).isEmpty())
        assertTrue(editorialBuckets(ReplayPeriod.ALL_TIME, days, today, Locale.US).isEmpty())
    }
}
