package app.wavefold.player.data

import app.wavefold.player.data.model.Song
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.yield
import java.io.InputStream
import java.security.MessageDigest

/** Explicit, read-only comparison of the bounded examples in an audit group.
 * Identical SHA-256 plus length means the file contents match, not necessarily
 * separate storage (two paths might be hard links). Different bytes do not
 * establish different recordings: tags, encoding or art also change bytes. */
internal object LocalFileComparison {
    enum class State { IDENTICAL, DIFFERENT, UNAVAILABLE, UNCONFIRMED }
    data class Result(val state: State, val group: Int? = null)
    data class Stamp(val size: Long?, val modified: Long?)
    private data class Fingerprint(val length: Long, val sha256: String)

    const val MAX_ROWS = 6
    private const val BUFFER_SIZE = 64 * 1024

    /**
     * A single stream at a time, one reusable 64 KiB buffer, chunk-level
     * cancellation. Caller schedules this on IO; never run on the UI thread.
     * No persistent fingerprint or permission cache.
     */
    suspend fun compare(
        examples: List<Song>,
        open: (Song) -> InputStream?,
        stamp: (Song) -> Stamp? = { null },
    ): List<Result> {
        require(examples.size <= MAX_ROWS)
        val coroutine = currentCoroutineContext()
        val buffer = ByteArray(BUFFER_SIZE)
        val fingerprints = arrayOfNulls<Fingerprint>(examples.size)
        val identities = examples.map { it.localPath?.takeIf(String::isNotBlank) ?: it.localUri }
        val seen = HashSet<String>()
        for ((index, song) in examples.withIndex()) {
            coroutine.ensureActive()
            val identity = identities[index] ?: continue
            if (!seen.add(identity) || song.localUri.isNullOrBlank()) continue
            val hash = try {
                val before = stamp(song)
                val stream = open(song) ?: continue
                val digest = MessageDigest.getInstance("SHA-256")
                var size = 0L
                stream.use { input ->
                    while (true) {
                        coroutine.ensureActive()
                        val length = input.read(buffer)
                        if (length < 0) break
                        if (length == 0) {
                            // A provider can transiently return 0; don't spin.
                            yield()
                            val single = input.read()
                            if (single < 0) break
                            digest.update(single.toByte())
                            size++
                        } else {
                            digest.update(buffer, 0, length)
                            size += length
                        }
                    }
                }
                coroutine.ensureActive()
                val after = stamp(song)
                // A changed/missing file isn't a verified observation. Empty
                // files are not playable tracks and aren't called duplicates.
                if (size <= 0 || before != after ||
                    (before?.size != null && before.size != size)) null
                else Fingerprint(size, digest.digest().joinToString("") { byte -> "%02x".format(byte.toInt() and 0xff) })
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                null
            }
            fingerprints[index] = hash
        }
        coroutine.ensureActive()
        val successful = fingerprints.filterNotNull().size
        val counts = fingerprints.filterNotNull().groupingBy { it }.eachCount()
        val groups = LinkedHashMap<Fingerprint, Int>()
        return fingerprints.map { hash ->
            when {
                hash == null -> Result(State.UNAVAILABLE)
                counts.getValue(hash) > 1 -> Result(State.IDENTICAL, groups.getOrPut(hash) { groups.size + 1 })
                successful > 1 -> Result(State.DIFFERENT)
                else -> Result(State.UNCONFIRMED)
            }
        }
    }
}
