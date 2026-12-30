package app.wavefold.player.data

import app.wavefold.player.data.model.Song
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.yield
import java.util.Locale

/** Advisory checks of the existing local index only. No file/network access or tag changes. */
internal object LocalLibraryAudit {
    enum class Kind { DUPLICATES, INCOMPLETE, FRAGMENTED }
    enum class Field { TITLE, FILENAME_TITLE, ARTIST, ALBUM, DURATION, TRACK_NUMBER, RELEASE_DATE }

    data class Finding(
        val title: String,
        val artist: String,
        val rows: List<Song>,
        val count: Int,
        val fields: Set<Field> = emptySet(),
    )

    data class Page(val total: Int, val findings: List<Finding>)
    data class Report(val scanned: Int, val pages: Map<Kind, Page>)

    const val PAGE_SIZE = 30
    private const val EXAMPLES = 6
    private const val SHARD_TARGET = 12_000

    /** Exact after conservative case/whitespace normalization; no version-word stripping,
     * punctuation removal or substring matching which could merge distinct recordings. */
    private fun normalized(tag: String?, placeholder: String? = null): String? =
        tag?.trim()?.lowercase(Locale.ROOT)?.takeIf {
            it.isNotEmpty() && it != "<unknown>" && it != placeholder
        }
    private fun duration(tag: String?): Int? {
        val parts = tag?.split(':') ?: return null
        if (parts.size !in 2..3) return null
        var seconds = 0L
        for ((i, part) in parts.withIndex()) {
            val n = part.toIntOrNull()?.takeIf { it >= 0 } ?: return null
            if (i > 0 && n > 59) return null
            seconds = seconds * 60 + n
        }
        return seconds.takeIf { it in 1..Int.MAX_VALUE.toLong() }?.toInt()
    }

    private data class DuplicateKey(
        val title: String, val artist: String, val album: String, val duration: Int,
        val albumArtist: String?, val date: String?, val type: String?,
        val track: Int?, val disc: Int?,
    )
    private fun duplicateKey(song: Song): DuplicateKey? {
        return DuplicateKey(
        title = normalized(song.title, "unknown title") ?: return null,
        artist = normalized(song.localFileArtist ?: song.artist, "unknown artist") ?: return null,
        album = normalized(song.albumName, "unknown album") ?: return null,
        duration = duration(song.durationText) ?: return null,
        albumArtist = normalized(song.localAlbumArtist, "unknown artist"),
        date = normalized(song.localReleaseDate), type = normalized(song.localReleaseType),
        track = song.trackNumber, disc = song.discNumber,
        )
    }

    private data class AlbumKey(
        val album: String, val artist: String, val date: String?, val type: String?,
    )
    private fun albumKey(song: Song): AlbumKey? {
        // Without separate local album IDs there is no evidence the release is split.
        if (song.localAlbumPageId.isNullOrBlank()) return null
        val album = normalized(song.albumName, "unknown album") ?: return null
        val artist = normalized(song.localAlbumArtist ?: song.localFileArtist ?: song.artist, "unknown artist") ?: return null
        return AlbumKey(album, artist, normalized(song.localReleaseDate), normalized(song.localReleaseType))
    }

    private fun fileIdentity(song: Song): String? = song.localPath?.takeIf { it.isNotBlank() }
        ?: song.localUri?.takeIf { it.isNotBlank() }

    private fun missing(song: Song): Set<Field> = buildSet {
        if (normalized(song.title, "unknown title") == null) add(Field.TITLE)
        else if (normalized(song.localFileArtist ?: song.artist, "unknown artist") == null && song.localPath?.substringAfterLast('/')?.substringBeforeLast('.')?.let { normalized(it) }
                ?.let { it == normalized(song.title, "unknown title") } == true) add(Field.FILENAME_TITLE)
        if (normalized(song.localFileArtist ?: song.artist, "unknown artist") == null) add(Field.ARTIST)
        if (normalized(song.albumName, "unknown album") == null) add(Field.ALBUM)
        if (duration(song.durationText) == null) add(Field.DURATION)
        if (song.localReleaseType == "ALBUM" || song.localReleaseType == "EP") {
            if ((song.trackNumber ?: 0) <= 0) add(Field.TRACK_NUMBER)
            // This is an advisory about absent values, not a claim a valid
            // release must have a date. Do not infer or write it.
            if (normalized(song.localReleaseDate) == null && normalized(song.albumName, "unknown album") != null)
                add(Field.RELEASE_DATE)
        }
    }

