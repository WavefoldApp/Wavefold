package app.wavefold.player.data.spotify

import android.content.Context
import android.content.SharedPreferences
import app.wavefold.player.data.model.Song
import app.wavefold.player.data.LocalPlaylistCovers
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject

data class LocalPlaylist(
    val id: String,
    val title: String,
    val songs: List<Song>,
    val description: String = "",
    val coverFileName: String? = null,
) {
    val browseId: String get() = "local:playlist:$id"
}

object LocalPlaylistStore {
    private const val PREF_NAME = "wavefold_local_playlists"
    private const val KEY_PLAYLISTS = "playlists_json"

    private lateinit var prefs: SharedPreferences
    private lateinit var appContext: Context
    private val io = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _playlists = MutableStateFlow<List<LocalPlaylist>>(emptyList())
    val playlists = _playlists.asStateFlow()

    fun init(context: Context) {
        appContext = context.applicationContext
        prefs = app.wavefold.player.compat.WavefoldPreferences.open(appContext, PREF_NAME)
        load()
        val keep = _playlists.value.mapNotNull { it.coverFileName }.toSet()
        io.launch { LocalPlaylistCovers.sweep(appContext, LocalPlaylistCovers.IMPORTED, keep) }
    }

    private fun load() {
        if (!this::prefs.isInitialized) return
        val raw = prefs.getString(KEY_PLAYLISTS, null) ?: return
        runCatching { _playlists.value = decodePlaylists(raw) }
    }

    private fun decodePlaylists(raw: String, strict: Boolean = false): List<LocalPlaylist> {
        val ids = HashSet<String>()
            val list = mutableListOf<LocalPlaylist>()
            val jsonArray = JSONArray(raw)
            for (i in 0 until jsonArray.length()) {
                val obj = jsonArray.getJSONObject(i)
                val id = obj.getString("id")
                require(id.isNotBlank() && (!strict || ids.add(id)) && id.length <= 256)
                val title = obj.getString("title")
                val songsArray = obj.getJSONArray("songs")
                if (strict) require(songsArray.length() <= 1_000_000 && title.length <= 4096 && obj.optString("description").length <= 65536 && (obj.isNull("coverFileName") || LocalPlaylistCovers.safeFileName(obj.optString("coverFileName")) != null))
                val songs = mutableListOf<Song>()
                for (j in 0 until songsArray.length()) {
                    val sObj = songsArray.getJSONObject(j)
                    val song = Song(
                        videoId = sObj.optString("videoId", ""),
                        title = sObj.optString("title", ""),
                        artist = sObj.optString("artist", ""),
                        thumbnailUrl = sObj.optString("thumbnailUrl", null).takeIf { !it.isNullOrBlank() && it != "null" },
                        durationText = sObj.optString("durationText", null).takeIf { !it.isNullOrBlank() && it != "null" },
                        artistId = sObj.optString("artistId", null).takeIf { !it.isNullOrBlank() && it != "null" },
                        albumId = sObj.optString("albumId", null).takeIf { !it.isNullOrBlank() && it != "null" },
                        albumName = sObj.optString("albumName", null).takeIf { !it.isNullOrBlank() && it != "null" },
                        isVideo = sObj.optBoolean("isVideo", false),
                        isExplicit = if (sObj.has("isExplicit") && !sObj.isNull("isExplicit")) sObj.optBoolean("isExplicit") else null,
                    )
                    if (strict) require(song.videoId.isNotBlank())
                    songs.add(song)
                }
                list.add(LocalPlaylist(
                    id, title, songs,
                    description = obj.optString("description"),
                    coverFileName = LocalPlaylistCovers.safeFileName(obj.optString("coverFileName")),
                ))
            }
        return list
    }

    fun savePlaylist(title: String, songs: List<Song>): LocalPlaylist {
        val id = "sp_local_" + System.currentTimeMillis()
        val playlist = LocalPlaylist(id = id, title = title, songs = songs)
        val updated = listOf(playlist) + _playlists.value.filterNot { it.id == id }
        _playlists.value = updated
        persist(updated)
        return playlist
    }

    fun deletePlaylist(id: String) {
        val updated = _playlists.value.filterNot { it.id == id || it.browseId == id || it.id == id.removePrefix("local:playlist:") }
        _playlists.value = updated
        persist(updated)
    }

