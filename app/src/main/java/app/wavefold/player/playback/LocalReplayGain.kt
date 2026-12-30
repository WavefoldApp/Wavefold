package app.wavefold.player.playback

import android.content.Context
import android.net.Uri
import android.os.ParcelFileDescriptor
import app.wavefold.player.data.ExplicitAudioTags
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Session-sized cache, not a whole-library scan. Only current/next tracks
 * are warmed, and reads never run on the application or playback thread.
 */
internal class LocalReplayGain(private val readGain: (Key) -> Int?) {
    constructor(context: Context) : this({ key -> readFile(context, key) })
    data class Key(val mediaId: String, val uri: String?, val modified: Long?)
    private data class Entry(val key: Key, val gainMb: Int?)
    private val recent = LinkedHashMap<String, Entry>(16, .75f, true)
    @Volatile private var published: Map<String, Entry> = emptyMap()
    private var requested = emptyList<Key>()
    private var job: Job? = null
    private val readerDispatcher = Dispatchers.IO.limitedParallelism(1)

    /** Called only by the audio callback. A snapshot read, no lock or disk access. */
    fun gainMb(mediaId: String): Int? = published[mediaId]?.gainMb

    /** Called on the service's main-thread scope. Cancel irrelevant work on queue changes. */
    fun warm(scope: CoroutineScope, candidates: List<Key>, enabled: Boolean) {
        // A media ID normally names one file, but two local renditions can
        // temporarily share it during replacement. The DSP lookup is by ID:
        // fail neutral until the conflicting file identity is resolved.
        val conflicts=if(enabled)candidates.groupBy { it.mediaId }
            .filterValues { it.distinct().size>1 }.keys else emptySet()
        val keys = if (enabled) candidates.filterNot { it.mediaId in conflicts }.distinctBy { it.mediaId }.take(2) else emptyList()
        val invalidated=conflicts.map { recent.remove(it) }.any { it!=null }
        if (keys == requested && !invalidated && (enabled || published.isEmpty())) return
        val previous=requested
        requested = keys
        job?.cancel()
        if (!enabled) {
            // Keep the bounded cache for re-enabling, but stop publishing gains.
            published = emptyMap()
            return
        }
        // IDs can be reused for another local rendition; invalidate it before
        // any async read, while retaining the outgoing deck's valid gain.
        for (key in keys) {
            if (recent[key.mediaId]?.key != key ||
                (key.modified==null && key !in previous)) recent.remove(key.mediaId)
        }
        published = recent.toMap()
        val missing = keys.filter { it.uri != null && recent[it.mediaId]?.key != it }
        if (missing.isEmpty()) return
        job = scope.launch {
            for (key in missing) {
                val gain = withContext(readerDispatcher) { readGain(key) }
                ensureActive()
                if (key !in requested) continue
                recent[key.mediaId] = Entry(key, gain)
                while (recent.size > 64) recent.remove(recent.keys.first())
                published = recent.toMap()
                onChanged?.invoke(key.mediaId)
            }
        }
    }

    var onChanged: ((String) -> Unit)? = null

    companion object {
        private fun readFile(context: Context, key: Key): Int? = runCatching {
        val uri = Uri.parse(key.uri ?: return@runCatching null)
        when (uri.scheme) {
            "file" -> uri.path?.let { File(it).inputStream().use { f -> ExplicitAudioTags.readReplayGain(f.channel) } }
            "content" -> context.contentResolver.openFileDescriptor(uri, "r")?.let { fd ->
                ParcelFileDescriptor.AutoCloseInputStream(fd).use { ExplicitAudioTags.readReplayGain(it.channel) }
            }
            else -> null
        }
        }.getOrNull()
    }
}
