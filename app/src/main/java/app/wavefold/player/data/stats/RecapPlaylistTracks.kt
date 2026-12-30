package app.wavefold.player.data.stats

import app.wavefold.player.data.model.Song

/** One entry per actually recorded track identity, never guessed by title. */
internal fun recapPlaylistTracks(entries: List<TrackEntry>): List<Song> =
    entries.filter { it.id.isNotBlank() && (it.ms > 0 || it.plays > 0) && !it.podcast }
        .groupBy { it.id }
        .values
        .sortedWith(compareByDescending<List<TrackEntry>> { tracks -> tracks.sumOf { it.ms } }
            .thenByDescending { tracks -> tracks.sumOf { it.plays } }
            .thenBy { it.first().id })
        .map { tracks ->
            val entry = tracks.maxBy { it.last }
            Song(videoId = entry.id, title = entry.title, artist = entry.artist,
                thumbnailUrl = entry.art, artistId = entry.artistId, albumId = entry.albumId,
                albumName = entry.album,
                localUri = entry.id.takeIf { it.startsWith("content://") || it.startsWith("file://") })
        }
