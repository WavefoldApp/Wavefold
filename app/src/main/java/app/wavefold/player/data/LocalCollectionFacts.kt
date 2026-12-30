package app.wavefold.player.data

import app.wavefold.player.data.model.ArtistRef
import app.wavefold.player.data.model.Song
import app.wavefold.player.data.model.durationMillis
import app.wavefold.player.data.model.normalizedArtistName

/** A summary of the current indexed rows, never an online catalogue estimate. */
data class LocalCollectionEntry(
    val artists: List<ArtistRef>,
    val artistCredit: String,
    val albumKey: String?,
    val albumName: String?,
    val durationMs: Long,
)

data class LocalCollectionFacts(
    val tracks: Int,
    val artists: Int,
    val albums: Int,
    val durationMs: Long,
) {
    companion object {
        @JvmStatic
        fun fromEntries(entries: Iterable<LocalCollectionEntry>): LocalCollectionFacts {
            val artistIds = mutableMapOf<String, MutableSet<String>>()
            val albumIds = mutableMapOf<String, MutableSet<String>>()
            fun valid(name: String?): String? = name?.trim()?.takeUnless {
                it.isBlank() || it.equals("<unknown>", true) || it.equals("unknown", true)
            }?.let(::normalizedArtistName)?.takeIf { it.isNotEmpty() }
            fun record(map: MutableMap<String, MutableSet<String>>, name: String, id: String?) {
                val ids = map.getOrPut(name) { mutableSetOf() }
                if (!id.isNullOrBlank()) ids += id
            }
            fun count(map: Map<String, Set<String>>): Int {
                // Known identities stay distinct even if names match. Unlinked
                // credits count only when no known ID exists for the same name.
                val distinctIds = map.values.flatten().toSet().size
                return distinctIds + map.count { it.value.isEmpty() }
            }
            var tracks = 0
            var duration = 0L
            for (entry in entries) {
                tracks++
                duration += entry.durationMs.coerceAtLeast(0L)
                val refs = entry.artists.filter { valid(it.name) != null }
                if (refs.isNotEmpty()) refs.forEach { ref ->
                    valid(ref.name)?.let { record(artistIds, it, ref.browseId) }
                } else {
                    // Keep an unstructured credit intact: splitting on slashes
                    // or ampersands would turn bands such as AC/DC into strangers.
                    valid(entry.artistCredit)?.let { record(artistIds, it, null) }
                }
                valid(entry.albumName)?.let { album ->
                    // MediaStore release IDs group compilations correctly. With
                    // tags only, include the artist credit to avoid merging
                    // different artists' Greatest Hits into one album.
                    val key = album + "\u0000" + (valid(entry.artistCredit) ?: "")
                    record(albumIds, key, entry.albumKey)
                }
            }
            return LocalCollectionFacts(tracks, count(artistIds), count(albumIds), duration)
        }

        fun fromSongs(songs: List<Song>): LocalCollectionFacts = fromEntries(
            songs.asSequence().map { song ->
                LocalCollectionEntry(
                    artists = song.artists.ifEmpty {
                        song.artistId?.let { listOf(ArtistRef(song.artist, it)) }.orEmpty()
                    },
                    artistCredit = song.artist,
                    albumKey = song.localAlbumPageId ?: song.albumId,
                    albumName = song.albumName,
                    durationMs = song.durationMillis(),
                )
            }.asIterable(),
        )
    }
}
