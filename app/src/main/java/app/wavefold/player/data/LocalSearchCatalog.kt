package app.wavefold.player.data

import app.wavefold.player.data.model.BrowseItem
import app.wavefold.player.data.model.BrowseType
import app.wavefold.player.data.model.ShelfItem
import app.wavefold.player.data.model.Song
import kotlinx.coroutines.ensureActive
import kotlin.coroutines.coroutineContext

internal enum class LocalSearchKind { ALL, TRACKS, ARTISTS, ALBUMS, EPS, SINGLES, PLAYLISTS }
internal data class LocalSearchHit(val kind: LocalSearchKind, val item: BrowseItem)
internal data class LocalSearchResults(val tracks: List<Song>, val groups: List<LocalSearchHit>, val bestIndex: Int?) {
    val byKind = groups.groupBy(LocalSearchHit::kind)
}

/** Local-only search. Classify a whole matching release, not a single matched track. */
internal suspend fun searchLocalCatalog(
    rawSource: List<Song>, playlists: List<ShelfItem>, query: String, kind: LocalSearchKind, hideExplicit: Boolean = false,
): LocalSearchResults {
    val source = if (hideExplicit) rawSource.filterIndexed { i, song ->
        if (i % 512 == 0) coroutineContext.ensureActive()
        song.isExplicit != true
    } else rawSource
    val term = query.trim()
    val all = kind == LocalSearchKind.ALL
    fun String?.matches() = term.isEmpty() || (this?.contains(term, ignoreCase = true) == true)
    val hits = if (all || kind == LocalSearchKind.TRACKS) {
        if (term.isEmpty()) source else source.filterLocalSongs(term)
    } else emptyList()
    val groups = mutableListOf<LocalSearchHit>()
    if (all || kind == LocalSearchKind.ARTISTS) {
        val rows = source.filterIndexed { i, song ->
            if (i % 512 == 0) coroutineContext.ensureActive()
            song.artist.matches() || song.localAlbumArtist.matches() || song.artists.any { it.name.matches() }
        }
        if (rows.isNotEmpty()) groups += LocalGroups.artistsOf("local:all", rows, rememberEvidence = false,
            knownEvidence = LocalGroups.knownArtists(rawSource, rememberLibrary = true))
            .asSequence().filter { it.title.matches() }
            .map { LocalSearchHit(LocalSearchKind.ARTISTS, it.toBrowse()) }.toList()
    }
    if (all || kind in listOf(LocalSearchKind.ALBUMS, LocalSearchKind.EPS, LocalSearchKind.SINGLES)) {
        // Matching the release name includes its entire edition, even where tracks
        // use different titles or guest credits. Reuse the established ID splitter.
        val matchingIds = HashSet<String>()
        rawSource.forEachIndexed { i, song ->
            if (i % 512 == 0) coroutineContext.ensureActive()
            if (song.albumName.matches()) song.localAlbumPageId?.let(matchingIds::add)
        }
        val rows = rawSource.filterIndexed { i, song ->
            if (i % 512 == 0) coroutineContext.ensureActive()
            song.albumName?.isNotBlank() == true && (song.albumName.matches() || song.localAlbumPageId in matchingIds)
        }
        for (release in LocalGroups.albumsOf("local:all", rows, emptyList())) {
            coroutineContext.ensureActive()
            if (!release.title.matches()) continue
            val category = when (LocalReleaseKind.classifyRelease(release.songs)) {
                LocalReleaseKind.ALBUM -> LocalSearchKind.ALBUMS
                LocalReleaseKind.EP -> LocalSearchKind.EPS
                LocalReleaseKind.SINGLE -> LocalSearchKind.SINGLES
            }
            if ((!hideExplicit || !release.isExplicit) && (all || kind == category)) groups += LocalSearchHit(category, release.toBrowse())
        }
    }
    if (all || kind == LocalSearchKind.PLAYLISTS) {
        groups += playlists.asSequence().filter { it.title.matches() && it.browseId != null }
            .map { LocalSearchHit(LocalSearchKind.PLAYLISTS, BrowseItem(
                checkNotNull(it.browseId), it.title, it.subtitle, it.thumbnailUrl, BrowseType.PLAYLIST, it.isExplicit
            )) }.toList()
    }
    val bestIndex = if (!all || hits.isEmpty()) null else {
        var best = 0
        var bestScore = Int.MAX_VALUE
        hits.forEachIndexed { index, song ->
            if (index % 512 == 0) coroutineContext.ensureActive()
            val score = when {
                song.title.equals(term, ignoreCase = true) -> 0
                song.title.startsWith(term, ignoreCase = true) -> 1
                song.title.contains(term, ignoreCase = true) -> 2
                else -> 3
            }
            if (score < bestScore) { best = index; bestScore = score }
        }
        best
    }
    return LocalSearchResults(hits, groups, bestIndex)
}
private fun LocalGroup.toBrowse() = BrowseItem(browseId, title, subtitle, thumbnailUrl, type, isExplicit)
