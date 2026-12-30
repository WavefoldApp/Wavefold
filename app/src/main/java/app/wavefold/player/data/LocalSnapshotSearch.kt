package app.wavefold.player.data

import java.lang.ref.WeakReference
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

/**
 * Exact substring search over the *displayed* immutable library snapshot.
 * The next character can only narrow a previous result. No disk query or
 * case-normalized surrogate can disagree with the credited artist on screen.
 *
 * Cache references, not duplicated metadata, and bound both the number of
 * snapshots/queries and total retained references. Computation never happens
 * under the cache lock, so an obsolete/cancelled keystroke cannot stall a new one.
 */
internal class LocalSnapshotSearch<T : Any>(
    private val matches: (T, String) -> Boolean,
    private val maxSnapshots: Int = 3,
    private val maxQueries: Int = 12,
    private val maxReferences: Int = 100_000,
    private val fallback: ((String) -> ((T) -> Int)?)? = null,
) {
    private class Snapshot<T>(source: List<T>) {
        val identity = WeakReference(source)
        val results = LinkedHashMap<String, List<T>>(8, 0.75f, true)
        val fallbackResults = LinkedHashMap<String, List<T>>(4, 0.75f, true)
    }
    private val snapshots = ArrayList<Snapshot<T>>()
    private var references = 0

    private fun remove(snapshot: Snapshot<T>) {
        references -= snapshot.results.values.sumOf { it.size }
        snapshots.remove(snapshot)
    }

    @Synchronized
    private fun find(source: List<T>): Snapshot<T> {
        snapshots.filter { it.identity.get() == null }.forEach(::remove)
        val old = snapshots.firstOrNull { it.identity.get() === source }
        if (old != null) {
            snapshots.remove(old)
            snapshots.add(old)
            return old
        }
        while (snapshots.size >= maxSnapshots.coerceAtLeast(1)) remove(snapshots.first())
        return Snapshot(source).also(snapshots::add)
    }

    private data class Work<T>(val snapshot: Snapshot<T>, val rows: List<T>, val exact: Boolean)

    @Synchronized
    private fun work(source: List<T>, query: String): Work<T> {
        val snapshot = find(source)
        snapshot.results[query]?.let { return Work(snapshot, it, true) }
        // Use an exact string prefix, never a locale-folded key: the predicate
        // remains identical to the original Kotlin contains(ignoreCase=true).
        val prefix = snapshot.results.keys.filter { query.startsWith(it) }.maxByOrNull(String::length)
        return Work(snapshot, prefix?.let { snapshot.results[it] } ?: source, false)
    }

    @Synchronized
    private fun remember(snapshot: Snapshot<T>, query: String, rows: List<T>) {
        // The snapshot might have been displaced while a long scan ran.
        if (snapshot !in snapshots || rows.size > maxReferences) return
        snapshot.results.remove(query)?.let { references -= it.size }
        while (snapshot.results.size >= maxQueries.coerceAtLeast(1)) {
            val oldest = snapshot.results.entries.iterator()
            references -= oldest.next().value.size
            oldest.remove()
        }
        while (references + rows.size > maxReferences) {
            val oldestSnapshot = snapshots.firstOrNull { it.results.isNotEmpty() } ?: break
            val oldest = oldestSnapshot.results.entries.iterator()
            references -= oldest.next().value.size
            oldest.remove()
        }
        snapshot.results[query] = rows
        references += rows.size
    }

    suspend fun search(source: List<T>, query: String): List<T> {
        if (query.isBlank()) return source
        val context = currentCoroutineContext()
        context.ensureActive()
        val work = work(source, query)
        val rows = if (work.exact) work.rows else {
            val found = ArrayList<T>()
            var index = 0
            for (row in work.rows) {
                if ((index++ and 255) == 0) context.ensureActive()
                if (matches(row, query)) found.add(row)
            }
            context.ensureActive()
            remember(work.snapshot, query, found)
            found
        }
        // A typo match is NOT monotonic when typing another letter. Never use
        // fallback hits as the source of a later exact/prefix search.
        if (rows.isNotEmpty()) return rows
        val scorer = fallback?.invoke(query) ?: return rows
        cachedFallback(work.snapshot, query)?.let { return it }
        val folded = ArrayList<T>(FALLBACK_LIMIT)
        val typo = ArrayList<T>(FALLBACK_LIMIT)
        var index = 0
        for (row in source) {
            if ((index++ and 127) == 0) context.ensureActive()
            when (scorer(row)) {
                LocalTypoQuery.FOLDED -> {
                    folded.add(row)
                    if (folded.size == FALLBACK_LIMIT) break
                }
                LocalTypoQuery.TYPO -> if (typo.size < FALLBACK_LIMIT) typo.add(row)
            }
        }
        context.ensureActive()
        val result = if (folded.size == FALLBACK_LIMIT) folded
            else folded + typo.take(FALLBACK_LIMIT - folded.size)
        rememberFallback(work.snapshot, query, result)
        return result
    }

    @Synchronized
    private fun cachedFallback(snapshot: Snapshot<T>, query: String): List<T>? = snapshot.fallbackResults[query]

    @Synchronized
    private fun rememberFallback(snapshot: Snapshot<T>, query: String, rows: List<T>) {
        if (snapshot !in snapshots) return
        snapshot.fallbackResults[query] = rows
        while (snapshot.fallbackResults.size > 4) {
            val oldest = snapshot.fallbackResults.entries.iterator()
            oldest.next()
            oldest.remove()
        }
    }

    companion object {
        internal const val FALLBACK_LIMIT = 256
    }
}

/** Geometric milestones cap copied prefixes below twice the final catalogue. */
internal class LocalProgressMilestones(private val initial: Int = 256) {
    private var next = initial.coerceAtLeast(1).toLong()
    fun reached(count: Int): Boolean {
        if (count.toLong() < next) return false
        while (next <= count.toLong()) next *= 4
        return true
    }
}
