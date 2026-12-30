package app.wavefold.player.playback

import android.content.Context
import android.net.Uri
import app.wavefold.player.data.model.Song
import app.wavefold.player.data.model.isUnresolvedSpotify
import app.wavefold.player.data.sources.SourceRegistry
import app.wavefold.player.download.Downloads
import java.io.File

/** Called on IO only. No catalogue requests or media decoding are needed for restoration. */
internal class QueueResumeAvailability(private val context: Context) {
    private val youtubeEnabled = SourceRegistry.youtubeEnabled
    private val enabledSources = SourceRegistry.enabledConfigs(SourceRegistry.configs.value)
        .mapTo(HashSet()) { it.id }
    private val savedDownloads = Downloads.saved.value
    private val uriAvailability = HashMap<String, Boolean>()
    /** Media providers and removable volumes may simply be unavailable until
     * the listener grants access again. Do not erase their dormant session. */
    var hasUnavailableLocalMedia: Boolean = false
        private set

    // Cheap catalogue permission check for a bounded canonical context. Do not
    // open every file in a large library just to recover the playing window.
    fun permitted(song: Song): Boolean {
        if (song.videoId.isBlank() || song.isUnresolvedSpotify || SharedRoomAudio.isId(song.videoId)) return false
        val local = localUri(song)
        if (local != null) return isDeviceUri(local)
        val source = SourceRegistry.parseTrackKey(song.videoId)
        return if (source != null) source.first in enabledSources else youtubeEnabled
    }

    fun available(song: Song): Boolean {
        if (!permitted(song)) return false
        val local = localUri(song) ?: return true
        val readable=uriAvailability.getOrPut(local) {
            runCatching {
                val uri = Uri.parse(local)
                when (uri.scheme) {
                    "content" -> context.contentResolver.openFileDescriptor(uri, "r")?.use { true } ?: false
                    "file" -> uri.path?.let { File(it).isFile && File(it).canRead() } ?: false
                    else -> false
                }
            }.getOrDefault(false)
        }
        if(!readable)hasUnavailableLocalMedia=true
        return readable
    }

    private fun localUri(song: Song): String? =
        song.localUri ?: song.videoId.takeIf(::isDeviceUri) ?: savedDownloads[song.videoId]

    private fun isDeviceUri(value: String): Boolean = value.startsWith("content://") || value.startsWith("file://")
}
