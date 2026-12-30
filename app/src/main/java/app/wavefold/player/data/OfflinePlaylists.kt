package app.wavefold.player.data

import android.content.Context
import android.content.SharedPreferences
import app.wavefold.player.data.model.Song
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject

/**
 * A playlist saved on the device, independent of the online account.
 * Local tracks keep their URI; online entries keep a reference, not cached
 * audio. The built-in Liked playlist remains reserved for device files.
 */
data class OfflinePlaylist(
    val id: String,
    val title: String,
    /** In the order they were added; the newest like first for [LIKED_ID]. */
    val songs: List<Song>,
    val description: String = "",
    val coverFileName: String? = null,
) {
    val browseId: String get() = OfflinePlaylists.PREFIX + id
    val isLiked: Boolean get() = id == OfflinePlaylists.LIKED_ID
    val isRecap: Boolean get() = id.startsWith(OfflinePlaylists.RECAP_PREFIX)
    val isAutomatic: Boolean get() = id.startsWith(OfflinePlaylists.MIX_PREFIX)
    val isSmart: Boolean get() = id.startsWith(SmartPlaylists.ID_PREFIX)
    val isProtectedCollection: Boolean get() = isRecap || isAutomatic || isSmart
    /** Favorites are populated exclusively by the like action, not playlist insertion. */
    val allowsManualAdd: Boolean get() = !isLiked && !isProtectedCollection
}

/**
 * The store behind [OfflinePlaylist]: in memory as a [StateFlow], on disk as
 * one JSON document written off the main thread.
 *
 * Writes are conflated — ten likes in a row are ten state updates and at most
 * a couple of disk writes, each of the newest state — so nothing here ever
 * waits on the disk.
 */
object OfflinePlaylists {
    /**
     * Under `local:` like every other page whose tracks are on the device —
     * which keeps the download button off it — in a segment of its own.
     */
    const val PREFIX = "local:offline:"
    const val LIKED_ID = "liked"
    const val RECAP_PREFIX = "recap:"
    const val MIX_PREFIX = "mix:"
    const val BY_WAVEFOLD_PREFIX = MIX_PREFIX + "by-wavefold:"
    fun isByWavefoldPage(browseId: String?): Boolean = browseId?.startsWith(PREFIX + BY_WAVEFOLD_PREFIX) == true

    private val _automaticMixes = MutableStateFlow<List<OfflinePlaylist>>(emptyList())
    val automaticMixes = _automaticMixes.asStateFlow()

    fun publishMixes(mixes: List<OfflinePlaylist>) { _automaticMixes.value = mixes.filter { it.isAutomatic } }

    fun isAutomaticPage(browseId: String?): Boolean = browseId?.startsWith(PREFIX + MIX_PREFIX) == true

    fun isProtectedPage(browseId: String?): Boolean = isAutomaticPage(browseId) ||
        browseId?.startsWith(PREFIX + RECAP_PREFIX) == true || SmartPlaylists.isPage(browseId)

    private fun protectedId(id: String): Boolean = id.startsWith(RECAP_PREFIX) || id.startsWith(MIX_PREFIX) || id.startsWith(SmartPlaylists.ID_PREFIX)

    fun recapYear(browseId: String?): Int? =
        browseId?.takeIf { it.startsWith(PREFIX + RECAP_PREFIX) }
            ?.removePrefix(PREFIX + RECAP_PREFIX)?.toIntOrNull()

    private const val PREF_NAME = "wavefold_offline_playlists"
    private const val KEY_PLAYLISTS = "playlists_json"

    private lateinit var prefs: SharedPreferences
    private lateinit var appContext: Context
    private val lock = Any()
    private val io = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /** Set by [init] to the app's own wording for the built-in playlist. */
    private var likedTitle = "Liked songs"

    private val _playlists = MutableStateFlow(listOf(OfflinePlaylist(LIKED_ID, likedTitle, emptyList())))
    val playlists: StateFlow<List<OfflinePlaylist>> = _playlists.asStateFlow()

