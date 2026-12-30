package app.wavefold.player.playback

import android.content.Context
import android.content.SharedPreferences
import app.wavefold.player.data.model.ArtistRef
import app.wavefold.player.data.model.Song
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.util.UUID

/**
 * A bounded queue snapshot for restoring playback after process death.
 *
 * Queue contents are serialized only when Media3 reports that the playlist
 * changed. The frequently changing index and position live in a separate,
 * tiny journal, keyed by the immutable queue record and entry identity. A
 * crash between those two preference writes falls back to the base record
 * rather than applying the position to another recording.
 */
object LastPlayed {

    class Snapshot(val songs: List<Song>, val index: Int, val positionMs: Long)

    private lateinit var prefs: SharedPreferences
    private lateinit var progress: SharedPreferences
    private data class Record(val id: String, val queue: StoredQueue, var durable: Boolean)
    private var active: Record? = null
    @Volatile private var enabled = false
    @Volatile var preferenceRevision = 0L
        private set
    private val json = Json { ignoreUnknownKeys = true }

    @Synchronized
    fun init(context: Context) {
        prefs = app.wavefold.player.compat.WavefoldPreferences.open(context, PREFS_NAME)
        progress = context.getSharedPreferences(PROGRESS_PREFS_NAME, Context.MODE_PRIVATE)
        active = null
        // A listener who has opted out must never revive an old session.
        // Default-on upgrades retain the same legacy snapshot format.
        if (!enabled) clearImmediately()
    }

    @Synchronized
    fun setEnabled(value: Boolean) {
        if (enabled != value) preferenceRevision++
        enabled = value
        if (!value && ::prefs.isInitialized) clearImmediately()
    }

    @Synchronized
    internal fun initForTesting(
        testPrefs: SharedPreferences,
        enabled: Boolean = true,
        testProgress: SharedPreferences = testPrefs,
    ) {
        prefs = testPrefs
        progress = testProgress
        active = null
        setEnabled(enabled)
    }

    internal fun window(size: Int, index: Int): IntRange {
        if (size <= 0) return IntRange.EMPTY
        val safeIndex = index.coerceIn(0, size - 1)
        val start = (safeIndex - MAX_QUEUE_HISTORY).coerceAtLeast(0)
        return start until (safeIndex + 1 + KEEP_AHEAD).coerceAtMost(size)
    }

    /** Persist at most 25 previous entries, the current one, and 50 upcoming entries. */
    @Synchronized
    fun saveQueue(songs: List<Song>, index: Int, positionMs: Long) =
        save(songs,index,positionMs,immediately=false)

    /** Explicit queue edits/pause/shutdown are durable before returning. */
    @Synchronized
    fun saveQueueImmediately(songs: List<Song>, index: Int, positionMs: Long) =
        save(songs,index,positionMs,immediately=true)

    private fun save(songs: List<Song>, index: Int, positionMs: Long, immediately: Boolean) {
        if (!enabled) return
        if (songs.isEmpty()) {
            if (immediately) clearImmediately() else clear()
            return
        }
        val safeIndex=index.coerceIn(songs.indices)
        val bounds=window(songs.size,safeIndex)
        val localIndex=safeIndex-bounds.first
        val stored=StoredQueue(tracks=songs.subList(bounds.first,bounds.last+1).map(StoredTrack::from))
        val existing=active
        if(existing!=null && existing.queue==stored) {
            // Media3 may report the same transition more than once. Do not
            // rewrite dozens of metadata rows to update a scalar.
            if(immediately) ensureBaseDurable(existing)
            writeProgress(existing,localIndex,positionMs,immediately)
            return
        }
        val encoded=runCatching {
            json.encodeToString(StoredQueue.serializer(),stored)
        }.getOrNull()?.takeIf { it.length <= MAX_QUEUE_CHARS } ?: return
        val token=UUID.randomUUID().toString()
        val editor=prefs.edit()
            .putString(KEY_RECORD_ID,token)
            .putString(KEY_QUEUE,encoded)
            .putInt(KEY_INDEX,localIndex)
            .putLong(KEY_POSITION,positionMs.coerceAtLeast(0L))
        val durable=if(immediately)editor.commit() else {editor.apply();false}
        active=Record(token,stored,durable)
        // The old journal has a different token and cannot move this queue,
        // even if the process dies before the next progress update.
    }

    /** Index AND identity must match. Return false so the service captures a
     * fresh bounded queue on a reordered/removed occurrence rather than
     * writing a position against a different recording. */
    @Synchronized
    fun savePlaybackState(
        index: Int, positionMs: Long, mediaId: String, entryId: String?,
        immediately: Boolean = false,
    ): Boolean {
        if(!enabled)return true
        val record=active ?: return false
        val track=record.queue.tracks.getOrNull(index) ?: return false
        if(track.id!=mediaId || track.entryId!=entryId)return false
        if(immediately)ensureBaseDurable(record)
        writeProgress(record,index,positionMs,immediately)
        return true
    }

