package app.wavefold.player.data

import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

/** Presentation identity only: neither collection is a stored playlist. */
internal object DeviceCollectionCards {
    fun isBuiltIn(id: String?): Boolean = id == "local:all" || id == "local:downloads"

    /** Metadata can have several IDs for one downloaded URI. Count its
     * physical-file identity once without I/O; the existing download index
     * removes missing files when refreshed. Run on a background dispatcher. */
    suspend fun uniqueDownloadCount(saved: Map<String, String>): Int {
        val seen = HashSet<String>()
        val context = currentCoroutineContext()
        saved.values.forEachIndexed { index, uri ->
            if ((index and 1023) == 0) context.ensureActive()
            if (uri.isNotBlank()) seen.add(uri)
        }
        return seen.size
    }
}
