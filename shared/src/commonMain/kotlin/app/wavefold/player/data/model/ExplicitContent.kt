package app.wavefold.player.data.model

/** Visibility preference only: unknown is not assumed to be explicit or certified clean. */
fun explicitAllowed(explicit: Boolean?, hide: Boolean): Boolean = !hide || explicit != true
fun List<Song>.visibleSongs(hide: Boolean): List<Song> = if (hide) filter { explicitAllowed(it.isExplicit, true) } else this
fun List<HomeShelf>.visibleShelves(hide: Boolean): List<HomeShelf> = if (!hide) this else
    mapNotNull { shelf -> shelf.copy(items = shelf.items.filter { explicitAllowed(it.isExplicit, true) }).takeIf { it.items.isNotEmpty() } }
fun SearchResult.explicitRating(): Boolean? = when (this) {
    is SearchResult.TopTrack -> song.isExplicit
    is SearchResult.Track -> song.isExplicit
    is SearchResult.Browse -> item.isExplicit
}
fun <T> UiState<T>.mapVisible(transform: (T) -> T): UiState<T> = when (this) {
    is UiState.Success -> UiState.Success(transform(data))
    else -> this
}
fun LibraryPage.visibleLibrary(hide: Boolean): LibraryPage = if (!hide) this else copy(
    likedSongs = likedSongs.visibleSongs(true),
    librarySongs = librarySongs.visibleSongs(true),
    shelves = shelves.visibleShelves(true),
)
fun DetailPage.visibleDetail(hide: Boolean): DetailPage {
    val markedRelease = type == BrowseType.ALBUM && (isExplicit == true ||
        (songs as? UiState.Success)?.data.orEmpty().any { it.isExplicit == true || it.localReleaseExplicit == true })
    return copy(
        isExplicit = if (markedRelease) true else isExplicit,
        songs = if (hide) songs.mapVisible { it.visibleSongs(true) } else songs,
        sections = sections.visibleShelves(hide),
        suggestedSongs = suggestedSongs.visibleSongs(hide),
    )
}
