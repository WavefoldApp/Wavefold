package app.wavefold.player.data

import android.content.Context
import android.content.SharedPreferences
import app.wavefold.player.data.model.Song
import app.wavefold.player.data.stats.ListeningStats
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.util.BitSet
import java.util.UUID
import java.util.concurrent.atomic.AtomicLong

internal data class SmartPlaylistDefinition(
    val id: String,
    val title: String,
    val rules: SmartPlaylistRules,
) {
    val browseId: String get() = OfflinePlaylists.PREFIX + id
}

/** Saves rules only. Every generated listing is derived from current local files. */
internal object SmartPlaylists {
    const val ID_PREFIX = "smart:"
    private const val PREF_NAME = "wavefold_smart_playlists"
    private const val KEY = "definitions_json"
    private const val MAX_PLAYLISTS = 100
    private const val MAX_JSON_CHARS = 150_000
    private var prefs: SharedPreferences? = null
    private val lock = Any()

    private val _definitions = MutableStateFlow<List<SmartPlaylistDefinition>>(emptyList())
    val definitions = _definitions.asStateFlow()
    private val _collections = MutableStateFlow<List<OfflinePlaylist>>(emptyList())
    val collections = _collections.asStateFlow()
    private val evaluationGeneration = AtomicLong()
    private val _progress = MutableStateFlow<Int?>(null)
    /** Percent of indexed files checked, null when no evaluation is active. */
    val progress = _progress.asStateFlow()

    fun isPage(browseId: String?): Boolean = browseId?.startsWith(OfflinePlaylists.PREFIX + ID_PREFIX) == true

    fun init(context: Context) {
        synchronized(lock) {
            if (prefs != null) return
            val storage = context.applicationContext.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            prefs = storage
            val stored = storage.getString(KEY, null)
            if (stored != null) decode(stored)?.let(::publishDefinitions)
        }
    }

    fun definition(browseId: String?): SmartPlaylistDefinition? =
        _definitions.value.firstOrNull { it.browseId == browseId }

    fun get(browseId: String?): OfflinePlaylist? =
        _collections.value.firstOrNull { it.browseId == browseId }

    fun save(browseId: String?, title: String, rules: SmartPlaylistRules): SmartPlaylistDefinition? =
        synchronized(lock) {
            val name = title.trim()
            if (prefs == null || name.isBlank() || name.length > 120 || !rules.isValid()) return@synchronized null
            val current = definition(browseId)
            if (browseId != null && current == null) return@synchronized null
            if (current == null && _definitions.value.size >= MAX_PLAYLISTS) return@synchronized null
            val entry = SmartPlaylistDefinition(
                current?.id ?: ID_PREFIX + UUID.randomUUID().toString(),
                name, rules.copy(artist = rules.artist.trim(), genre = rules.genre.trim()),
            )
            val updated = if (current == null) _definitions.value + entry
                else _definitions.value.map { if (it.id == current.id) entry else it }
            if (!persist(updated)) return@synchronized null
            publishDefinitions(updated)
            entry
        }

    fun delete(browseId: String): Boolean = synchronized(lock) {
        if (definition(browseId) == null) return@synchronized false
        val updated = _definitions.value.filterNot { it.browseId == browseId }
        if (!persist(updated)) return@synchronized false
        publishDefinitions(updated)
        true
    }

    private fun placeholder(entry: SmartPlaylistDefinition, songs: List<Song> = emptyList()) =
        OfflinePlaylist(id = entry.id, title = entry.title, songs = songs)

    private fun publishDefinitions(definitions: List<SmartPlaylistDefinition>) {
        evaluationGeneration.incrementAndGet()
        _progress.value = null
        val oldRules = _definitions.value.associateBy { it.id }
        val oldCollections = _collections.value.associateBy { it.id }
        _collections.value = definitions.map { entry ->
            val retained = oldCollections[entry.id]?.songs.takeIf { oldRules[entry.id]?.rules == entry.rules }
            placeholder(entry, retained.orEmpty())
        }
        _definitions.value = definitions
    }

    private fun persist(definitions: List<SmartPlaylistDefinition>): Boolean =
        runCatching { prefs?.edit()?.putString(KEY, encode(definitions))?.apply() ?: error("Not initialized") }.isSuccess

    internal fun exportBackupJson(): String = encode(_definitions.value)

    internal fun validateBackupJson(raw: String): Boolean = decode(raw) != null

    internal fun restoreBackupJson(context: Context, raw: String): Boolean {
        val entries = decode(raw) ?: return false
        init(context)
        return synchronized(lock) {
            // Backup restore runs on IO; commit and publish only after persistence.
            val written = runCatching { prefs?.edit()?.putString(KEY, encode(entries))?.commit() == true }.getOrDefault(false)
            if (written) publishDefinitions(entries)
            written
        }
    }

    private fun encode(entries: List<SmartPlaylistDefinition>): String = JSONArray().apply {
        entries.forEach { entry ->
            put(JSONObject().apply {
                put("id", entry.id)
                put("title", entry.title)
                put("artist", entry.rules.artist)
                put("genre", entry.rules.genre)
                put("yearStart", entry.rules.yearStart ?: JSONObject.NULL)
                put("yearEnd", entry.rules.yearEnd ?: JSONObject.NULL)
                put("quality", entry.rules.quality?.name ?: JSONObject.NULL)
                put("minPlays", entry.rules.minPlays ?: JSONObject.NULL)
                put("maxPlays", entry.rules.maxPlays ?: JSONObject.NULL)
                put("frequencyWindow", entry.rules.frequencyWindow.name)
            })
        }
    }.toString()

