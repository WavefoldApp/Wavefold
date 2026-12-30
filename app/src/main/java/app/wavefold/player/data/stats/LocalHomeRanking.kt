package app.wavefold.player.data.stats

internal data class LocalHomeScore(
    val id: String,
    val last: Long,
    val totalPlays: Long,
    val recentPlays: Long,
    val monthPlays: Long = recentPlays,
    val dayPartPlays: List<Long> = emptyList(),
    val quarterPlays: Long = 0L,
    val seasonPlays: List<Long> = emptyList(),
)

internal enum class LocalHomeKind { ON_REPEAT, RECENT, TOP }

internal data class LocalHomeSelection(val kind: LocalHomeKind, val ids: List<String>)

/** The editorial card uses only recency; do not rank retired Home shelves. */
internal fun localRecentRanking(scores: List<LocalHomeScore>, limit: Int = 20): List<String> =
    scores.asSequence()
        .filter { it.last > 0 }
        .sortedWith(compareByDescending<LocalHomeScore> { it.last }.thenBy { it.id })
        .take(limit.coerceAtLeast(0))
        .map { it.id }
        .toList()

internal fun localHomeRanking(scores: List<LocalHomeScore>, limit: Int = 20): List<LocalHomeSelection> {
    val repeat = scores.filter { it.recentPlays >= 2 }
        .sortedWith(compareByDescending<LocalHomeScore> { it.recentPlays }.thenByDescending { it.last }.thenBy { it.id })
    val recent = scores.filter { it.last > 0 }
        .sortedWith(compareByDescending<LocalHomeScore> { it.last }.thenBy { it.id })
    val top = scores.filter { it.totalPlays > 0 }
        .sortedWith(compareByDescending<LocalHomeScore> { it.totalPlays }.thenByDescending { it.last }.thenBy { it.id })
    return listOf(LocalHomeKind.ON_REPEAT to repeat, LocalHomeKind.RECENT to recent, LocalHomeKind.TOP to top)
        .filter { it.second.isNotEmpty() }
        .map { (kind, ranked) -> LocalHomeSelection(kind, ranked.take(limit).map { it.id }) }
}

/** Stable, independent mixes; short tracks and long tracks compete by plays. */
internal fun automaticMixRanking(scores: List<LocalHomeScore>, limit: Int = 50): Map<String, List<String>> =
    linkedMapOf(
        "repeat" to scores.filter { it.recentPlays >= 2 }
            .sortedWith(compareByDescending<LocalHomeScore> { it.recentPlays }.thenByDescending { it.last }.thenBy { it.id }),
        "replay" to scores.filter { it.monthPlays > 0 }
            .sortedWith(compareByDescending<LocalHomeScore> { it.monthPlays }.thenByDescending { it.last }.thenBy { it.id }),
    ).mapValues { (_, entries) -> entries.take(limit).map { it.id } }.filterValues { it.isNotEmpty() }

/** Stable layout keys for the three local shelves; no dependence on translations. */
internal fun LocalHomeKind.layoutKey():String = "wavefold_local_home_"+name.lowercase()
