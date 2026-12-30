package app.wavefold.player.data

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import app.wavefold.player.data.model.Song
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/** Reads only explicitly selected local examples; no network, mutations or permission escalation. */
internal object LocalAuditFileReader {
    private val comparisonDispatcher = Dispatchers.IO.limitedParallelism(1)
    suspend fun compare(context: Context, examples: List<Song>): List<LocalFileComparison.Result> =
        withContext(comparisonDispatcher) {
            LocalFileComparison.compare(examples,
                open = { song ->
                    val uri = localUri(song)
                    if (uri == null) null else context.contentResolver.openInputStream(uri)
                },
                stamp = { song ->
                    val path = (song.localPath ?: localUri(song)?.takeIf { it.scheme == "file" }?.path)?.let(::File)
                    when {
                        path != null && path.isFile && path.canRead() ->
                            LocalFileComparison.Stamp(path.length(), path.lastModified())
                        else -> localUri(song)?.let { uri ->
                            if (uri.scheme == "file") null
                            else try {
                                context.contentResolver.query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)?.use { cursor ->
                                    if (cursor.moveToFirst() && !cursor.isNull(0))
                                        LocalFileComparison.Stamp(cursor.getLong(0).takeIf { it >= 0L }, null)
                                    else null
                                }
                            } catch (_: Exception) { null }
                        }
                    }
                })
        }

    private fun localUri(song: Song): Uri? = song.localUri?.let(Uri::parse)?.takeIf {
        it.scheme == "file" || it.scheme == "content"
    }
}
