package app.wavefold.player.data

import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** Only artwork changes. Built-in collection identities, membership and files remain untouched. */
internal object BuiltinCollectionArtwork {
    const val SCOPE = "builtin"
    const val LOCAL = "local:all"
    const val LIKED = "local:offline:liked"
    private val allowed = setOf(LOCAL, LIKED)
    private val state = MutableStateFlow<Map<String, String>>(emptyMap())
    val covers = state.asStateFlow()
    private val io = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    fun supports(id: String?) = id in allowed
    fun filename(id: String?) = id?.let(state.value::get)
    fun url(context: Context, id: String?) = LocalPlaylistCovers.url(context, SCOPE, filename(id))

    fun init(context: Context) {
        val app = context.applicationContext
        val prefs = app.getSharedPreferences("wavefold_builtin_artwork", Context.MODE_PRIVATE)
        state.value = allowed.mapNotNull { id ->
            LocalPlaylistCovers.safeFileName(prefs.getString(id, null))
                ?.takeIf { LocalPlaylistCovers.url(app, SCOPE, it) != null }
                ?.let { id to it }
        }.toMap()
        io.launch { LocalPlaylistCovers.sweep(app, SCOPE, state.value.values.toSet()) }
    }

    @Synchronized
    fun set(context: Context, id: String, filename: String?): Boolean {
        if (!supports(id)) return false
        if (filename != null && LocalPlaylistCovers.url(context, SCOPE, filename) == null) return false
        val prefs = context.applicationContext.getSharedPreferences("wavefold_builtin_artwork", Context.MODE_PRIVATE)
        prefs.edit().apply {
            if (filename == null) remove(id) else putString(id, filename)
        }.apply()
        state.value = if (filename == null) state.value - id else state.value + (id to filename)
        // Let the next startup sweep only stale unreferenced files. A process
        // death before the preference finishes writing must not lose the previous cover.
        return true
    }
}