    fun renamePlaylist(id: String, newTitle: String) {
        val cleanId = id.removePrefix("local:playlist:").removePrefix("VL")
        val updated = _playlists.value.map {
            if (it.id == cleanId || it.id == id || it.browseId == id) {
                it.copy(title = newTitle)
            } else it
        }
        _playlists.value = updated
        persist(updated)
    }

    fun updateDetails(browseId: String, title: String, description: String, coverFileName: String?): Boolean {
        val current = getPlaylist(browseId) ?: return false
        if (title.isBlank()) return false
        val updated = _playlists.value.map {
            if (it.id != current.id) it else it.copy(
                title = title.trim(), description = description.trim(),
                coverFileName = LocalPlaylistCovers.safeFileName(coverFileName),
            )
        }
        _playlists.value = updated
        persist(updated)
        return true
    }

    internal fun artwork(playlist: LocalPlaylist): String? =
        (if (this::appContext.isInitialized) LocalPlaylistCovers.url(appContext, LocalPlaylistCovers.IMPORTED, playlist.coverFileName) else null)
            ?: playlist.songs.firstNotNullOfOrNull { it.thumbnailUrl?.takeIf(String::isNotBlank) }

    /**
     * Takes one row of [song] out of the playlist at [browseId]. The first
     * copy, when the playlist holds it twice: rows here carry no per-row id
     * to say which copy was picked, and they play the same either way.
     */
    fun removeSong(browseId: String, song: Song) {
        val updated = _playlists.value.map { playlist ->
            if (playlist.browseId != browseId) return@map playlist
            val index = playlist.songs.indexOfFirst { it.videoId == song.videoId }
            if (index < 0) playlist else playlist.copy(songs = playlist.songs.filterIndexed { i, _ -> i != index })
        }
        _playlists.value = updated
        persist(updated)
    }

    /** Puts [song] at the end of the playlist at [browseId], unless it is there already. */
    fun addSong(browseId: String, song: Song) {
        val target = getPlaylist(browseId)?.id ?: return
        val updated = _playlists.value.map { playlist ->
            if (playlist.id != target || playlist.songs.any { it.videoId == song.videoId }) {
                playlist
            } else {
                playlist.copy(songs = playlist.songs + song)
            }
        }
        _playlists.value = updated
        persist(updated)
    }

    fun getPlaylist(id: String): LocalPlaylist? {
        val cleanId = id.removePrefix("local:playlist:").removePrefix("VL")
        return _playlists.value.firstOrNull { it.id == cleanId || it.id == id || it.browseId == id }
    }

    internal fun exportBackupJson(): String = encodePlaylists(_playlists.value)
    internal fun validateBackupJson(raw: String): List<LocalPlaylist> = decodePlaylists(raw, strict = true)
    internal fun restoreBackupPlaylists(list: List<LocalPlaylist>): Boolean {
        if (!this::prefs.isInitialized) return false
        if (!prefs.edit().putString(KEY_PLAYLISTS, encodePlaylists(list)).commit()) return false
        _playlists.value = list
        return true
    }

    private fun encodePlaylists(list: List<LocalPlaylist>): String {
            val jsonArray = JSONArray()
            for (playlist in list) {
                val pObj = JSONObject()
                pObj.put("id", playlist.id)
                pObj.put("title", playlist.title)
                pObj.put("description", playlist.description)
                pObj.putOpt("coverFileName", playlist.coverFileName)
                val songsArray = JSONArray()
                for (song in playlist.songs) {
                    val sObj = JSONObject()
                    sObj.put("videoId", song.videoId)
                    sObj.put("title", song.title)
                    sObj.put("artist", song.artist)
                    sObj.put("thumbnailUrl", song.thumbnailUrl)
                    sObj.put("durationText", song.durationText)
                    sObj.put("artistId", song.artistId)
                    sObj.put("albumId", song.albumId)
                    sObj.put("albumName", song.albumName)
                    sObj.put("isVideo", song.isVideo)
                    song.isExplicit?.let { sObj.put("isExplicit", it) }
                    songsArray.put(sObj)
                }
                pObj.put("songs", songsArray)
                jsonArray.put(pObj)
            }
        return jsonArray.toString()
    }

    private fun persist(list: List<LocalPlaylist>) {
        if (!this::prefs.isInitialized) return
        runCatching { prefs.edit().putString(KEY_PLAYLISTS, encodePlaylists(list)).apply() }
    }
}
