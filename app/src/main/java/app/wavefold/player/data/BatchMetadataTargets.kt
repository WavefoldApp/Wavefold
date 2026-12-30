package app.wavefold.player.data

import app.wavefold.player.data.model.Song
import java.util.Locale

/** Immutable selection index for local batch edits. Identity is a known file path or URI,
 * never a playlist occurrence, display title, or remote catalogue id. */
internal object BatchMetadataTargets {
    enum class Mode { TRACKS, ALBUMS, EPS, SINGLES }

    data class Release(
        val key: String,
        val title: String,
        val artist: String,
        val cover: String?,
        val kind: LocalReleaseKind,
        val tracks: List<Song>,
    )

    data class Releases(
        val albums: List<Release>,
        val eps: List<Release>,
        val singles: List<Release>,
    ) {
        fun releases(mode: Mode): List<Release> = when (mode) {
            Mode.ALBUMS -> albums
            Mode.EPS -> eps
            Mode.SINGLES -> singles
            Mode.TRACKS -> emptyList()
        }
    }

    data class Index(val tracks: List<Song>, val grouped: Releases) {
        val albums get() = grouped.albums
        val eps get() = grouped.eps
        val singles get() = grouped.singles
    }

    fun uri(song: Song): String? = song.localUri?.takeIf {
        it.startsWith("content://") || it.startsWith("file://")
    }

    /** A scanner-supplied absolute path also deduplicates file:// and
     * MediaStore aliases of the same known file. Never guess from the title. */
    fun identity(song: Song): String? {
        val local = uri(song) ?: return null
        val path = song.localPath?.takeIf { it.startsWith('/') && !it.contains('\u0000') }
        return path?.let { "path:$it" } ?: "uri:$local"
    }

    fun eligible(songs: Iterable<Song>, checkpoint: () -> Unit = {}): List<Song> {
        val unique = LinkedHashMap<String, Song>()
        val seenUris = HashSet<String>()
        songs.forEachIndexed { i, song ->
            if (i % 256 == 0) checkpoint()
            val local = uri(song) ?: return@forEachIndexed
            val key = checkNotNull(identity(song))
            if (seenUris.add(local)) unique.putIfAbsent(key, song)
        }
        return unique.values.toList()
    }

    private fun keyPart(value: String?) = value.orEmpty().trim().lowercase(Locale.ROOT)
    private fun usableAlbum(song: Song) = song.albumName?.trim()?.takeIf {
        it.isNotEmpty() && !it.equals("<unknown>", ignoreCase = true)
    }

    private fun releaseKey(song: Song): String? {
        val name = usableAlbum(song) ?: return null
        // Use the scan's device release id when it exists. Never merge two
        // unrelated artists just because their releases have the same title.
        song.localAlbumPageId?.takeIf { it.startsWith("local:group:") }?.let { return "id:${it.length}:$it:${keyPart(name)}" }
        val credit = song.localAlbumArtist?.takeIf { it.isNotBlank() } ?: song.artist
        val folder = song.localPath?.substringBeforeLast('/', "")?.takeIf { it.isNotEmpty() }
            ?: uri(song).orEmpty()
        val parts = listOf(keyPart(name), keyPart(credit), keyPart(song.localReleaseDate), folder)
        return parts.joinToString(separator = "", prefix = "fallback:") { "${it.length}:$it" }
    }

    fun tracks(library: List<Song>, seed: List<Song>, checkpoint: () -> Unit = {}): List<Song> =
        eligible(sequenceOf(library, seed).flatten().asIterable(), checkpoint)

    /** Stage release grouping only when a release tab is opened. A huge
     * catalogue does not need a release index just to select individual tracks. */
    fun group(tracks: List<Song>, checkpoint: () -> Unit = {}): Releases {
        val groups = LinkedHashMap<String, MutableList<Song>>()
        tracks.forEachIndexed { i, song ->
            if (i % 256 == 0) checkpoint()
            releaseKey(song)?.let { groups.getOrPut(it) { ArrayList() }.add(song) }
        }
        val albums = ArrayList<Release>()
        val eps = ArrayList<Release>()
        val singles = ArrayList<Release>()
        groups.entries.forEachIndexed { i, (id, tracksInRelease) ->
            if (i % 256 == 0) checkpoint()
            val first = tracksInRelease.first()
            val kind = LocalReleaseKind.classifyRelease(tracksInRelease)
            val release = Release(
                id, checkNotNull(usableAlbum(first)),
                first.localAlbumArtist?.takeIf { it.isNotBlank() } ?: first.artist,
                first.thumbnailUrl, kind, tracksInRelease.toList(),
            )
            when (kind) {
                LocalReleaseKind.ALBUM -> albums.add(release)
                LocalReleaseKind.EP -> eps.add(release)
                LocalReleaseKind.SINGLE -> singles.add(release)
            }
        }
        return Releases(albums, eps, singles)
    }
    fun build(library: List<Song>, seed: List<Song>, checkpoint: () -> Unit = {}): Index {
        val tracks = tracks(library, seed, checkpoint)
        return Index(tracks, group(tracks, checkpoint))
    }

    /** Selection is carried across modes. A partial release tap selects the
     * remaining files; tapping a fully selected release removes its files. */
    fun toggle(selected: Map<String, Song>, songs: List<Song>, checkpoint: () -> Unit = {}): Map<String, Song> {
        val candidates = eligible(songs, checkpoint)
        if (candidates.isEmpty()) return selected
        val remove = candidates.all { identity(it) in selected }
        return LinkedHashMap(selected).apply {
            candidates.forEachIndexed { i, song ->
                if (i % 256 == 0) checkpoint()
                val id = checkNotNull(identity(song))
                if (remove) remove(id) else put(id, song)
            }
        }
    }

    fun selection(songs: List<Song>): Map<String, Song> = eligible(songs).associateBy { checkNotNull(identity(it)) }

    fun terms(query: String) = query.trim().split(Regex("\\s+")).filter(String::isNotBlank)
    private fun matches(terms: List<String>, vararg values: String?) =
        terms.all { term -> values.any { it?.contains(term, ignoreCase = true) == true } }
    fun matches(song: Song, terms: List<String>) = matches(terms, song.title, song.artist, song.albumName, song.localAlbumArtist)
    fun matches(release: Release, terms: List<String>) = matches(terms, release.title, release.artist)
}
