package app.wavefold.player.data.listentogether

import java.nio.ByteBuffer
import java.security.GeneralSecurityException

/**
 * Minimal fixed-width playback state with no file path, account or library fields.
 * A track lookup ID may travel only inside an authenticated encrypted snapshot.
 */
internal data class PrivatePlaybackSnapshot(
    val localLookupId: String,
    val positionMs: Long,
    val playing: Boolean,
    val shared: Boolean=false,
    /** Signed host monotonic capture time (not wall clock nor timezone). */
    val capturedAtMs: Long?=null,
) {
    init {
        require(ID.matches(localLookupId)) { "Expected local room track ID" }
        require(positionMs in 0..MAX_POSITION_MS) { "Invalid local playback position" }
        require(capturedAtMs == null || capturedAtMs in 0L..MAX_CLOCK_MS) { "Invalid host clock" }
    }

    fun encode(): ByteArray = ByteBuffer.allocate(if(capturedAtMs==null) SIZE else TIMED_SIZE)
        .put(if(capturedAtMs==null) version else timedVersion)
        .put(localLookupId.encodeToByteArray())
        .putLong(positionMs)
        .put(((if(playing) 1 else 0) or (if(shared) 2 else 0)).toByte())
        .apply { capturedAtMs?.let(::putLong) }
        .array()

    companion object {
        private const val version: Byte = 1
        private const val timedVersion:Byte = 2
        private const val SIZE = 1 + 79 + 8 + 1
        private const val TIMED_SIZE = SIZE+8
        internal const val MAX_POSITION_MS = 7 * 24 * 60 * 60 * 1_000L
        private const val MAX_CLOCK_MS = 3650L * 24 * 60 * 60 * 1_000L
        const val TRACK_PREFIX = "wavefold-local:"
        private val ID = Regex("${TRACK_PREFIX}[a-f0-9]{64}")

        fun decode(bytes: ByteArray): PrivatePlaybackSnapshot {
            if (bytes.size != SIZE && bytes.size != TIMED_SIZE) invalid()
            val input = ByteBuffer.wrap(bytes)
            val format=input.get()
            if ((format!=version || bytes.size!=SIZE) && (format!=timedVersion || bytes.size!=TIMED_SIZE)) invalid()
            val lookup = ByteArray(79).also { input.get(it) }.decodeToString()
            val position = input.long
            val flags=input.get().toInt()
            if(flags !in 0..3) invalid()
            val playing=flags and 1 != 0
            val shared=flags and 2 != 0
            if (!ID.matches(lookup) || position !in 0..MAX_POSITION_MS) invalid()
            val captured=if(format==timedVersion)input.long.takeIf{it in 0L..MAX_CLOCK_MS} ?: invalid() else null
            return PrivatePlaybackSnapshot(lookup, position, playing,shared,captured)
        }

        private fun invalid(): Nothing = throw GeneralSecurityException("Invalid local playback snapshot")
    }

    override fun toString(): String = "PrivatePlaybackSnapshot"
}
