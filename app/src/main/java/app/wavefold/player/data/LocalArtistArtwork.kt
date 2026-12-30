package app.wavefold.player.data

import android.content.Context
import android.content.SharedPreferences
import android.net.Uri
import java.io.IOException

/** Private, reversible local artist portraits. Never rewrites music metadata or covers. */
internal object LocalArtistArtwork {
    private const val PREFS = "wavefold_artist_portraits_v1"
    private const val SCOPE = "local-artists"
    fun preferences(context: Context): SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    fun key(browseId: String?): String? = LocalGroups.artistArtworkKey(browseId)

    fun url(context: Context, browseId: String?): String? {
        val key = key(browseId) ?: return null
        return LocalPlaylistCovers.url(context,SCOPE,preferences(context).getString(key,null))
    }

    /** Copy and validate first; if anything fails, the old photo remains. */
    @Synchronized
    @Throws(IOException::class, SecurityException::class)
    fun save(context: Context, browseId: String, uri: Uri) {
        val key = key(browseId) ?: throw IOException("Not a local artist")
        val prefs = preferences(context)
        val previous = prefs.getString(key,null)
        val owned = LocalPlaylistCovers.copy(context,SCOPE,uri)
        if (!prefs.edit().putString(key,owned).commit()) {
            prefs.edit().apply { if (previous == null) remove(key) else putString(key,previous) }.commit()
            LocalPlaylistCovers.discard(context,SCOPE,owned)
            throw IOException("Could not save artist photo")
        }
        previous?.let { LocalPlaylistCovers.discard(context,SCOPE,it) }
    }

    @Synchronized
    @Throws(IOException::class)
    fun remove(context: Context, browseId: String) {
        val key = key(browseId) ?: return
        val prefs = preferences(context)
        val previous = prefs.getString(key,null) ?: return
        if (!prefs.edit().remove(key).commit()) {
            prefs.edit().putString(key,previous).commit()
            throw IOException("Could not remove artist photo")
        }
        LocalPlaylistCovers.discard(context,SCOPE,previous)
    }
}
