package app.wavefold.player.data

/** A track keeps its lazy-list identity if an earlier row is removed or moved. */
internal fun stableLocalTrackKeys(songs: List<app.wavefold.player.data.model.Song>): List<String> {
    val counts = HashMap<String,Int>()
    return songs.map { song ->
        val id = song.localUri ?: song.videoId
        val occurrence = counts.getOrDefault(id,0)
        counts[id] = occurrence + 1
        "local-track:$id#$occurrence"
    }
}
