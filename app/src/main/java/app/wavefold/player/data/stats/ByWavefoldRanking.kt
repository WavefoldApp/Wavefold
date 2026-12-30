package app.wavefold.player.data.stats

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.PriorityQueue
import kotlin.math.ln

/** Local time buckets are shared by the editorial mixes and the Home greeting. */
internal enum class WavefoldDayPart {
    DAWN, MORNING, AFTERNOON, NIGHT;
    companion object {
        fun atHour(hour: Int): WavefoldDayPart = entries[hour.coerceIn(0, 23) / 6]
    }
}

internal enum class ByWavefoldMix(val key: String, val part: WavefoldDayPart? = null) {
    MORNING("morning", WavefoldDayPart.MORNING),
    AFTERNOON("afternoon", WavefoldDayPart.AFTERNOON),
    NIGHT("night", WavefoldDayPart.NIGHT),
    DAWN("dawn", WavefoldDayPart.DAWN),
    FOR_YOU("for-you"),
    REDISCOVER("rediscover"),
    DISCOVERY("discovery"),
}

internal data class ByWavefoldTrack(val id: String, val artistKey: String, val liked: Boolean)

internal fun mergeDayPartCounts(a: List<Long>, b: List<Long>): List<Long> =
    if (a.isEmpty() && b.isEmpty()) emptyList()
    else List(WavefoldDayPart.entries.size) { index ->
        val first = a.getOrNull(index)?.coerceAtLeast(0) ?: 0L
        val second = b.getOrNull(index)?.coerceAtLeast(0) ?: 0L
        first + second.coerceAtMost(Long.MAX_VALUE - first)
    }

/**
 * Bounded selectors: scan the local index once, store only the top candidates
 * per mix, diversify by album artist, then resolve against the current index.
 * Daily jitter is deterministic for a track and mix (not input order), so
 * changing pages never reshuffles a mix. Historical time buckets are evidence
 * of listening habits, not audio mood/BPM classification.
 */
internal fun byWavefoldRanking(
    tracks: Sequence<ByWavefoldTrack>,
    scores: List<LocalHomeScore>,
    day: LocalDate,
    zone: ZoneId,
    limit: Int = 30,
    cancelCheck: () -> Unit = {},
): Map<ByWavefoldMix, List<String>> {
    val max = limit.coerceIn(0, 50)
    if (max == 0) return emptyMap()
    val indexedScores = scores.associateBy { it.id }
    val affinity = HashMap<String, Double>()
    // The source is a reusable sequence from the immutable library snapshot.
    var visited = 0
    for (track in tracks) {
        if (++visited % 1024 == 0) cancelCheck()
        val score = indexedScores[track.id] ?: continue
        if (track.artistKey.isNotBlank()) {
            affinity.merge(track.artistKey, ln(1.0 + score.monthPlays.coerceAtLeast(0)) + if (track.liked) 2.0 else 0.0, Double::plus)
        }
    }
    data class Candidate(val id: String, val artist: String, val rank: Double)
    val worstFirst = compareBy<Candidate> { it.rank }.thenByDescending { it.id }
    val heaps = ByWavefoldMix.entries.associateWith { PriorityQueue(worstFirst) }
    val cap = max * 4
    val now = day.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
    fun jitter(id: String, kind: ByWavefoldMix): Double {
        var x = id.hashCode().toLong() xor (day.toEpochDay() * -7046029254386353131L) xor (kind.ordinal.toLong() * 6364136223846793005L)
        x = (x xor (x ushr 30)) * -4658895280553007687L
        x = (x xor (x ushr 27)) * -7723592293110705685L
        return ((x xor (x ushr 31)) ushr 11).toDouble() / 9007199254740992.0
    }
    visited = 0
    for (track in tracks) {
        if (++visited % 1024 == 0) cancelCheck()
        if (track.id.isBlank()) continue
        val score = indexedScores[track.id]
        val total = score?.totalPlays?.coerceAtLeast(0) ?: 0L
        val month = score?.monthPlays?.coerceAtLeast(0) ?: 0L
        val last = score?.last ?: 0L
        val daysAgo = if (last > 0) ((now - last).coerceAtLeast(0) / 86_400_000L) else Long.MAX_VALUE
        val artistAffinity = ln(1.0 + (affinity[track.artistKey] ?: 0.0))
        val taste = 1.5 * ln(1.0 + month) + 0.6 * ln(1.0 + total) + artistAffinity + if (track.liked) 2.0 else 0.0
        for (kind in ByWavefoldMix.entries) {
            val noise = jitter(track.id, kind)
            val rank = when {
                kind.part != null -> {
                    val observed = score?.dayPartPlays?.getOrNull(kind.part.ordinal) ?: 0L
                    // Older records know only their latest timestamp. Use it
                    // as one weak signal, never infer a full listening history.
                    val oldHint = if (score?.dayPartPlays.isNullOrEmpty() && last > 0 &&
                        WavefoldDayPart.atHour(Instant.ofEpochMilli(last).atZone(zone).hour) == kind.part) 1.0 else 0.0
                    3.0 * ln(1.0 + observed.coerceAtLeast(0)) + oldHint + 0.8 * taste + 2.7 * noise
                }
                kind == ByWavefoldMix.FOR_YOU -> taste + 2.5 * noise
                kind == ByWavefoldMix.REDISCOVER -> {
                    if (total == 0L || daysAgo < 14L) continue
                    1.4 * ln(1.0 + total) + ln(1.0 + daysAgo.coerceAtMost(365L)) + artistAffinity + noise
                }
                else -> {
                    if (total > 0L) continue
                    1.2 * artistAffinity + 3.5 * noise
                }
            }
            val heap = heaps.getValue(kind)
            val candidate = Candidate(track.id, track.artistKey, rank)
            if (heap.size < cap) heap.add(candidate)
            else if (worstFirst.compare(candidate, heap.peek()) > 0) { heap.poll(); heap.add(candidate) }
        }
    }
    return heaps.mapValues { (_, heap) ->
        val sorted = heap.sortedWith(worstFirst.reversed())
        val result = LinkedHashSet<String>()
        val artists = HashMap<String, Int>()
        val perArtist = maxOf(2, max / 5)
        for (candidate in sorted) {
            if (result.size == max) break
            if (candidate.artist.isBlank() || (artists[candidate.artist] ?: 0) < perArtist) {
                if (result.add(candidate.id)) artists.merge(candidate.artist, 1, Int::plus)
            }
        }
        if (result.size < max) for (candidate in sorted) {
            result.add(candidate.id)
            if (result.size == max) break
        }
        result.toList()
    }.filterValues { it.isNotEmpty() }
}
