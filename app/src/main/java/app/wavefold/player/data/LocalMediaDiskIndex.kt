package app.wavefold.player.data

import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.os.Build
import android.os.CancellationSignal
import android.provider.MediaStore
import app.wavefold.player.data.model.Song
import java.security.MessageDigest
import java.util.Locale
import java.util.UUID

/** Transactional, scoped MediaStore snapshot, streamed in bounded batches.
 * Readers only see a completed generation, even after process death.
 * Stable URI/MediaStore id keeps all playlist and playback references valid.
 */
internal object LocalMediaDiskIndex {
    const val PAGE_SIZE = 256
    private const val ACTIVE = "active_media"
    private fun db(context: Context) = LocalMetadataDatabase.of(context)

    fun scope(context: Context, folder: String, filter: Boolean, downloads: Map<String,String>): String? {
        if (Build.VERSION.SDK_INT < 30) return null
        return runCatching {
            val raw = buildString {
                append("aac-alac-index-v1|").append(folder).append('|').append(filter)
                val volumes = MediaStore.getExternalVolumeNames(context).sorted()
                require(volumes.isNotEmpty())
                volumes.forEach { volume ->
                    append('|').append(volume).append(':').append(MediaStore.getVersion(context,volume))
                        .append(':').append(MediaStore.getGeneration(context,volume))
                }
                downloads.toSortedMap().forEach { (id,uri) -> append('|').append(id).append('=').append(uri) }
            }
            MessageDigest.getInstance("SHA-256").digest(raw.toByteArray()).joinToString("") { "%02x".format(it.toInt() and 255) }
        }.getOrNull()
    }

    /** Only reuse an index if Android itself confirms unchanged volumes and
     * the folder, filter and download mapping still match. */
    fun generation(context: Context, token: String?): String? {
        if (token == null) return null
        val store = db(context)
        return store.state(ACTIVE)?.split(":",limit=2)?.takeIf { it.size == 2 && it[0] == token }?.get(1)
    }

    /** Update just the active generation's scope token after an exact row
     * comparison. Never partially replace a generation or reuse a stale one. */
    fun rebindUnchanged(context: Context, oldToken: String?, generation: String, newToken: String): Boolean {
        if (oldToken == null) return false
        val database = db(context).writableDatabase
        val expected = "$oldToken:$generation"
        val replacement = "$newToken:$generation"
        return database.compileStatement("UPDATE state SET value=? WHERE name=? AND value=?").use { statement ->
            statement.bindString(1, replacement)
            statement.bindString(2, ACTIVE)
            statement.bindString(3, expected)
            statement.executeUpdateDelete() == 1
        }
    }

    class Writer internal constructor(private val store: LocalMetadataDatabase) {
        val generation: String = UUID.randomUUID().toString()
        private val pending = ArrayList<Song>(PAGE_SIZE)
        private var count = 0
        fun add(song: Song) {
            pending.add(song)
            if (pending.size >= PAGE_SIZE) flush()
        }

        private fun flush() {
            if (pending.isEmpty()) return
            val sql = "INSERT INTO tracks VALUES(${List(20) { "?" }.joinToString(",")})"
            val db = store.writableDatabase
            db.beginTransactionNonExclusive()
            try {
                db.compileStatement(sql).use { statement ->
                    pending.forEach { song ->
                        val values = arrayOf<Any?>(generation,count++,song.localUri,song.videoId,song.title,song.artist,
                            song.albumName,song.thumbnailUrl,song.durationText,song.localPath,song.localAlbumPageId,
                            song.localDateAddedSeconds,song.localDateModifiedSeconds,song.trackNumber?.toLong(),song.discNumber?.toLong(),
                            song.localReleaseDate,song.localReleaseType,song.title.lowercase(Locale.ROOT),
                            song.artist.lowercase(Locale.ROOT),song.albumName.orEmpty().lowercase(Locale.ROOT))
                        values.forEachIndexed { i,v -> when (v) {
                            null -> statement.bindNull(i+1)
                            is Long -> statement.bindLong(i+1,v)
                            is Int -> statement.bindLong(i+1,v.toLong())
                            else -> statement.bindString(i+1,v.toString())
                        } }
                        statement.executeInsert()
                    }
                }
                db.setTransactionSuccessful()
            } finally { db.endTransaction() }
            pending.clear()
        }

        fun commit(token: String?) {
            flush()
            val db = store.writableDatabase
            db.beginTransactionNonExclusive()
            try {
                store.setState(db, ACTIVE, "${token.orEmpty()}:$generation")
                db.delete("tracks","generation<>?",arrayOf(generation))
                db.setTransactionSuccessful()
            } finally { db.endTransaction() }
        }

        fun abort() {
            pending.clear()
            store.writableDatabase.delete("tracks","generation=?",arrayOf(generation))
        }
    }

    fun writer(context: Context) = Writer(db(context))

    private fun decode(c: Cursor): Song = Song(
        videoId=c.getString(2),title=c.getString(3),artist=c.getString(4),thumbnailUrl=c.getString(6),
        durationText=c.getString(7),albumName=c.getString(5),localPath=c.getString(8),
        localUri=c.getString(1),localAlbumPageId=c.getString(9),
        localDateAddedSeconds=if(c.isNull(10))null else c.getLong(10),
        localDateModifiedSeconds=if(c.isNull(11))null else c.getLong(11),
        trackNumber=if(c.isNull(12))null else c.getInt(12),discNumber=if(c.isNull(13))null else c.getInt(13),
        localReleaseDate=c.getString(14),localReleaseType=c.getString(15)
    )

    data class Page(val lastPosition: Int, val songs: List<Song>)

    /** Keyset pagination, never OFFSET; stays bounded even at the last page. */
    fun page(context: Context, generation: String, after: Int, query: String = "", signal: CancellationSignal? = null): Page {
        val args = arrayListOf(generation,after.toString())
        val search = if (query.isBlank()) "" else {
            repeat(3) { args.add(query.lowercase(Locale.ROOT)) }
            " AND (instr(search_title,?)>0 OR instr(search_artist,?)>0 OR instr(search_album,?)>0)"
        }
        val sql = """SELECT pos,uri,video_id,title,artist,album,artwork,duration,path,release_id,added,modified,
            track_no,disc_no,release_date,release_type FROM tracks
            WHERE generation=? AND pos>? $search ORDER BY pos LIMIT $PAGE_SIZE"""
        val rows = ArrayList<Song>(PAGE_SIZE)
        var last = after
        db(context).readableDatabase.rawQuery(sql,args.toTypedArray(),signal).use { cursor ->
            while (cursor.moveToNext()) { last=cursor.getInt(0);rows.add(decode(cursor)) }
        }
        return Page(last,rows)
    }

    /** Transitional consumers still take List<Song>; build it from pages on
     * IO without a MediaStore cursor or repeated file-tag reads. */
    fun all(context: Context, generation: String, query: String = "", signal: CancellationSignal? = null,
            onProgress: ((List<Song>) -> Unit)? = null): List<Song> {
        val rows = ArrayList<Song>()
        var position = -1
        val milestones = LocalProgressMilestones()
        while (true) {
            signal?.throwIfCanceled()
            val chunk = page(context,generation,position,query,signal)
            if (chunk.songs.isEmpty()) break
            rows.addAll(chunk.songs)
            position=chunk.lastPosition
            if (onProgress != null && milestones.reached(rows.size)) {
                signal?.throwIfCanceled()
                onProgress(rows.toList())
            }
        }
        return rows
    }
}
