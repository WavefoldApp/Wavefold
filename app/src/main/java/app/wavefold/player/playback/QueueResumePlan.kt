package app.wavefold.player.playback

import app.wavefold.player.data.model.Song

/** Only the bounded queue window is examined for availability on a cold start. */
internal object QueueResumePlan {
    // Larger logical contexts need not allocate thousands of MediaItems at startup.
    // The physical snapshot retains the current playhead and a bounded next/previous window.
    const val MAX_LOGICAL_TRACKS = 4096

    data class Selection(val songs: List<Song>, val index: Int, val positionMs: Long)

    fun select(
        songs: List<Song>,
        savedIndex: Int,
        savedPositionMs: Long,
        available: (Song) -> Boolean,
    ): Selection? {
        if (savedIndex !in songs.indices) return null
        // Index, rather than media id, is the identity here: the same song can
        // occur multiple times in one queue.
        val kept = songs.indices.filter { available(songs[it]) }
        if (kept.isEmpty()) return null
        val current = kept.indexOf(savedIndex)
        if (current >= 0) {
            return Selection(kept.map(songs::get), current, savedPositionMs.coerceAtLeast(0))
        }
        // If the old file is gone, use the next available row (or the final
        // earlier row) at 0. Never seek another recording to the old position.
        val fallback = kept.indexOfFirst { it > savedIndex }.let {
            if (it < 0) kept.lastIndex else it
        }
        return Selection(kept.map(songs::get), fallback, 0)
    }
}
