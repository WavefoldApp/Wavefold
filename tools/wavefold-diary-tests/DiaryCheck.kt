package app.wavefold.player.data.stats

import java.time.LocalDate
import java.time.YearMonth
import kotlinx.coroutines.*
import kotlin.system.measureTimeMillis

fun main() = runBlocking {
    val december = YearMonth.of(2026, 12)
    val dec1 = december.atDay(1)
    val dec25 = december.atDay(25)
    val dec31 = december.atDay(31)
    val january = YearMonth.of(2027, 1)
    val febLeap = YearMonth.of(2028, 2)
    check(MusicDiary.calendar(december).first().take(2) == listOf(null, null))
    check(MusicDiary.calendar(december).first()[2] == dec1)
    val sundayStart = YearMonth.of(2027, 8)
    check(MusicDiary.calendar(sundayStart).first()[0] == sundayStart.atDay(1))
    for (m in listOf(december, january, febLeap, sundayStart)) {
        val weeks = MusicDiary.calendar(m)
        check(weeks.all { it.size == 7 })
        check(weeks.flatten().filterNotNull() == (1..m.lengthOfMonth()).map(m::atDay))
        weeks.forEach { week -> week.forEachIndexed { i, day ->
            check(day == null || day.dayOfWeek.value % 7 == i)
        } }
    }
    check(MusicDiary.selectionForMonth(febLeap, LocalDate.of(2028, 1, 31), LocalDate.of(2028, 3, 1)) == febLeap.atDay(29))
    check(MusicDiary.selectionForMonth(december, LocalDate.of(2026, 11, 30), dec25) == dec25)
    check(MusicDiary.selectionForMonth(january, dec31, january.atDay(14)) == january.atDay(14))

    // Daily aggregates must not be extracted from the entry's monthly totals
    // or month-level timestamp. A track can occur on both days, with separate
    // actual listening lengths and a zero play count on a partial play.
    val a = TrackEntry(id="a", title="A", artist="One", art="content://audio/1/albumart",
        ms=100_000, plays=2, last=999999, days=mutableMapOf(
            dec1.toString() to DayStats(20_000, 0),
            dec25.toString() to DayStats(80_000, 2),
            "2027-01-01" to DayStats(500_000, 20), // invalid for this bucket
        ))
    val b = TrackEntry(id="b", title="B", artist="Two", ms=30_000, plays=1,
        days=mutableMapOf(dec1.toString() to DayStats(30_000, 1)))
    val bucket = StoredBucket(month=december.toString(), tracks=listOf(a,b),
        days=mapOf(1 to 50_000L, 25 to 80_000L, 31 to 123_000L),
        trackDays=mapOf(dec1.toString() to DayStats(50_000,1), dec25.toString() to DayStats(80_000,2),
            dec31.toString() to DayStats(123_000, 4)))
    val report = MusicDiary.fromBucket(december, bucket)
    check(report.days.size == 31)
    check(report.day(dec1)?.let { it.ms == 50_000L && it.plays == 1L && it.tracks.map { r -> r.track.id } == listOf("b","a") && !it.incomplete } == true)
    check(report.day(dec25)?.let { it.ms == 80_000L && it.plays == 2L && it.tracks.single().track.id == "a" &&
        it.topArtwork == "content://audio/1/albumart" && !it.incomplete } == true)
    check(report.day(dec31)?.let { it.ms == 123_000L && it.plays == 4L && it.tracks.isEmpty() && it.incomplete } == true)
    check(report.day(december.atDay(2))?.let { !it.knownActivity && !it.incomplete && it.plays == 0L } == true)
    check(report.day(january.atDay(1)) == null)
    check(a.days.getValue(dec25.toString()) == DayStats(80_000,2) && a.ms == 100_000L) // immutable read
    val legacy = MusicDiary.fromBucket(december, StoredBucket(month=december.toString(),
        days=mapOf(1 to 120_000L), tracks=listOf(TrackEntry(id="old", ms=120_000L, plays=2))))
    check(legacy.day(dec1)?.let { it.ms == 120_000L && it.plays == null && it.incomplete && it.tracks.isEmpty() } == true)
    val legacyMonthlyOnly = MusicDiary.fromBucket(december, StoredBucket(month=december.toString(),
        tracks=listOf(TrackEntry(id="old", ms=120_000L, plays=2))))
    check(legacyMonthlyOnly.days.all { !it.knownActivity && it.plays == null && it.incomplete })
    val mixedLegacy = MusicDiary.fromBucket(december, StoredBucket(month=december.toString(),
        tracks=listOf(TrackEntry(id="old", ms=120_000L, plays=2), a)))
    check(mixedLegacy.day(dec31)?.let { it.plays == null && it.incomplete } == true)
    check(mixedLegacy.day(dec25)?.let { it.tracks.single().track.id == "a" && it.ms==80_000L && it.incomplete && it.plays==null } == true)
    val empty = MusicDiary.fromBucket(january, null)
    check(empty.days.all { it.ms == 0L && it.plays == 0L && !it.knownActivity && !it.incomplete })
    val knownRowsOnly = MusicDiary.fromBucket(december, StoredBucket(month=december.toString(), tracks=listOf(a,b)))
    check(knownRowsOnly.day(dec1)?.let { it.ms == 50_000L && it.plays == 1L && !it.incomplete } == true)
    val blank = MusicDiary.fromBucket(december, StoredBucket(month=december.toString(), tracks=listOf(
        TrackEntry(id="plays-only", days=mutableMapOf(dec25.toString() to DayStats(0,1))))))
    check(blank.day(dec25)?.let { it.knownActivity && it.plays==1L && it.ms==0L }==true)
    println("Sunday-first / leap year / month boundary / empty and future selection / exact per-day totals / legacy unknowns / local cover passed")

    // Large import: one month of 100k unique track entries spread over days.
    // Logical track list avoids retaining synthetic TrackEntry duplicates.
    for (n in listOf(10_000, 100_000)) {
        val logical = object : AbstractList<TrackEntry>() {
            override val size: Int get() = n
            override fun get(index:Int): TrackEntry {
                val date = december.atDay(index%31+1)
                return TrackEntry(id="track-$index", title="Track $index",
                    days=mutableMapOf(date.toString() to DayStats(1000,1)))
            }
        }
        val ms = measureTimeMillis {
            val data = MusicDiary.fromBucket(december, StoredBucket(month=december.toString(), tracks=logical))
            check(data.days.sumOf { it.ms } == 1000L*n)
            check(data.days.sumOf { it.plays ?: -1 } == n.toLong())
            check(data.days.sumOf { it.tracks.size } == n)
        }
        println("$n daily track entries: ${ms}ms; correct monthly total and daily rows")
    }
    val cancellation = launch(start=CoroutineStart.UNDISPATCHED) {
        MusicDiary.fromBucket(december, StoredBucket(month=december.toString(), tracks=object: AbstractList<TrackEntry>() {
            override val size = 1_000_000
            override fun get(index:Int) = TrackEntry(id="track-$index", days=mutableMapOf(dec1.toString() to DayStats(1000,1)))
        }))
    }
    cancellation.cancelAndJoin()
    check(cancellation.isCancelled)
    println("Cancellation passed")
}