    /** Scans every indexed local row. Results retain a bounded, pageable sample,
     * not copies of all tracks. Stable hash shards keep the per-group map much
     * smaller than a catalogue-wide grouping; exact key equality resolves hash collisions. */
    suspend fun scan(songs: List<Song>, pageOffsets: Map<Kind, Int> = emptyMap()): Report {
        val coroutine = currentCoroutineContext()
        val incomplete = PageCollector(pageOffsets[Kind.INCOMPLETE] ?: 0)
        var scanned = 0
        for (i in songs.indices) {
            if (i and 511 == 0) { coroutine.ensureActive(); yield() }
            val song = songs[i]
            if (song.localUri == null) continue
            scanned++
            val fields = missing(song)
            if (fields.isNotEmpty()) incomplete.add {
                Finding(song.title, song.artist, listOf(song), 1, fields)
            }
        }
        val duplicate = scanGroups(
            songs = songs, offset = pageOffsets[Kind.DUPLICATES] ?: 0, key = ::duplicateKey,
            identity = ::fileIdentity,
        ) { rows, count -> Finding(rows.first().title, rows.first().artist, rows, count) }
        val fragments = scanGroups(
            songs = songs, offset = pageOffsets[Kind.FRAGMENTED] ?: 0, key = ::albumKey,
            identity = { it.localAlbumPageId },
        ) { rows, count ->
            val first = rows.first()
            Finding(first.albumName.orEmpty(), first.localAlbumArtist ?: first.artist, rows, count)
        }
        coroutine.ensureActive()
        return Report(scanned, mapOf(
            Kind.DUPLICATES to duplicate, Kind.INCOMPLETE to incomplete.page(), Kind.FRAGMENTED to fragments,
        ))
    }

    private class PageCollector(offset: Int) {
        private val start = offset.coerceAtLeast(0).toLong() * PAGE_SIZE
        private var total = 0
        private val rows = ArrayList<Finding>(PAGE_SIZE)
        fun add(finding: () -> Finding) {
            if (total.toLong() in start until (start + PAGE_SIZE)) rows.add(finding())
            total++
        }
        fun page() = Page(total, rows)
    }

    // Only the first row is kept for a singleton. A potential finding must
    // establish a different identity (file or album page) before it is emitted.
    private class Group(val first: Int) {
        var count = 1
        var examples: IntArray? = null
        var size = 0

        fun add(index: Int, songs: List<Song>, identity: (Song) -> String?) {
            val newId = identity(songs[index]) ?: return
            val different = newId != identity(songs[first])
            count++
            if (examples == null && different) {
                examples = IntArray(EXAMPLES).also { it[0] = first; it[1] = index }
                size = 2
            } else if (examples != null && size < EXAMPLES) {
                val entries = examples!!
                // Prefer examples from different files/pages when possible.
                if ((0 until size).none { identity(songs[entries[it]]) == newId }) {
                    entries[size++] = index
                }
            }
        }
    }

    private suspend fun <K : Any> scanGroups(
        songs: List<Song>,
        offset: Int,
        key: (Song) -> K?,
        identity: (Song) -> String?,
        toFinding: (List<Song>, Int) -> Finding,
    ): Page {
        val coroutine = currentCoroutineContext()
        val page = PageCollector(offset)
        // Shards share an intrusive integer index. At a million tracks the
        // transient indexing array is 4 MB; no million-key maps or UI lists.
        val shardCount = ((songs.size.toLong() + SHARD_TARGET - 1) / SHARD_TARGET).toInt().coerceIn(1, 1024)
        val heads = IntArray(shardCount) { -1 }
        val next = IntArray(songs.size)
        for (i in songs.indices.reversed()) {
            if (i and 511 == 0) { coroutine.ensureActive(); yield() }
            val song = songs[i]
            if (song.localUri == null || identity(song) == null) continue
            val k = key(song) ?: continue
            val h = k.hashCode()
            val shard = Math.floorMod(h xor (h ushr 16), shardCount)
            next[i] = heads[shard]
            heads[shard] = i
        }
        for (head in heads) {
            val groups = LinkedHashMap<K, Group>()
            var i = head
            var visited = 0
            while (i >= 0) {
                if (visited++ and 511 == 0) { coroutine.ensureActive(); yield() }
                val k = key(songs[i])!!
                val group = groups[k]
                if (group == null) groups[k] = Group(i) else group.add(i, songs, identity)
                i = next[i]
            }
            for (group in groups.values) {
                if (visited++ and 511 == 0) { coroutine.ensureActive(); yield() }
                val examples = group.examples ?: continue
                page.add { toFinding((0 until group.size).map { songs[examples[it]] }, group.count) }
            }
        }
        return page.page()
    }
}
