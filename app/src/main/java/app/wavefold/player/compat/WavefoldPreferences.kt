package app.wavefold.player.compat

import android.content.Context
import android.content.SharedPreferences

/**
 * The application's identifier does not change. Move only ordinary preferences
 * to new names, without overwriting existing destination values or deleting a
 * rollback copy. EncryptedSharedPreferences binds its ciphertext to its
 * filename; those older storage identities are intentionally preserved.
 */
internal object WavefoldPreferences {
    private const val MIGRATED = "__wavefold_identity_migrated_v1"
    private val ordinary = setOf(
        "settings", "offline_playlists", "local_playlists", "bounded_context",
        "last_played", "original_versions", "playlist_sync", "scrobble_outbox",
        "usb_volume", "widget", "drive_backup", "party_queue_stash", "listen_together",
    )

    const val AUTH_STORE = "bitchord_auth"
    const val AUTH_FALLBACK = "bitchord_auth_plain"
    const val SOURCE_STORE = "bitchord_sources"
    const val SOURCE_FALLBACK = "bitchord_sources_plain"
    const val RETIRED_PARTY_SECRET_STORE = "bitchord_party_secret"

    @Synchronized fun open(context: Context, name: String): SharedPreferences {
        val suffix = name.removePrefix("wavefold_")
        require(name == "wavefold_$suffix" && suffix in ordinary)
        return migrate(context, "bitchord_$suffix", name)
    }

    @Synchronized internal fun migrate(context: Context, oldName: String, newName: String): SharedPreferences {
        val app = context.applicationContext
        val destination = app.getSharedPreferences(newName, Context.MODE_PRIVATE)
        if (destination.getBoolean(MIGRATED, false)) return destination
        val previous = app.getSharedPreferences(oldName, Context.MODE_PRIVATE)
        val existing = destination.all
        val edit = destination.edit()
        for ((key, value) in previous.all) {
            if (key == MIGRATED || key in existing) continue
            when (value) {
                is String -> edit.putString(key, value)
                is Boolean -> edit.putBoolean(key, value)
                is Int -> edit.putInt(key, value)
                is Long -> edit.putLong(key, value)
                is Float -> edit.putFloat(key, value)
                is Set<*> -> {
                    if (value.all { it is String }) edit.putStringSet(key, value.filterIsInstance<String>().toSet())
                }
            }
        }
        return if (edit.putBoolean(MIGRATED, true).commit()) destination else previous
    }
}
