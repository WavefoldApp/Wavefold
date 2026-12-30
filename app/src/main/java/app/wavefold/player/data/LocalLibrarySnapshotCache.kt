package app.wavefold.player.data

import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * One process-local MediaStore snapshot. Concurrent callers share the same
 * scan; a failed/cancelled read or an invalidation during the read never
 * replaces the cache with incomplete results.
 */
internal class LocalLibrarySnapshotCache<K, V : Any>(
    private val lifetimeMs: Long,
    private val now: () -> Long,
) {
    private data class Entry<K, V>(val key: K, val value: V, val readAt: Long)
    private val mutex = Mutex()
    private var entry: Entry<K, V>? = null

    suspend fun get(key: () -> K, read: suspend (K) -> V?): V? = mutex.withLock {
        val currentKey = key()
        entry?.let {
            val age = now() - it.readAt
            if (it.key == currentKey && age >= 0 && age < lifetimeMs) return@withLock it.value
        }
        val value = read(currentKey) ?: return@withLock null
        if (currentKey == key()) entry = Entry(currentKey, value, now())
        value
    }

    suspend fun clear() = mutex.withLock { entry = null }
}

/** Avoid a locale formatter allocation and format-string parse for each MediaStore row. */
internal fun localDurationText(ms: Long): String {
    val totalSeconds = ms / 1_000
    return "${totalSeconds / 60}:${(totalSeconds % 60).toString().padStart(2, '0')}"
}