    private val _liked = MutableStateFlow<Set<String>>(emptySet())

    /** The [Song.localUri]s in [LIKED_ID], for a heart to be drawn without a scan. */
    val liked: StateFlow<Set<String>> = _liked.asStateFlow()

    fun init(context: Context, likedTitle: String) {
        if (this::prefs.isInitialized) return
        this.likedTitle = likedTitle
        SmartPlaylists.init(context)
        appContext = context.applicationContext
        prefs = app.wavefold.player.compat.WavefoldPreferences.open(appContext, PREF_NAME)
        publish(load())
        // Everything after what was just read, however soon it comes: a like
        // made before this collector is up is still the newest state when it is.
        val loaded = _playlists.value
        io.launch {
            LocalPlaylistCovers.sweep(appContext, LocalPlaylistCovers.OFFLINE, loaded.mapNotNull { it.coverFileName }.toSet())
            playlists.filter { it !== loaded }.conflate().collect { synchronized(lock) { persist(_playlists.value) } }
        }
    }

    fun isOfflinePlaylist(browseId: String?): Boolean = browseId?.startsWith(PREFIX) == true

    fun isLikedPage(browseId: String?): Boolean = browseId == PREFIX + LIKED_ID

    fun get(browseId: String?): OfflinePlaylist? {
        val id = browseId?.takeIf { it.startsWith(PREFIX) }?.removePrefix(PREFIX) ?: return null
        if (SmartPlaylists.isPage(browseId)) return null // Legacy rule data is backup-only.
        return (_playlists.value + _automaticMixes.value).firstOrNull { it.id == id }
    }

    fun isLiked(song: Song): Boolean = song.localUri?.let { it in _liked.value } == true

    /** Likes or unlikes a device file; returns whether it is liked now. */
    fun toggleLike(song: Song): Boolean {
        val key = song.localUri ?: return false
        var nowLiked = false
        mutate { list ->
            nowLiked = key !in _liked.value
            list.map { playlist ->
                if (!playlist.isLiked) return@map playlist
                val rest = playlist.songs.filterNot { it.localUri == key }
                playlist.copy(songs = if (nowLiked) listOf(song.stored()) + rest else rest)
            }
        }
        return nowLiked
    }

    private fun Song.playlistKey(): String = localUri ?: videoId

    /** A new, empty playlist — or one holding [songs], when it was made to take them. */
    fun create(title: String, songs: List<Song> = emptyList()): OfflinePlaylist {
        val playlist = OfflinePlaylist(
            id = "p" + java.util.UUID.randomUUID(),
            title = title.trim(),
            songs = songs.filter { it.playlistKey().isNotBlank() }.distinctBy { it.playlistKey() }.map { it.stored() },
        )
        mutate { it + playlist }
        return playlist
    }

    /** One saved immutable snapshot per year, even if the save is repeated. */
    fun saveRecap(year: Int, title: String, songs: List<Song>, coverFileName: String?): Boolean {
        val tracks = songs.filter { it.playlistKey().isNotBlank() }.distinctBy { it.playlistKey() }.map { it.stored() }
        if (tracks.isEmpty()) return false
        val id = RECAP_PREFIX + year
        mutate { list ->
            val existing = list.firstOrNull { it.id == id }
            if (existing != null) list else list + OfflinePlaylist(id, title, tracks, coverFileName = coverFileName)
        }
        return true
    }

    class AddResult(val added: Int, val alreadyThere: Int)

    /**
     * Adds [songs] to every playlist in [ids], each at most once per playlist.
     * [AddResult.added] counts the playlists that took at least one of them.
     */
    fun add(ids: Collection<String>, songs: List<Song>): AddResult {
        if (ids.isEmpty() || ids.all { it == LIKED_ID || protectedId(it) }) return AddResult(0, 0)
        val incoming = songs.filter { it.playlistKey().isNotBlank() }.distinctBy { it.playlistKey() }
        var added = 0
        var alreadyThere = 0
        mutate { list ->
            list.map { playlist ->
                if (playlist.id !in ids || !playlist.allowsManualAdd) return@map playlist
                val known = playlist.songs.mapTo(HashSet()) { it.playlistKey() }
                val fresh = incoming.filter { known.add(it.playlistKey()) }.map { it.stored() }
                if (fresh.isEmpty()) {
                    alreadyThere++
                    return@map playlist
                }
                added++
                playlist.copy(songs = playlist.songs + fresh)
            }
        }
        return AddResult(added, alreadyThere)
    }