    private fun ensureBaseDurable(record:Record) {
        if(record.durable)return
        // SharedPreferences.commit waits for previously queued apply writes
        // on this file. The queue's immutable token is written in the same
        // transaction as its original JSON and fallback playhead.
        record.durable=prefs.edit().putString(KEY_RECORD_ID,record.id).commit()
    }

    private fun writeProgress(record:Record,index:Int,positionMs:Long,immediately:Boolean) {
        val track=record.queue.tracks[index]
        val position=positionMs.coerceAtLeast(0L)
        val unchanged=runCatching {
            progress.getString(PROGRESS_RECORD,null)==record.id &&
                progress.getInt(PROGRESS_INDEX,-1)==index &&
                progress.getLong(PROGRESS_POSITION,-1L)==position &&
                progress.getString(PROGRESS_MEDIA,null)==track.id &&
                progress.getString(PROGRESS_ENTRY,null)==track.entryId
        }.getOrDefault(false)
        // Even a same-value commit is intentional at pause/seek boundaries:
        // it waits for earlier asynchronous progress writes.
        if(unchanged && !immediately)return
        val editor=progress.edit().putString(PROGRESS_RECORD,record.id)
            .putInt(PROGRESS_INDEX,index).putLong(PROGRESS_POSITION,position)
            .putString(PROGRESS_MEDIA,track.id).putString(PROGRESS_ENTRY,track.entryId)
        if(immediately)editor.commit() else editor.apply()
    }

    @Synchronized
    fun load(): Snapshot? {
        if (!enabled) return null
        val raw = runCatching { prefs.getString(KEY_QUEUE, null) }.getOrNull() ?: return null
        if (raw.length > MAX_QUEUE_CHARS) return null
        val stored = runCatching { json.decodeFromString<StoredQueue>(raw) }.getOrNull()
            ?: return null
        if (stored.tracks.isEmpty() || stored.tracks.size > MAX_QUEUE_HISTORY + 1 + KEEP_AHEAD) return null
        if(stored.tracks.any{it.id.isBlank()})return null
        val token=runCatching{prefs.getString(KEY_RECORD_ID,null)}.getOrNull()
        val baseIndex=runCatching{prefs.getInt(KEY_INDEX,stored.legacyIndex ?: 0)}.getOrNull() ?: return null
        val basePosition=runCatching{prefs.getLong(KEY_POSITION,stored.legacyPositionMs ?: 0L)}.getOrNull() ?: return null
        if(baseIndex !in stored.tracks.indices)return null
        val journal=runCatching {
            if(token.isNullOrBlank() || progress.getString(PROGRESS_RECORD,null)!=token)return@runCatching null
            val index=progress.getInt(PROGRESS_INDEX,-1)
            val row=stored.tracks.getOrNull(index) ?: return@runCatching null
            if(progress.getString(PROGRESS_MEDIA,null)!=row.id ||
                progress.getString(PROGRESS_ENTRY,null)!=row.entryId)return@runCatching null
            index to progress.getLong(PROGRESS_POSITION,basePosition)
        }.getOrNull()
        // A load only sets the in-process record if no other record is ahead
        // of it. Its base was previously persisted (or is in this process).
        if(!token.isNullOrBlank() && active?.id!=token)active=Record(token,stored,durable=true)
        val (index,position)=journal ?: (baseIndex to basePosition)
        return Snapshot(stored.tracks.map(StoredTrack::toSong),index,position.coerceAtLeast(0L))
    }

    @Synchronized
    fun clear() {
        active=null
        prefs.edit().clear().apply()
        if(progress!==prefs)progress.edit().clear().apply()
    }

    /** Remove a stale queue before another one is installed. */
    @Synchronized
    fun clearImmediately() {
        active=null
        prefs.edit().clear().commit()
        if(progress!==prefs)progress.edit().clear().commit()
    }

    @Serializable
    private data class StoredQueue(
        val tracks: List<StoredTrack>,
        /** Compatibility with queue snapshots written before scalar state was separated. */
        val index: Int? = null,
        /** Compatibility with queue snapshots written before scalar state was separated. */
        val positionMs: Long? = null,
    ) {
        val legacyIndex: Int? get() = index
        val legacyPositionMs: Long? get() = positionMs
    }

    @Serializable
    private data class StoredArtist(val name: String, val browseId: String? = null)

