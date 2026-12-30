package app.wavefold.player.data.stats

import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId

/** Each listening day has exactly one annual recap, independent of statistics periods. */
internal object RecapCycle {
    fun start(year: Int): LocalDate = LocalDate.of(year - 1, 12, 8)
    fun end(year: Int): LocalDate = LocalDate.of(year, 12, 7)
    fun yearFor(day: LocalDate): Int = if (day > end(day.year)) day.year + 1 else day.year
    fun months(year: Int): List<YearMonth> = generateSequence(YearMonth.from(start(year))) { it.plusMonths(1) }
        .takeWhile { it <= YearMonth.from(end(year)) }.toList()

    data class Slice(val bucket: StoredBucket, val clockComplete: Boolean)

    /** A full month uses the original aggregates. The boundary months only
     * use recorded per-day counters: never assign un-dated legacy tracks to
     * the wrong year or estimate a missing daily hour breakdown. */
    fun slice(bucket: StoredBucket, year: Int): Slice? {
        val month = runCatching { YearMonth.parse(bucket.month) }.getOrNull() ?: return null
        val start = start(year)
        val end = end(year)
        if (month.atEndOfMonth() < start || month.atDay(1) > end) return null
        if (month.atDay(1) >= start && month.atEndOfMonth() <= end) return Slice(bucket, true)
        fun inside(day: Int): Boolean = runCatching { month.atDay(day) in start..end }.getOrDefault(false)
        fun filtered(days: Map<String, DayStats>): MutableMap<String, DayStats> =
            days.filterKeys { key ->
                runCatching { LocalDate.parse(key) }.getOrNull()?.let { YearMonth.from(it) == month && it in start..end } == true
            }.mapValuesTo(linkedMapOf()) { it.value.copy() }

        val dayTotals = bucket.days.filterKeys(::inside)
        // When all actual listening in an old month is on one side of the
        // boundary, its whole monthly counters and clock are still exact.
        if (bucket.days.isNotEmpty() && bucket.days.filterKeys { !inside(it) }.values.all { it == 0L } &&
            bucket.days.values.sum() == bucket.hours.sum() && bucket.tracks.all { it.days.isEmpty() ||
                it.days.keys.all { key -> runCatching { LocalDate.parse(key) in start..end }.getOrDefault(false) } }) {
            return Slice(bucket, true)
        }
        val endMs = end.plusDays(1).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli() - 1
        val tracks = bucket.tracks.mapNotNull { item ->
            val days = filtered(item.days)
            val ms = days.values.sumOf { it.ms }
            val plays = days.values.sumOf { it.plays }
            if (ms <= 0 && plays <= 0) null else item.copy(ms = ms, plays = plays, last = minOf(item.last, endMs), days = days)
        }
        fun names(entries: List<NameEntry>) = entries.mapNotNull { item ->
            val days = filtered(item.days)
            val ms = days.values.sumOf { it.ms }
            val plays = days.values.sumOf { it.plays }
            if (ms <= 0 && plays <= 0) null else item.copy(ms = ms, plays = plays, days = days)
        }
        val dailyHours = bucket.hoursByDay.orEmpty().filterKeys(::inside)
        val clockComplete = dayTotals.all { (day, ms) -> dailyHours[day].orEmpty().sum() == ms }
        val hours = if (clockComplete) List(24) { hour -> dailyHours.values.sumOf { it.getOrElse(hour) { 0L } } }
            else List(24) { 0L }
        return Slice(bucket.copy(tracks = tracks, artists = names(bucket.artists), albums = names(bucket.albums),
            hours = hours, days = dayTotals, trackDays = bucket.trackDays?.let(::filtered),
            artistDays = bucket.artistDays?.let(::filtered), albumDays = bucket.albumDays?.let(::filtered),
            hoursByDay = dailyHours), clockComplete)
    }
}