    fun remove(browseId: String, song: Song) {
        val id = browseId.removePrefix(PREFIX)
        if (protectedId(id)) return
        val key = song.playlistKey()
        mutate { list ->
            list.map { if (it.id == id) it.copy(songs = it.songs.filterNot { s -> s.playlistKey() == key }) else it }
        }
    }

    /** Liked is the app's, not the user's: it can't be renamed or deleted. */
    fun rename(browseId: String, title: String) {
        val id = browseId.removePrefix(PREFIX)
        if (id == LIKED_ID || protectedId(id) || title.isBlank()) return
        mutate { list -> list.map { if (it.id == id) it.copy(title = title.trim()) else it } }
    }

    fun updateDetails(browseId: String, title: String, description: String, coverFileName: String?): Boolean {
        val id = browseId.removePrefix(PREFIX)
        if (id == LIKED_ID || protectedId(id) || title.isBlank()) return false
        var found = false
        mutate { list -> list.map {
            if (it.id != id) it else {
                found = true
                it.copy(title = title.trim(), description = description.trim(), coverFileName = LocalPlaylistCovers.safeFileName(coverFileName))
            }
        } }
        return found
    }

    internal fun artwork(playlist: OfflinePlaylist): String? = if (playlist.isLiked) {
        if (this::appContext.isInitialized) {
            "android.resource://${appContext.packageName}/${app.wavefold.player.R.drawable.wavefold_liked_cover}"
        } else null
    } else if (playlist.isAutomatic) {
        if (this::appContext.isInitialized) {
            val editorial = app.wavefold.player.data.stats.ByWavefoldMix.entries.firstOrNull { playlist.id == BY_WAVEFOLD_PREFIX + it.key }
            val cover = editorial?.coverResource() ?: if (playlist.id == MIX_PREFIX + "repeat") app.wavefold.player.R.drawable.wavefold_loop_mix_cover
                else app.wavefold.player.R.drawable.wavefold_replay_mix_cover
            "android.resource://${appContext.packageName}/$cover"
        } else null
    } else
        (if (this::appContext.isInitialized) LocalPlaylistCovers.url(appContext, LocalPlaylistCovers.OFFLINE, playlist.coverFileName) else null)
            ?: (if (playlist.isRecap && this::appContext.isInitialized)
                "android.resource://${appContext.packageName}/${app.wavefold.player.R.drawable.wavefold_recap_cover}" else null)
            ?: playlist.songs.firstNotNullOfOrNull { it.thumbnailUrl?.takeIf(String::isNotBlank) }

    fun delete(browseId: String) {
        val id = browseId.removePrefix(PREFIX)
        if (id == LIKED_ID || protectedId(id)) return
        mutate { list -> list.filterNot { it.id == id } }
    }

    private inline fun mutate(change: (List<OfflinePlaylist>) -> List<OfflinePlaylist>) {
        synchronized(lock) { publish(change(_playlists.value)) }
    }

    /** Sets the list and the liked set together, Liked pinned first. */
    private fun publish(list: List<OfflinePlaylist>) {
        val liked = list.firstOrNull { it.isLiked } ?: OfflinePlaylist(LIKED_ID, likedTitle, emptyList())
        val ordered = listOf(liked.copy(title = likedTitle)) + list.filterNot { it.isLiked }
        _playlists.value = ordered
        _liked.value = liked.songs.mapNotNullTo(HashSet()) { it.localUri }
    }

