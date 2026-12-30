package app.wavefold.player.data.stats

import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.yield
import java.time.LocalDate
import java.time.YearMonth

/** A single stored daily aggregate; the recorder does not retain the order of individual listens. */
internal data class DiaryTrack(val track: TrackEntry, val ms: Long, val plays: Int)
internal data class DiaryDay(
    val date: LocalDate,
    val ms: Long,
    /** Null means the source did not retain enough daily metadata to establish this count. */
    val plays: Long?,
    val tracks: List<DiaryTrack>,
    val incomplete: Boolean,
) {
    val knownActivity: Boolean get() = ms > 0 || (plays ?: 0L) > 0 || tracks.isNotEmpty()
    val topArtwork: String? get() = tracks.firstOrNull()?.track?.art
}
internal data class DiaryMonth(val month: YearMonth, val days: List<DiaryDay>) {
    fun day(date: LocalDate): DiaryDay? = if (YearMonth.from(date) == month) days.getOrNull(date.dayOfMonth - 1) else null
}

/** Pure conversion of local, already-recorded statistics, with no requests or history writes. */
internal object MusicDiary {
    /** Sunday first, as in the app's Brazilian statistics weeks. Nulls are padding, not listening days. */
    fun calendar(month: YearMonth): List<List<LocalDate?>> {
        val padding = month.atDay(1).dayOfWeek.value % 7
        val cells = MutableList<LocalDate?>(padding) { null }
        for (day in 1..month.lengthOfMonth()) cells.add(month.atDay(day))
        while (cells.size % 7 != 0) cells.add(null)
        return cells.chunked(7)
    }

    fun selectionForMonth(month: YearMonth, previous: LocalDate, today: LocalDate): LocalDate =
        month.atDay(previous.dayOfMonth.coerceAtMost(month.lengthOfMonth())).coerceAtMost(today)

    suspend fun fromBucket(month: YearMonth, bucket: StoredBucket?): DiaryMonth {
        val length = month.lengthOfMonth()
        // The month file has already been parsed by the local statistics reader.
        // Index its day entries once, not the entire history at each calendar tap.
        val rows = Array(length) { ArrayList<DiaryTrack>() }
        val msByTracks = LongArray(length)
        val playsByTracks = LongArray(length)
        val observedDayWithTracks = BooleanArray(length)
        val keys = (1..length).map { month.atDay(it).toString() }
        val keyToIndex = keys.withIndex().associate { it.value to it.index }
        val local = bucket?.takeIf { it.month == month.toString() }
        val coroutine = currentCoroutineContext()
        var readCount = 0
        var unallocatedMonthly = false
        if (local != null) for (track in local.tracks) {
            if (readCount++ and 511 == 0) { coroutine.ensureActive(); yield() }
            if (track.id.isBlank()) continue
            var assignedMs = 0L
            var assignedPlays = 0L
            for ((key, day) in track.days) {
                val index = keyToIndex[key] ?: continue
                val ms = day.ms.coerceAtLeast(0L)
                val plays = day.plays.coerceAtLeast(0)
                observedDayWithTracks[index] = true
                assignedMs = sumWithoutOverflow(assignedMs, ms)
                assignedPlays = sumWithoutOverflow(assignedPlays, plays.toLong())
                if (ms == 0L && plays == 0) continue
                rows[index].add(DiaryTrack(track, ms, plays))
                msByTracks[index] = sumWithoutOverflow(msByTracks[index], ms)
                playsByTracks[index] = sumWithoutOverflow(playsByTracks[index], plays.toLong())
            }
            if (track.ms > assignedMs || track.plays.toLong() > assignedPlays) unallocatedMonthly = true
        }
        // A legacy month may mix older undated totals with new daily rows.
        // If no independent date aggregates exist, an absent day is unknown,
        // not a confidently empty day.
        val lacksDailyBreakdown = local != null && local.days.isEmpty() &&
            local.trackDays.isNullOrEmpty() && unallocatedMonthly
        val days = keys.mapIndexed { index, key ->
            coroutine.ensureActive()
            val recordedDay = local?.trackDays?.get(key)
            val timeFromDay = local?.days?.get(index + 1)?.takeIf { it >= 0L }
            val timeFromAggregate = recordedDay?.ms?.takeIf { it >= 0L }
            // Use totals from real daily counters when available. Legacy or
            // imported data can retain more minutes than the individual rows.
            val elapsed = maxOf(timeFromDay ?: 0L, timeFromAggregate ?: 0L, msByTracks[index])
            val recordedPlays = recordedDay?.plays?.takeIf { it >= 0 }?.toLong()
            val completeTrackTime = observedDayWithTracks[index] && msByTracks[index] == elapsed
            val knownPlays = when {
                recordedPlays != null -> maxOf(recordedPlays, playsByTracks[index])
                completeTrackTime && !lacksDailyBreakdown -> playsByTracks[index]
                elapsed == 0L && !lacksDailyBreakdown -> 0L
                else -> null
            }
            val incomplete = lacksDailyBreakdown || elapsed > msByTracks[index] ||
                (knownPlays != null && knownPlays > playsByTracks[index]) || (elapsed > 0L && knownPlays == null)
            // These are per-track totals. "Most listened first" is the only
            // ordering we can justify, so don't pretend the monthly last-play
            // timestamp describes chronology on an earlier selected day.
            rows[index].sortWith(compareByDescending<DiaryTrack> { it.ms }.thenByDescending { it.plays }
                .thenBy { it.track.title }.thenBy { it.track.id })
            DiaryDay(month.atDay(index + 1), elapsed, knownPlays, rows[index], incomplete)
        }
        return DiaryMonth(month, days)
    }

    private fun sumWithoutOverflow(a: Long, b: Long): Long = if (Long.MAX_VALUE - a < b) Long.MAX_VALUE else a + b
}
