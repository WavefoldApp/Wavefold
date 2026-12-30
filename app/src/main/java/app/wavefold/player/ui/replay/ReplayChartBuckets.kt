package app.wavefold.player.ui.replay

import app.wavefold.player.data.stats.ReplayPeriod
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.TextStyle
import java.util.Locale

/** Compact calendar buckets derived only from recorded daily listening. */
internal data class EditorialBucket(val label: String, val ms: Long?, val accessibleLabel: String = label)

internal fun editorialBuckets(period: ReplayPeriod, dailyListening: Map<String, Long>, today: LocalDate, locale: Locale): List<EditorialBucket> {
    if (dailyListening.isEmpty()) return emptyList()
    fun duration(from: LocalDate, through: LocalDate): Long? {
        if (from > today) return null
        val last = minOf(through, today)
        return generateSequence(from) { day -> day.plusDays(1).takeIf { it <= last } }
            .sumOf { dailyListening[it.toString()]?.coerceAtLeast(0L) ?: 0L }
    }
    return when (period) {
        // Old playback histories cannot provide trustworthy per-hour data
        // for today's range. Keep the real total without inventing an hourly trend.
        ReplayPeriod.TODAY, ReplayPeriod.ALL_TIME -> emptyList()
        ReplayPeriod.THIS_WEEK -> {
            val sunday = today.minusDays((today.dayOfWeek.value % 7).toLong())
            (0L..6L).map {
                val date = sunday.plusDays(it)
                EditorialBucket(date.dayOfWeek.getDisplayName(TextStyle.SHORT, locale), duration(date, date), date.dayOfWeek.getDisplayName(TextStyle.FULL, locale))
            }
        }
        ReplayPeriod.THIS_MONTH -> {
            val month = YearMonth.from(today)
            (1..month.lengthOfMonth() step 7).map { first ->
                val last = minOf(first + 6, month.lengthOfMonth())
                EditorialBucket(if (first == last) "$first" else "$first–$last", duration(month.atDay(first), month.atDay(last)))
            }
        }
        ReplayPeriod.THIS_YEAR -> (1..12).map { month ->
            val ym = YearMonth.of(today.year, month)
            EditorialBucket(ym.month.getDisplayName(TextStyle.NARROW, locale), duration(ym.atDay(1), ym.atEndOfMonth()), ym.month.getDisplayName(TextStyle.FULL, locale))
        }
    }
}