    private fun decode(raw: String): List<SmartPlaylistDefinition>? {
        if (raw.length > MAX_JSON_CHARS) return null
        return runCatching {
            val array = JSONArray(raw)
            require(array.length() <= MAX_PLAYLISTS)
            val ids = HashSet<String>()
            List(array.length()) { index ->
                val obj = array.getJSONObject(index)
                val id = obj.getString("id")
                val title = obj.getString("title").trim()
                require(id.startsWith(ID_PREFIX) && runCatching { UUID.fromString(id.removePrefix(ID_PREFIX)).toString() == id.removePrefix(ID_PREFIX) }.getOrDefault(false))
                require(ids.add(id) && title.isNotBlank() && title.length <= 120)
                val rules = SmartPlaylistRules(
                    artist = obj.optString("artist", ""),
                    genre = obj.optString("genre", ""),
                    yearStart = obj.takeUnless { it.isNull("yearStart") }?.getInt("yearStart"),
                    yearEnd = obj.takeUnless { it.isNull("yearEnd") }?.getInt("yearEnd"),
                    quality = obj.takeUnless { it.isNull("quality") }?.getString("quality")?.let(SmartQuality::valueOf),
                    minPlays = obj.takeUnless { it.isNull("minPlays") }?.getLong("minPlays"),
                    maxPlays = obj.takeUnless { it.isNull("maxPlays") }?.getLong("maxPlays"),
                    frequencyWindow = SmartFrequencyWindow.valueOf(obj.optString("frequencyWindow", SmartFrequencyWindow.ALL.name)),
                )
                require(rules.isValid())
                SmartPlaylistDefinition(id, title, rules)
            }
        }.getOrNull()
    }

    /** A folder transition must not leave playable rows from its old scope. */
    fun clearListings() = synchronized(lock) {
        evaluationGeneration.incrementAndGet()
        _progress.value = null
        _collections.value = _definitions.value.map { placeholder(it) }
    }

    /**
     * One pass over the indexed library for every rule. Skip file metadata for
     * songs rejected by cheap filters; read each remaining file at most once.
     * No audio decoding, network, polling, or writes to the media files.
     */
    suspend fun evaluate(context: Context, definitions: List<SmartPlaylistDefinition>, library: List<Song>) {
        if (definitions.isEmpty()) return
        val generation = evaluationGeneration.incrementAndGet()
        _progress.value = 0
        try {
            val generated = withContext(Dispatchers.Default) {
                val scores = if (definitions.any { it.rules.needsFrequency }) {
                    ListeningStats.localHomeScores(library.mapTo(HashSet()) { it.videoId })
                        .associate { it.id to SmartListenCounts(it.totalPlays, it.monthPlays, it.recentPlays) }
                } else emptyMap()
                val noPlays = SmartListenCounts()
                val compiled = definitions.map { SmartPlaylistMatcher.compile(it.rules) }
                val needsArtist = compiled.any { it.needsArtist }
                val matches = List(definitions.size) { BitSet() }
                val seen = HashSet<String>()
                data class Candidate(val index: Int, val song: Song, val year: Int?, val possible: List<Int>)
                for (start in library.indices step 256) {
                    currentCoroutineContext().ensureActive()
                    val end = minOf(start + 256, library.size)
                    val candidates = (start until end).mapNotNull { index ->
                        val song = library[index]
                        val uri = song.localUri ?: return@mapNotNull null
                        if (!seen.add(uri) || song.isPodcast) return@mapNotNull null
                        val year = SmartPlaylistMatcher.yearOf(song.localReleaseDate)
                        val byline = if (needsArtist) SmartPlaylistMatcher.normalize(
                            if (song.artists.isEmpty()) song.artist else song.artist + " " + song.artists.joinToString(" ") { it.name }
                        ) else ""
                        val counts = scores[song.videoId] ?: noPlays
                        val possible = compiled.indices.filter { compiled[it].mayMatch(byline, year, counts) }
                        if (possible.isEmpty()) null else Candidate(index, song, year, possible)
                    }
                    // A bounded batch preserves the source order while letting
                    // the metadata index commit at most once per small group.
                    val needsProbe = candidates.filter { item -> item.possible.any { compiled[it].requiresMetadata(item.year) } }
                    val metadataByUri = HashMap<String?, SmartTrackMetadata>()
                    if (needsProbe.isNotEmpty()) SmartTrackMetadataRepository.forEachMetadata(context, needsProbe.map { it.song }) { song, meta ->
                        metadataByUri[song.localUri] = meta
                    }
                    for (candidate in candidates) {
                        val metadata = metadataByUri[candidate.song.localUri]
                        val genre = metadata?.genre?.let(SmartPlaylistMatcher::normalize)
                        candidate.possible.forEach { i ->
                            if (compiled[i].matchesMetadata(candidate.year, metadata?.year, genre, metadata?.quality)) {
                                matches[i].set(candidate.index)
                            }
                        }
                    }
                    val percent = ((end.toLong() * 100) / library.size).toInt()
                    if (evaluationGeneration.get() == generation && percent != _progress.value) _progress.value = percent
                }
                definitions.mapIndexed { i, entry -> placeholder(entry, SmartSelection(library, matches[i])) }
            }
            synchronized(lock) {
                // Never put a stale evaluation back after rules were edited/deleted.
                if (evaluationGeneration.get() == generation && _definitions.value == definitions) _collections.value = generated
            }
        } finally {
            if (evaluationGeneration.get() == generation) _progress.value = null
        }
    }
}
