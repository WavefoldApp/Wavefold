package app.wavefold.player.data.listentogether

import app.wavefold.player.data.model.Song
import java.security.MessageDigest
import java.text.Normalizer
import java.util.Locale
import kotlin.math.abs

/** MediaStore URIs are private to their device, not room track identifiers. */
internal object LocalPartyTracks {
    const val PREFIX = "wavefold-local:"
    private val whitespace = Regex("[\\p{Z}\\s]+")
    private const val HEX = "0123456789abcdef"
    private val idPattern = Regex("wavefold-local:[0-9a-f]{64}")

    fun isLocalSong(id: String) = id.startsWith("content://") || id.startsWith("file://")
    fun isLocalTrack(id: String) = id.startsWith(PREFIX)

    private fun key(value: String): String =
        Normalizer.normalize(value, Normalizer.Form.NFKC)
            .lowercase(Locale.ROOT).replace(whitespace, " ").trim()

    // The file location and the original library identifier never leave the device.
    // Metadata is matched locally; this is a lookup key, not a file fingerprint.
    fun id(song: Song): String {
        if (!isLocalSong(song.videoId)) return song.videoId
        val title = key(song.title)
        val artist = key(song.artist)
        val label = "${title.length}:$title${artist.length}:$artist"
        val digest = MessageDigest.getInstance("SHA-256").digest(label.toByteArray(Charsets.UTF_8))
        return buildString(PREFIX.length + digest.size * 2) {
            append(PREFIX)
            for (byte in digest) {
                val octet = byte.toInt() and 0xff
                append(HEX[octet ushr 4])
                append(HEX[octet and 0xf])
            }
        }
    }

    fun durationMs(text: String?): Long? {
        val parts = text?.trim()?.split(':') ?: return null
        if (parts.size !in 2..3) return null
        val numbers = parts.map { it.toLongOrNull()?.takeIf { n -> n in 0..9999 } ?: return null }
        if (numbers.drop(1).any { it >= 60 }) return null
        return (numbers.fold(0L) { total, n -> total * 60 + n } * 1000L).takeIf { it > 0 }
    }

    fun describe(song: Song, playerDurationMs: Long): PartyTrack = PartyTrack(
        videoId = id(song),
        title = song.title,
        artist = song.artist,
        thumbnailUrl = song.thumbnailUrl?.takeUnless { isLocalSong(song.videoId) }
            ?.takeIf { it.startsWith("https://") },
        durationMs = playerDurationMs.takeIf { it > 0L } ?: durationMs(song.durationText),
        fromAutoplay = song.fromAutoplay,
    )

    fun matches(track: PartyTrack, song: Song): Boolean {
        if (!isLocalTrack(track.videoId) || !idPattern.matches(track.videoId) ||
            !isLocalSong(song.videoId) || song.title.isBlank() ||
            key(track.title) != key(song.title) || key(track.artist) != key(song.artist) ||
            id(song) != track.videoId
        ) return false
        val wanted = track.durationMs ?: return true
        val candidate = durationMs(song.durationText) ?: return false
        return wanted > 0 && wanted in (candidate - 2_000)..(candidate + 2_000)
    }

    /** Narrow by metadata before hashing, especially on very large local libraries. */
    fun index(songs: List<Song>): Map<Pair<String, String>, List<Song>> =
        songs.asSequence().filter { isLocalSong(it.videoId) }
            .groupBy { key(it.title) to key(it.artist) }

    fun resolve(track: PartyTrack, index: Map<Pair<String, String>, List<Song>>): Song? {
        val wanted = track.durationMs
        val candidates = index[key(track.title) to key(track.artist)].orEmpty().filter { matches(track, it) }
        if (wanted == null) return candidates.singleOrNull()
        return candidates.minByOrNull { abs((durationMs(it.durationText) ?: 0L) - wanted) }
    }
}
