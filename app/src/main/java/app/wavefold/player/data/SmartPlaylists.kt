package app.wavefold.player.data

import android.content.Context
import android.content.SharedPreferences
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

internal data class SmartPlaylistDefinition(
    val id: String,
    val title: String,
    val rules: SmartPlaylistRules,
) {
    val browseId: String get() = OfflinePlaylists.PREFIX + id
}

/** Legacy backup reader/writer. Rule execution and editing were retired. */
internal object SmartPlaylists {
    const val ID_PREFIX = "smart:"
    private const val PREF_NAME = "wavefold_smart_playlists"
    private const val KEY = "definitions_json"
    private const val MAX_PLAYLISTS = 100
    private const val MAX_JSON_CHARS = 150_000
    private var prefs: SharedPreferences? = null
    private val lock = Any()

    private var definitions: List<SmartPlaylistDefinition> = emptyList()

    fun isPage(browseId: String?): Boolean = browseId?.startsWith(OfflinePlaylists.PREFIX + ID_PREFIX) == true

    fun init(context: Context) {
        synchronized(lock) {
            if (prefs != null) return
            val storage = context.applicationContext.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            prefs = storage
            val stored = storage.getString(KEY, null)
            if (stored != null) decode(stored)?.let { definitions = it }
        }
    }

    internal fun exportBackupJson(): String = synchronized(lock) { encode(definitions) }

    internal fun validateBackupJson(raw: String): Boolean = decode(raw) != null

    internal fun restoreBackupJson(context: Context, raw: String): Boolean {
        val entries = decode(raw) ?: return false
        init(context)
        return synchronized(lock) {
            // Backup restore runs on IO; commit and publish only after persistence.
            val written = runCatching { prefs?.edit()?.putString(KEY, encode(entries))?.commit() == true }.getOrDefault(false)
            if (written) definitions = entries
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

}