    /**
     * Only what playing and drawing a row needs. The queue fields a song picks
     * up on its way through the player are left behind: they describe where it
     * was played from last, not the file.
     */
    private fun Song.stored(): Song = Song(
        videoId = videoId,
        isExplicit = isExplicit,
        title = title,
        artist = artist,
        thumbnailUrl = thumbnailUrl,
        durationText = durationText,
        artistId = artistId,
        albumId = albumId,
        albumName = albumName,
        isVideo = isVideo,
        isPodcast = isPodcast,
        downloadFormat = downloadFormat,
        localUri = localUri,
        localPath = localPath,
        localDateAddedSeconds = localDateAddedSeconds,
        localDateModifiedSeconds = localDateModifiedSeconds,
        trackNumber = trackNumber,
        discNumber = discNumber,
        localAlbumPageId = localAlbumPageId,
        localReleaseDate = localReleaseDate,
        localAlbumArtist = localAlbumArtist,
        localFileArtist = localFileArtist,
        localReleaseType = localReleaseType,
        localDeclaredReleaseType = localDeclaredReleaseType,
        localCatalogueReleaseType = localCatalogueReleaseType,
        localReleaseTotalTracks = localReleaseTotalTracks,
        localReleaseTotalDiscs = localReleaseTotalDiscs,
    )

    private fun load(): List<OfflinePlaylist> {
        val raw = prefs.getString(KEY_PLAYLISTS, null) ?: return emptyList()
        return runCatching { decodePlaylists(raw) }.getOrElse {
            DebugLog.w("Wavefold", "Offline playlists unreadable: ${it.message}")
            emptyList()
        }
    }

    private fun decodePlaylists(raw: String, strict: Boolean = false): List<OfflinePlaylist> {
        val array = JSONArray(raw)
        val ids = HashSet<String>()
        return (0 until array.length()).map { i ->
            val obj = array.getJSONObject(i)
            val songs = obj.getJSONArray("songs")
            val id = obj.getString("id")
            val title = obj.optString("title")
            if (strict) {
                require(id.isNotBlank() && id.length <= 256 && ids.add(id) && !id.startsWith(MIX_PREFIX))
                require(title.length <= 4096 && obj.optString("description").length <= 65536)
                require(songs.length() <= 1_000_000)
                require(obj.isNull("coverFileName") || LocalPlaylistCovers.safeFileName(obj.optString("coverFileName")) != null)
            }
            OfflinePlaylist(id, title,
                description = obj.optString("description"),
                coverFileName = LocalPlaylistCovers.safeFileName(obj.optString("coverFileName")),
                songs = (0 until songs.length()).mapNotNull { j ->
                    val entry=songFrom(songs.getJSONObject(j))
                    if(strict) require(entry != null && entry.videoId.isNotBlank())
                    entry
                })
        }
    }

    private fun encodePlaylists(list: List<OfflinePlaylist>): String {
        val array = JSONArray()
        list.forEach { playlist ->
            val songs = JSONArray()
            playlist.songs.forEach { songs.put(it.toJson()) }
            array.put(JSONObject().put("id", playlist.id).put("title", playlist.title)
                .put("description", playlist.description).putOpt("coverFileName", playlist.coverFileName)
                .put("songs", songs))
        }
        return array.toString()
    }

    // Back up the live snapshot rather than the possibly queued disk write.
    internal fun exportBackupJson(): String = synchronized(lock) { encodePlaylists(_playlists.value) }
    internal fun validateBackupJson(raw: String): List<OfflinePlaylist> =
        decodePlaylists(raw, strict = true)

    internal fun restoreBackupPlaylists(list: List<OfflinePlaylist>): Boolean = synchronized(lock) {
        if (!this::prefs.isInitialized) return@synchronized false
        val raw = encodePlaylists(list)
        if (!prefs.edit().putString(KEY_PLAYLISTS, raw).commit()) return@synchronized false
        publish(list)
        true
    }

    private fun persist(list: List<OfflinePlaylist>) {
        runCatching { prefs.edit().putString(KEY_PLAYLISTS, encodePlaylists(list)).apply() }
            .onFailure { DebugLog.w("Wavefold", "Offline playlists not saved: ${it.message}") }
    }

