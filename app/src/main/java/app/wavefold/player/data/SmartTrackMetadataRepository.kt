package app.wavefold.player.data

import android.content.Context
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.net.Uri
import app.wavefold.player.data.model.Song
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.security.MessageDigest
import java.io.File
import android.os.ParcelFileDescriptor
import java.util.Locale

/**
 * Metadata-only probe for rule-based playlists. Runs on bounded background
 * workers, never plays or scans audio samples, never uses the network.
 * Results are stored by device URI + file modification stamp, separately
 * from playlist state. Permission failures are not cached as valid results.
 */
internal object SmartTrackMetadataRepository {
    private const val SPACE = "wavefold_smart_metadata_v1"
    private val io = Dispatchers.IO.limitedParallelism(3)
    private val memory = object : LinkedHashMap<String, SmartTrackMetadata>(256, .75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, SmartTrackMetadata>?) = size > 8192
    }
    private val digest = ThreadLocal.withInitial { MessageDigest.getInstance("SHA-256") }
    private val hex = "0123456789abcdef"
    private fun key(song: Song): String? = song.localUri?.let {
        val bytes = digest.get()!!.digest((it + "\u0000" + song.localDateModifiedSeconds).toByteArray())
        buildString(64) { for (b in bytes) { val v = b.toInt() and 255; append(hex[v ushr 4]); append(hex[v and 15]) } }
    }

    internal fun invalidateEditedTrack(context:Context,song:Song) {
        val id=key(song)?:return
        synchronized(memory){memory.remove(id)}
        runCatching{LocalMetadataDatabase.of(context).remove(SPACE,id)}
    }

    private fun encode(m: SmartTrackMetadata) = JSONObject().apply {
        // Only rows for AAC/MP4/ALAC are upgraded from older caches.
        put("codecProbeVersion",1)
        m.genre?.let { put("genre", it) }
        m.year?.let { put("year", it) }
        m.quality?.let { put("quality", it) }
        m.bitrateKbps?.let { put("kbps", it) }
    }.toString()

    private fun decode(value: String, upgradeCodec: Boolean): SmartTrackMetadata? = runCatching {
        JSONObject(value).let { j ->
            if(upgradeCodec && j.optInt("codecProbeVersion")<1)return@runCatching null
            SmartTrackMetadata(j.optString("genre").takeIf(String::isNotBlank),
                j.optInt("year").takeIf { it in 1000..2999 },
                j.optString("quality").takeIf { it in setOf("LOSSLESS","HIGH","STANDARD") },
                j.optInt("kbps").takeIf { it > 0 })
        }
    }.getOrNull()

    private fun cached(context: Context, song: Song, key: String): SmartTrackMetadata? {
        synchronized(memory) { memory[key]?.let { return it } }
        if (song.localDateModifiedSeconds == null) return null // no durable identity for invalidation
        val result = runCatching { LocalMetadataDatabase.of(context).get(SPACE,key) }.getOrNull()?.let { decode(it,extension(song)?.lowercase(Locale.ROOT) in LocalAacAlacMetadata.extensions) }
        if (result != null) synchronized(memory) { memory[key] = result }
        return result
    }

    private fun extension(song: Song): String? = song.localPath?.substringAfterLast('.', "")
        ?.takeIf { it.isNotBlank() } ?: song.localUri?.let { Uri.parse(it).lastPathSegment?.substringAfterLast('.', "") }
        ?.takeIf { it.isNotBlank() }

    private fun fallback(song: Song) = SmartTrackMetadata(
        year = SmartMetadataFacts.year(song.localReleaseDate),
        quality = SmartMetadataFacts.quality(null,extension(song),null,song.sourceQuality)
    )

    private fun setSource(retriever: MediaMetadataRetriever, context: Context, uri: Uri) {
        if (uri.scheme == "file" && uri.path != null) retriever.setDataSource(uri.path)
        else retriever.setDataSource(context,uri)
    }

    private fun setSource(extractor: MediaExtractor, context: Context, uri: Uri) {
        if (uri.scheme == "file" && uri.path != null) extractor.setDataSource(uri.path!!)
        else extractor.setDataSource(context,uri,null)
    }

    private fun probeAacAlac(context:Context,uri:Uri):String? = runCatching {
        if(uri.scheme=="file") uri.path?.let { path -> File(path).inputStream().use { LocalAacAlacMetadata.codec(it.channel) } }
        else context.contentResolver.openFileDescriptor(uri,"r")?.let { descriptor ->
            ParcelFileDescriptor.AutoCloseInputStream(descriptor).use { LocalAacAlacMetadata.codec(it.channel) }
        }
    }.getOrNull()

    private fun probe(context: Context, song: Song): SmartTrackMetadata? {
        val uri = song.localUri?.let(Uri::parse) ?: return null
        if (uri.scheme !in setOf("content","file")) return null
        var genre: String? = null
        var year: Int? = SmartMetadataFacts.year(song.localReleaseDate)
        var kbps: Int? = null
        var containerMime: String? = null
        var readable = false
        val retriever = MediaMetadataRetriever()
        try {
            setSource(retriever,context,uri)
            readable = true
            genre = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_GENRE)?.trim()?.takeIf(String::isNotBlank)?.take(512)
            year = year ?: SmartMetadataFacts.year(retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_YEAR))
                ?: SmartMetadataFacts.year(retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DATE))
            kbps = SmartMetadataFacts.bitrate(retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_BITRATE)?.toLongOrNull())
            containerMime = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_MIMETYPE)
        } catch (_: Exception) {
            // Provider or codec unavailable; preserve known indexed facts.
        } finally { runCatching { retriever.release() } }
        val ext = extension(song)?.lowercase(Locale.ROOT)
        val needsCodecProbe=ext in LocalAacAlacMetadata.extensions ||
            containerMime?.lowercase(Locale.ROOT) in setOf("audio/mp4","video/mp4","audio/x-m4a","audio/aac","audio/alac","audio/mp4a-latm")
        // On Samsung and other OEMs ALAC may not expose an audio track via
        // MediaExtractor at all. Its bounded MP4 header still identifies it.
        val headerCodec=if(needsCodecProbe) probeAacAlac(context,uri) else null
        if(headerCodec!=null)readable=true
        var codecMime = headerCodec ?: containerMime
        // The common formats already have an unambiguous codec. Probe the
        // container's audio track only where it disambiguates its quality.
        if ((headerCodec==null && (needsCodecProbe || ext !in setOf("mp3","flac","opus","dsf","dff","ape","wv"))) || kbps == null) {
            val extractor = MediaExtractor()
            try {
                setSource(extractor,context,uri)
                for (i in 0 until extractor.trackCount) {
                    val format = extractor.getTrackFormat(i)
                    val mime = format.getString(MediaFormat.KEY_MIME)
                    if (mime?.startsWith("audio/") != true) continue
                    if(headerCodec==null)codecMime = mime
                    readable = true
                    if (kbps == null && format.containsKey(MediaFormat.KEY_BIT_RATE)) {
                        kbps = SmartMetadataFacts.bitrate(format.getInteger(MediaFormat.KEY_BIT_RATE).toLong())
                    }
                    break
                }
            } catch (_: Exception) {
            } finally { runCatching { extractor.release() } }
        }
        if (!readable) return null
        return SmartTrackMetadata(genre,year,SmartMetadataFacts.quality(codecMime,ext,kbps,song.sourceQuality),kbps)
    }

    /** Processes one selected song without requiring an internet connection. */
    suspend fun metadata(context: Context, song: Song): SmartTrackMetadata = withContext(io) {
        currentCoroutineContext().ensureActive()
        val cacheKey = key(song) ?: return@withContext fallback(song)
        cached(context,song,cacheKey)?.let { return@withContext it }
        val result = probe(context,song) ?: return@withContext fallback(song)
        synchronized(memory) { memory[cacheKey] = result }
        if (song.localDateModifiedSeconds != null) runCatching {
            LocalMetadataDatabase.of(context).put(SPACE,mapOf(cacheKey to encode(result)))
        }
        result
    }

    /**
     * For broad rules, use one bounded write per block instead of forcing a
     * SQLite transaction for every track. It streams each fact into the rule
     * evaluator; the caller doesn't need to retain a million metadata objects.
     */
    suspend fun forEachMetadata(context: Context, songs: Iterable<Song>, consume: (Song, SmartTrackMetadata) -> Unit) = withContext(io) {
        val pending = LinkedHashMap<String,String>(64)
        fun flush() {
            if (pending.isNotEmpty()) {
                runCatching { LocalMetadataDatabase.of(context).put(SPACE,pending) }
                pending.clear()
            }
        }
        try {
            for (song in songs) {
                currentCoroutineContext().ensureActive()
                val id = key(song)
                val existing = id?.let { cached(context,song,it) }
                val fresh = if (id != null && existing == null) probe(context,song) else null
                if (fresh != null && id != null) {
                    synchronized(memory) { memory[id] = fresh }
                    if (song.localDateModifiedSeconds != null) pending[id] = encode(fresh)
                }
                consume(song, existing ?: fresh ?: fallback(song))
                if (pending.size >= 64) flush()
            }
        } finally { flush() }
    }
}