    @Serializable
    private data class StoredTrack(
        val id: String,
        val title: String,
        val artist: String,
        val artwork: String? = null,
        val auto: Boolean = false,
        val tier: String? = null,
        val entryId: String? = null,
        val local: String? = null,
        val path: String? = null,
        val duration: String? = null,
        val album: String? = null,
        val albumId: String? = null,
        val artistId: String? = null,
        val artists: List<StoredArtist> = emptyList(),
        val trackNumber: Int? = null,
        val discNumber: Int? = null,
        val localAlbumPageId: String? = null,
        val localAlbumArtist: String? = null,
        val localFileArtist: String? = null,
        val localReleaseDate: String? = null,
        val localReleaseType: String? = null,
        val localDateModifiedSeconds: Long? = null,
        val localDateAddedSeconds: Long? = null,
        val sourceQuality: String? = null,
        val sourceHiRes: Boolean = false,
        val videoOrigin: Boolean? = null,
        val podcast: Boolean = false,
        val explicit: Boolean? = null,
        val video: Boolean = false,
        val radio: String? = null,
        val source: String? = null,
        val sourceType: String? = null,
        val sourceId: String? = null,
    ) {
        fun toSong(): Song {
            val resolvedTier = when (tier) {
                "USER_QUEUE" -> app.wavefold.player.data.model.QueueTier.USER_QUEUE
                "CONTEXT" -> app.wavefold.player.data.model.QueueTier.CONTEXT
                "AUTOPLAY" -> app.wavefold.player.data.model.QueueTier.AUTOPLAY
                else -> if (auto) app.wavefold.player.data.model.QueueTier.AUTOPLAY else app.wavefold.player.data.model.QueueTier.CONTEXT
            }
            return Song(
                videoId = id,
                title = title,
                artist = artist,
                thumbnailUrl = artwork,
                durationText = duration,
                albumName = album,
                albumId = albumId,
                artistId = artistId,
                artists = artists.map { ArtistRef(it.name, it.browseId) },
                trackNumber = trackNumber,
                discNumber = discNumber,
                localAlbumPageId = localAlbumPageId,
                localAlbumArtist = localAlbumArtist,
                localFileArtist = localFileArtist,
                localReleaseDate = localReleaseDate,
                localReleaseType = localReleaseType,
                localDateModifiedSeconds = localDateModifiedSeconds,
                localDateAddedSeconds = localDateAddedSeconds,
                sourceQuality = sourceQuality,
                sourceHiRes = sourceHiRes,
                isExplicit = explicit,
                isVideo = video,
                isVideoOrigin = videoOrigin ?: video,
                isPodcast = podcast,
                queueTier = resolvedTier,
                queueEntryId = entryId,
                radioName = radio,
                playbackSource = source,
                playbackSourceType = sourceType?.let {
                    runCatching { app.wavefold.player.data.model.PlaybackSourceType.valueOf(it) }.getOrNull()
                },
                playbackSourceId = sourceId,
                localUri = local,
                localPath = path,
            )
        }

        companion object {
            fun from(song: Song) = StoredTrack(
                id = song.videoId,
                title = song.title,
                artist = song.artist,
                artwork = song.thumbnailUrl,
                auto = song.fromAutoplay,
                tier = song.queueTier.name,
                entryId = song.queueEntryId,
                local = song.localUri,
                path = song.localPath,
                duration = song.durationText,
                album = song.albumName,
                albumId = song.albumId,
                artistId = song.artistId,
                artists = song.artists.map { StoredArtist(it.name, it.browseId) },
                trackNumber = song.trackNumber,
                discNumber = song.discNumber,
                localAlbumPageId = song.localAlbumPageId,
                localAlbumArtist = song.localAlbumArtist,
                localFileArtist = song.localFileArtist,
                localReleaseDate = song.localReleaseDate,
                localReleaseType = song.localReleaseType,
                localDateModifiedSeconds = song.localDateModifiedSeconds,
                localDateAddedSeconds = song.localDateAddedSeconds,
                sourceQuality = song.sourceQuality,
                sourceHiRes = song.sourceHiRes,
                videoOrigin = song.isVideoOrigin,
                podcast = song.isPodcast,
                explicit = song.isExplicit,
                video = song.isVideo,
                radio = song.radioName,
                source = song.playbackSource,
                sourceType = song.playbackSourceType?.name,
                sourceId = song.playbackSourceId,
            )
        }
    }

    private const val KEEP_AHEAD = 50
    private const val MAX_QUEUE_CHARS = 2 * 1024 * 1024
    private const val PREFS_NAME = "wavefold_last_played"
    private const val PROGRESS_PREFS_NAME = "wavefold_queue_progress"
    private const val KEY_RECORD_ID = "queue_record"
    private const val PROGRESS_RECORD = "progress_record"
    private const val PROGRESS_INDEX = "progress_index"
    private const val PROGRESS_POSITION = "progress_position"
    private const val PROGRESS_MEDIA = "progress_media"
    private const val PROGRESS_ENTRY = "progress_entry"
    private const val KEY_QUEUE = "queue"
    private const val KEY_INDEX = "index"
    private const val KEY_POSITION = "position"
}