    private fun Song.toJson(): JSONObject = JSONObject().apply {
        put("videoId", videoId)
        put("title", title)
        put("artist", artist)
        putOpt("thumbnailUrl", thumbnailUrl)
        putOpt("durationText", durationText)
        putOpt("artistId", artistId)
        putOpt("albumId", albumId)
        putOpt("localAlbumPageId", localAlbumPageId)
        putOpt("localReleaseDate", localReleaseDate)
        putOpt("localAlbumArtist", localAlbumArtist)
        putOpt("localFileArtist", localFileArtist)
        putOpt("localReleaseType", localReleaseType)
        putOpt("localDeclaredReleaseType", localDeclaredReleaseType)
        putOpt("localCatalogueReleaseType", localCatalogueReleaseType)
        putOpt("localReleaseTotalTracks", localReleaseTotalTracks)
        putOpt("localReleaseTotalDiscs", localReleaseTotalDiscs)
        putOpt("albumName", albumName)
        put("isVideo", isVideo)
        isExplicit?.let { put("isExplicit", it) }
        put("isPodcast", isPodcast)
        putOpt("downloadFormat", downloadFormat)
        putOpt("localUri", localUri)
        putOpt("localPath", localPath)
        localDateAddedSeconds?.let { put("added", it) }
        localDateModifiedSeconds?.let { put("modified", it) }
        trackNumber?.let { put("track", it) }
        discNumber?.let { put("disc", it) }
    }

    private fun songFrom(obj: JSONObject): Song? {
        fun JSONObject.text(key: String): String? = if (isNull(key)) null else optString(key).takeIf { it.isNotEmpty() }
        val uri = obj.text("localUri")
        val id = obj.text("videoId") ?: uri ?: return null
        return Song(
            videoId = id,
            title = obj.optString("title"),
            artist = obj.optString("artist"),
            thumbnailUrl = obj.text("thumbnailUrl"),
            durationText = obj.text("durationText"),
            artistId = obj.text("artistId"),
            albumId = obj.text("albumId"),
            localAlbumPageId = obj.text("localAlbumPageId"),
            localReleaseDate = obj.text("localReleaseDate"),
            localAlbumArtist = obj.text("localAlbumArtist"),
            localFileArtist = obj.text("localFileArtist"),
            localReleaseType = obj.text("localReleaseType"),
            localDeclaredReleaseType = obj.text("localDeclaredReleaseType"),
            localCatalogueReleaseType = obj.text("localCatalogueReleaseType"),
            localReleaseTotalTracks = obj.optInt("localReleaseTotalTracks").takeIf { it > 0 },
            localReleaseTotalDiscs = obj.optInt("localReleaseTotalDiscs").takeIf { it > 0 },
            albumName = obj.text("albumName"),
            isVideo = obj.optBoolean("isVideo"),
            isExplicit = if (obj.has("isExplicit") && !obj.isNull("isExplicit")) obj.optBoolean("isExplicit") else null,
            isPodcast = obj.optBoolean("isPodcast"),
            downloadFormat = obj.text("downloadFormat"),
            localUri = uri,
            localPath = obj.text("localPath"),
            localDateAddedSeconds = if (obj.has("added")) obj.getLong("added") else null,
            localDateModifiedSeconds = if (obj.has("modified")) obj.getLong("modified") else null,
            trackNumber = if (obj.has("track")) obj.getInt("track") else null,
            discNumber = obj.optInt("disc").takeIf { it > 0 },
        )
    }
}

/**
 * As the Playlists tab lists it and its page opens — the same [LocalGroup]
 * an album out of the folder is. Liked keeps its heart rather than borrowing
 * the sleeve of whatever was liked last.
 */
fun OfflinePlaylist.toGroup(): LocalGroup = LocalGroup(
    browseId = browseId,
    title = title,
    subtitle = "",
    thumbnailUrl = OfflinePlaylists.artwork(this),
    type = app.wavefold.player.data.model.BrowseType.PLAYLIST,
    songs = songs,
)
