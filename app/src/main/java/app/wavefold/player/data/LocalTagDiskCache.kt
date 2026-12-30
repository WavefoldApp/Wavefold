package app.wavefold.player.data

import android.content.Context
import app.wavefold.player.data.model.Song
import org.json.JSONArray
import java.security.MessageDigest

/**
 * Persist only the declared classification and release ordering tags, never
 * audio, artwork, lyrics, file names or paths. A changed file gets a new key.
 * Unknown is a valid cached result, so unchanged files aren't reopened.
 */
internal object LocalTagDiskCache {
    private const val NAME = "wavefold_local_file_tags_v2"
    private fun store(context: Context) = LocalMetadataDatabase.of(context).also {
        it.migratePreferences(context, NAME, listOf(NAME))
    }
    private val hex = "0123456789abcdef"
    private val digest = ThreadLocal.withInitial { MessageDigest.getInstance("SHA-256") }

    private fun key(song: Song): String? {
        val uri = song.localUri ?: return null
        val modified = song.localDateModifiedSeconds?.takeIf { it > 0L } ?: return null
        val raw = "$uri\u0000$modified\u0000${song.localPath.orEmpty()}\u0000${song.title}\u0000${song.localFileArtist?:song.artist}\u0000${song.durationText.orEmpty()}"
        val suffix=(song.localPath ?: uri).substringAfterLast('.', "").lowercase(java.util.Locale.ROOT)
        // Upgrade only aliases that old builds treated as unsupported tags.
        val versioned=if(suffix in setOf("adts","alac")) "$raw|aac-alac-tags-v1" else raw
        val bytes = digest.get()!!.digest(versioned.toByteArray(Charsets.UTF_8))
        return buildString(64) {
            bytes.forEach { b -> val n = b.toInt() and 255; append(hex[n shr 4]); append(hex[n and 15]) }
        }
    }

    fun read(context: Context, song: Song): ExplicitAudioTags.FileTags? {
        val hash = key(song) ?: return null
        val value = runCatching { store(context).get(NAME,hash) }.getOrNull() ?: return null
        return decode(value)
    }

    /** Same key and decode rules as the individual lookup. */
    fun readMany(context: Context, songs: List<Song>): List<ExplicitAudioTags.FileTags?> {
        if (songs.isEmpty()) return emptyList()
        val keys = songs.map(::key)
        val rows = runCatching { store(context).getMany(NAME, keys.filterNotNull()) }.getOrDefault(emptyMap())
        return keys.map { it?.let(rows::get)?.let(::decode) }
    }

    private fun decode(value: String): ExplicitAudioTags.FileTags? =
        runCatching {
            val row = JSONArray(value)
            // A legacy row has never scanned total-track/disc tags. Rescan
            // once in bounded background batches, not on initial launch.
            if (row.length()<11 || row.optInt(10) != 2) return@runCatching null
            val rating = when (row.optInt(0, -1)) { 1 -> true; 0 -> false; else -> null }
            ExplicitAudioTags.FileTags(rating,
                if (row.isNull(1)) null else LocalReleaseDates.normalize(row.optString(1)),
                if (row.isNull(2)) null else row.optString(2).takeIf { it.isNotBlank() },
                LocalReleaseKind.stored(row.optString(3))?.name,
                row.optLong(4,0).takeIf { it>0 },
                if (row.isNull(5)) null else row.optString(5).takeIf { it.isNotBlank() },
                row.length()>=6,
                if (row.isNull(6)) null else row.optString(6).takeIf { it.isNotBlank() },
                row.length()>=7,
                row.optInt(7,0).takeIf { it>0 },
                row.optInt(8,0).takeIf { it>0 },
                row.optJSONArray(9)?.let { names -> (0 until names.length()).mapNotNull { names.optString(it).takeIf(String::isNotBlank) } }.orEmpty())
        }.getOrNull()

    @Synchronized
    fun write(context: Context, rows: List<Pair<Song, ExplicitAudioTags.FileTags>>) {
        if (rows.isEmpty()) return
        val entries = rows.mapNotNull { (song, tags) -> key(song)?.let { it to tags } }.toMap()
        if (entries.isEmpty()) return
        val values = entries.mapValues { (_, tags) ->
            JSONArray().put(when (tags.explicit) { true -> 1; false -> 0; null -> -1 })
                .put(tags.releaseDate ?: org.json.JSONObject.NULL)
                .put(tags.albumArtist ?: org.json.JSONObject.NULL)
                .put(tags.releaseType ?: org.json.JSONObject.NULL)
                .put(tags.catalogueTrackId ?: org.json.JSONObject.NULL)
                .put(tags.isrc ?: org.json.JSONObject.NULL)
                .put(tags.duplicateArtistByline ?: org.json.JSONObject.NULL)
                .put(tags.totalTracks ?: org.json.JSONObject.NULL)
                .put(tags.totalDiscs ?: org.json.JSONObject.NULL)
                .put(JSONArray(tags.structuredArtistNames))
                .put(2)
                .toString()
        }
        runCatching { store(context).put(NAME, values) }
    }
}
