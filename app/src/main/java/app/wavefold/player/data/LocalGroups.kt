package app.wavefold.player.data

import app.wavefold.player.data.model.ArtistRef
import app.wavefold.player.data.model.BrowseType
import app.wavefold.player.data.model.Song
import app.wavefold.player.data.model.ShelfItem
import app.wavefold.player.data.settings.LocalMusicSort
import app.wavefold.player.download.DownloadedCollection
import app.wavefold.player.download.Downloads
import java.text.Collator
import java.util.Locale

/**
 * One album, playlist or artist inside a device folder, opened from the
 * folder's Albums or Artists tab as a page of its own — the same release page
 * an album off YouTube gets, not a list drawn inline in the folder.
 *
 * [browseId] is what makes it a page. A release downloaded whole is its own
 * download record's page ([Downloads.pageIdFor]); anything grouped off tags is
 * a [LocalGroups] id naming the folder and the name, so the page can be read
 * again after a delete or a rescan, or reopened from the player's "Playing
 * from", without anything having to hold on to the rows.
 */
data class LocalGroup(
    val browseId: String,
    val title: String,
    /** The credit under the title: an album's artist, or blank. */
    val subtitle: String,
    val thumbnailUrl: String?,
    /** [BrowseType.ALBUM], [BrowseType.PLAYLIST] for a playlist downloaded whole, [BrowseType.ARTIST] for an artist. */
    val type: BrowseType,
    /** In the release's own order — see [sortedForAlbum]. */
    val songs: List<Song>,
    /** The record this was downloaded whole under; null for a tag grouping. */
    val downloadId: String? = null,
) {
    val isExplicit: Boolean get() = type == BrowseType.ALBUM && songs.any { it.isExplicit == true || it.localReleaseExplicit == true }
}

/**
 * The albums and artists a device folder's tracks group into, and the page ids
 * those groupings are addressed by.
 *
 * Kept out of the UI because both sides need it: the folder draws the
 * groupings, and the view model has to rebuild one from a fresh listing when
 * its page is reloaded or reopened by id.
 */
object LocalGroups {
    /**
     * Under `local:` like every other page whose tracks are already on the
     * device — which is what keeps the download button off it — but in a
     * segment of its own, so it is never mistaken for one of the folders.
     */
    const val PREFIX = "local:group:"
    private const val ALBUM = "album"
    private const val RELEASE = "release"
    private const val EDITION = "edition"
    private const val ARTIST = "artist"
    private const val FOLDER = "folder"

    fun albumPageId(folderId: String, name: String): String = pageId(ALBUM, folderId, name)

    /** The scan's release identity, not the displayed title shared by e.g. Greatest Hits. */
    internal fun mediaStoreAlbumPageId(albumId: Long): String = pageId(RELEASE, "local:all", albumId.toString())

    internal fun isLocalAlbum(browseId: String?): Boolean =
        parse(browseId)?.kind.let { it == ALBUM || it == RELEASE || it == EDITION }

    /**
     * A local file can have an album tag without an online release ID. Reuse the
     * Library's tag grouping in that case; no catalogue request is necessary.
     */
    internal fun albumDestination(song: Song, youtubeEnabled: Boolean): String? {
        val remote = song.albumId?.takeIf { it.isNotBlank() }
        if (remote != null && (youtubeEnabled || remote.startsWith("local:"))) return remote
        val uri = song.localUri ?: return null
        if (!uri.startsWith("content://") && !uri.startsWith("file://")) return null
        song.localAlbumPageId?.takeIf(::isLocalAlbum)?.let { return it }
        val album = song.albumName?.takeUnless { it.isBlank() || it.equals("<unknown>", ignoreCase = true) }
            ?: return null
        val source = song.playbackSourceId
        val folder = if (source == "local:downloads" || folderOf(source) == "local:downloads") {
            "local:downloads"
        } else {
            "local:all"
        }
        return albumPageId(folder, album)
    }

    private fun releaseTitleKey(name: String?): String = LocalAdvisoryMatch.key(name.orEmpty())

    /** Some MediaStore providers reuse an album ID for differently named editions.
     * Keep existing IDs for ordinary releases, splitting only known collisions. */
    private fun editionId(rawId: String, title: String): String {
        val raw = parse(rawId)?.takeIf { it.kind == RELEASE } ?: return rawId
        return pageId(EDITION, raw.folderId, raw.name + ":" + releaseTitleKey(title))
    }

    /** Music tags name separate collaborators with commas. Preserve the display byline. */
    private fun artistNames(song: Song, known: Set<String> = emptySet()): List<String> =
        LocalTrackCredits.displayNames(song.title,song.artist,known,song.localAlbumArtist,song.artists.map { it.name })
    private data class ArtistEvidence(val snapshot: java.lang.ref.WeakReference<List<Song>>, val names:Set<String>)
    @Volatile private var libraryArtistEvidence: ArtistEvidence? = null

    internal fun knownArtists(songs: List<Song>, rememberLibrary:Boolean = false): Set<String> {
        val cached=libraryArtistEvidence
        if(cached?.snapshot?.get()===songs)return cached.names
        val known=songs.asSequence().flatMap { LocalTrackCredits.independentNames(it.title,it.artist,it.localAlbumArtist,it.artists.map { ref -> ref.name }).asSequence() }
            .map(LocalTrackCredits::displayKey).toSet()
        if(rememberLibrary) libraryArtistEvidence=ArtistEvidence(java.lang.ref.WeakReference(songs),known)
        return known
    }

    /** Reuse the artist-tab index for the exact library snapshot on UI paths.
     * Do not rescan potentially millions of rows synchronously for a tap. */
    internal fun cachedKnownArtists(songs:List<Song>?):Set<String> =
        libraryArtistEvidence?.takeIf { songs!=null && it.snapshot.get()===songs }?.names.orEmpty()

    /** Offline artist destinations for a file; online metadata and identities are untouched. */
    internal fun artistDestinations(song: Song, known: Set<String> = emptySet()): List<ArtistRef> {
        val uri = song.localUri ?: return emptyList()
        if (!uri.startsWith("content://") && !uri.startsWith("file://")) return emptyList()
        val folder = if (song.playbackSourceId == "local:downloads" ||
            folderOf(song.playbackSourceId) == "local:downloads") "local:downloads" else "local:all"
        return artistNames(song,known).map { name -> ArtistRef(name, artistPageId(folder, name)) }
    }

    fun artistPageId(folderId: String, name: String): String = pageId(ARTIST, folderId, name)

    /** One directory on the device, by its full path — see [foldersOf]. */
    fun directoryPageId(folderId: String, path: String): String = pageId(FOLDER, folderId, path)

    // `local:group:album:downloads:Some: Name` — the folder id is always
    // `local:<word>`, so only its word is stored and the name, which may hold
    // colons of its own, is everything after it.
    private fun pageId(kind: String, folderId: String, name: String) =
        "$PREFIX$kind:${folderId.removePrefix("local:")}:$name"

    private val KINDS = setOf(ALBUM, RELEASE, EDITION, ARTIST, FOLDER)

    private class Parsed(val kind: String, val folderId: String, val name: String)

    private fun parse(browseId: String?): Parsed? {
        if (browseId == null || !browseId.startsWith(PREFIX)) return null
        val parts = browseId.removePrefix(PREFIX).split(':', limit = 3)
        if (parts.size != 3 || parts[0] !in KINDS || parts[1].isEmpty()) return null
        return Parsed(parts[0], "local:" + parts[1], parts[2])
    }

    /** The device folder [browseId] groups part of, or null if it isn't a grouping. */
    fun folderOf(browseId: String?): String? = parse(browseId)?.folderId

    /** MediaStore folder and the groups derived from it, not remote or cached pages. */
    fun isDeviceMusicPage(browseId: String?): Boolean =
        browseId == "local:all" || folderOf(browseId) == "local:all"

    /** What kind of page [browseId] is, or null if it isn't a grouping. */
    fun typeOf(browseId: String): BrowseType? =
        parse(browseId)?.let {
            when (it.kind) {
                ALBUM, RELEASE, EDITION -> BrowseType.ALBUM
                // A directory is a list somebody put together by hand, which is
                // what a playlist is too — and it plays like one.
                FOLDER -> BrowseType.PLAYLIST
                else -> BrowseType.ARTIST
            }
        }

    fun isArtist(browseId: String?): Boolean = parse(browseId)?.kind == ARTIST

    /** One local artist photo across device folders and case variants, never a catalogue artist. */
    internal fun artistArtworkKey(browseId: String?): String? =
        parse(browseId)?.takeIf { it.kind == ARTIST }?.name?.let(LocalTrackCredits::displayKey)?.takeIf { it.isNotEmpty() }

    fun isDirectory(browseId: String?): Boolean = parse(browseId)?.kind == FOLDER

    /** The rows of [folderSongs] the grouping [browseId] names, in the order its page lists them. */
    fun songsOf(browseId: String, folderSongs: List<Song>): List<Song> {
        val group = parse(browseId) ?: return emptyList()
        return when (group.kind) {
            ALBUM -> folderSongs.filter { it.albumName == group.name }.sortedForAlbum()
            RELEASE -> folderSongs.filter { it.localAlbumPageId == browseId }.sortedForAlbum()
            EDITION -> {
                val raw = pageId(RELEASE, group.folderId, group.name.substringBefore(':'))
                val title = group.name.substringAfter(':', "")
                folderSongs.filter { it.localAlbumPageId == raw && releaseTitleKey(it.albumName) == title }.sortedForAlbum()
            }
            FOLDER -> folderSongs.filter { it.directory() == group.name }.sortedByTitle()
            else -> {
                val key = LocalTrackCredits.displayKey(group.name)
                val known = knownArtists(folderSongs, rememberLibrary=group.folderId=="local:all")
                folderSongs.filter { song ->
                    artistNames(song,known).any { LocalTrackCredits.displayKey(it) == key }
                }.sortedByTitle()
            }
        }
    }

    /**
     * The Albums tab: the releases downloaded whole, then whatever else the
     * files' own album tags group up.
     *
     * The two are merged rather than shown as separate sections because they are
     * the same kind of thing to whoever is looking for one — a folder of songs
     * with a name they remember. What matters is only that the *named* ones win
     * a collision: an album downloaded whole also stamps its name onto each of
     * its tracks (see `withAlbum` in MainActivity), so without this every one of
     * them would appear twice, once with its cover and once without.
     *
     * A playlist cannot be derived from tags at all — its tracks are off forty
     * different releases and none of them says which playlist it was pulled
     * from — so [collections] is the only way one appears here. Empty for
     * Local Music, where nothing was asked for through this app.
     *
     * Releases lead within their own alphabetical run rather than being sorted
     * together, because a tag grouping is a guess and a recorded release is not.
     */
    fun albumsOf(
        folderId: String,
        songs: List<Song>,
        collections: List<DownloadedCollection>,
    ): List<LocalGroup> {
        val asked = collections.map { collection ->
            LocalGroup(
                browseId = Downloads.pageIdFor(collection.id),
                title = collection.title,
                // A playlist's tracks are off forty releases, so the first
                // one's artist is no credit for it.
                subtitle = collection.subtitle.ifBlank {
                    if (collection.playlist) "" else collection.songs.firstOrNull()?.artist.orEmpty()
                },
                thumbnailUrl = collection.thumbnailUrl,
                type = if (collection.playlist) BrowseType.PLAYLIST else BrowseType.ALBUM,
                songs = collection.songs,
                downloadId = collection.id,
            )
        }
        val claimed = asked.mapTo(HashSet()) { it.title.lowercase(Locale.ROOT) }
        val base = folderOf(folderId) ?: folderId
        val derived = songs.asSequence()
            .filter { song -> song.albumName?.let { it.isNotBlank() && it.lowercase(Locale.ROOT) !in claimed } == true }
            .groupBy { song ->
                song.localAlbumPageId?.takeIf { id -> base == "local:all" && id.startsWith("${PREFIX}${RELEASE}:all:") }
                    ?: albumPageId(base, checkNotNull(song.albumName))
            }
            .flatMap { (id, group) ->
                val titles = group.groupBy { releaseTitleKey(it.albumName) }
                if (titles.size < 2 || parse(id)?.kind != RELEASE) {
                    listOf(album(id, checkNotNull(group.first().albumName), group))
                } else titles.values.map { edition ->
                    val title = checkNotNull(edition.first().albumName)
                    album(editionId(id, title), title, edition)
                }
            }
        return (asked + derived).sortedWith(
            compareByDescending<LocalGroup> { it.downloadId != null }
                .thenBy { it.title.lowercase(Locale.ROOT) },
        )
    }

    internal data class ArtistRelease(val kind: LocalReleaseKind, val date: String?, val item: ShelfItem, val owned: Boolean)

    /** The artist's releases use the same IDs as the library and are ordered
     * newest-first by actual release tags, never by file download date or partial album size. */
    internal fun artistReleaseCards(browseId: String, songs: List<Song>, library: List<Song> = songs): List<ArtistRelease> {
        val name = parse(browseId)?.takeIf { it.kind == ARTIST }?.name ?: return emptyList()
        val alphabet = Collator.getInstance().apply { strength = Collator.PRIMARY }
        val libraryByAlbum = library.filter { it.localAlbumPageId != null }.groupBy { it.localAlbumPageId }
        val libraryByTitle = library.filter { !it.albumName.isNullOrBlank() }.groupBy { releaseTitleKey(it.albumName) }
        return albumsOf(browseId, songs, emptyList()).map { album ->
            // A featured artist's profile only contains the tracks they
            // appear on. Look up the full local release by its existing ID,
            // without borrowing a similarly named album by another artist.
            val albumId = album.songs.mapNotNull { it.localAlbumPageId }.distinct().singleOrNull()
            val lead = LocalAlbumCredit.resolve(album.songs)
            val complete = albumId?.let { libraryByAlbum[it] }.orEmpty().filter { row ->
                releaseTitleKey(row.albumName) == releaseTitleKey(album.title)
            }.ifEmpty {
                libraryByTitle[releaseTitleKey(album.title)].orEmpty().filter { row ->
                    val rowCredit = LocalAlbumCredit.resolve(listOf(row))
                    lead != null && rowCredit != null &&
                        LocalAdvisoryMatch.key(lead.display) == LocalAdvisoryMatch.key(rowCredit.display)
                }
            }
            val entire = (complete + album.songs)
                .distinctBy { it.localUri ?: it.videoId }
            val credit = LocalAlbumCredit.resolve(entire)
            val kind = LocalReleaseKind.classifyRelease(entire)
            val hasCollision = albumId?.let { libraryByAlbum[it] }.orEmpty()
                .any { releaseTitleKey(it.albumName) != releaseTitleKey(album.title) }
            val destination = if (hasCollision && albumId != null) editionId(albumId, album.title) else album.browseId
            val date = LocalReleaseDates.forRelease(entire.mapNotNull { LocalReleaseDates.normalize(it.localReleaseDate) })
            val subtitle = listOfNotNull(credit?.display,date?.take(4)).joinToString(" · ")
            ArtistRelease(kind,date,
                ShelfItem(title=album.title,subtitle=subtitle,thumbnailUrl=album.thumbnailUrl,
                    videoId=null,browseId=destination,isExplicit=entire.any { it.isExplicit == true || it.localReleaseExplicit == true }),
                owned=credit?.owns(name)==true)
        }.sortedWith(Comparator { a,b ->
            compareValues(a.date == null,b.date == null).takeIf { it != 0 }
                ?: compareValues(b.date,a.date).takeIf { it != 0 }
                ?: alphabet.compare(a.item.title,b.item.title)
        })
    }

    fun artistAlbumCards(browseId: String, songs: List<Song>): List<ShelfItem> =
        artistReleaseCards(browseId,songs).filter { it.owned }.map { it.item }

    /**
     * The Artists tab, by name. No cover of their own: a track's sleeve is not
     * a picture of whoever made it, so the page opens on a placeholder.
     */
    fun artistsOf(folderId: String, songs: List<Song>, rememberEvidence: Boolean = folderId == "local:all", knownEvidence: Set<String>? = null): List<LocalGroup> {
        val alphabet = Collator.getInstance().apply { strength = Collator.PRIMARY }
        val grouped = LinkedHashMap<String, Pair<String, MutableList<Song>>>()
        val known = knownEvidence ?: knownArtists(songs, rememberLibrary=rememberEvidence)
        for (song in songs) {
            for (name in artistNames(song,known)) {
                grouped.getOrPut(LocalTrackCredits.displayKey(name)) { name to mutableListOf() }.second.add(song)
            }
        }
        return grouped.values
            .map { (name, group) -> artist(folderId, name, group) }
            .sortedWith { a, b ->
                alphabet.compare(a.title, b.title).takeIf { it != 0 } ?: a.title.compareTo(b.title)
            }
    }

    /**
     * The Folders tab: every directory on the device holding any of [songs],
     * the way a file manager would name it, with where it sits under it.
     *
     * A track with no path — one off a file server, or a scanner row that never
     * said — has no directory to be in, and is the Songs tab's alone. Two
     * directories of the same name in different places stay two rows; the
     * subtitle is what tells them apart.
     */
    fun foldersOf(folderId: String, songs: List<Song>): List<LocalGroup> =
        songs.groupBy { it.directory() }
            .mapNotNull { (path, group) ->
                if (path == null) return@mapNotNull null
                folder(folderId, path, group)
            }
            .sortedWith(compareBy<LocalGroup> { it.title.lowercase(Locale.ROOT) }.thenBy { it.subtitle })

    /**
     * The grouping [browseId] names, rebuilt from [songs] — its own rows, as
     * [songsOf] picks them — or null if it isn't a grouping.
     *
     * For a page opened by its id alone, such as from the player's "Playing
     * from", so it gets the same cover and credit as when its tab row opens it.
     */
    fun groupOf(browseId: String, songs: List<Song>): LocalGroup? {
        val group = parse(browseId) ?: return null
        return when (group.kind) {
            ALBUM -> album(browseId, group.name, songs)
            RELEASE, EDITION -> songs.firstNotNullOfOrNull { it.albumName }?.let { album(browseId, it, songs) }
            FOLDER -> folder(group.folderId, group.name, songs)
            else -> artist(group.folderId, group.name, songs)
        }
    }

    private fun album(browseId: String, name: String, songs: List<Song>) = LocalGroup(
        browseId = browseId,
        title = name,
        subtitle = LocalAlbumCredit.resolve(songs)?.display.orEmpty(),
        thumbnailUrl = songs.firstNotNullOfOrNull { it.thumbnailUrl },
        type = BrowseType.ALBUM,
        songs = songs.sortedForAlbum(),
    )

    private fun artist(folderId: String, name: String, songs: List<Song>) = LocalGroup(
        browseId = artistPageId(folderId, name),
        title = name,
        subtitle = "",
        thumbnailUrl = null,
        type = BrowseType.ARTIST,
        songs = songs.sortedByTitle(),
    )

    private fun folder(folderId: String, path: String, songs: List<Song>) = LocalGroup(
        browseId = directoryPageId(folderId, path),
        title = path.substringAfterLast('/').ifBlank { path },
        subtitle = path.substringBeforeLast('/', "").readablePath(),
        thumbnailUrl = songs.firstNotNullOfOrNull { it.thumbnailUrl },
        type = BrowseType.PLAYLIST,
        songs = songs.sortedByTitle(),
    )

    /** The directory a device file sits in, or null when its path isn't known. */
    private fun Song.directory(): String? =
        localPath?.replace('\\', '/')?.substringBeforeLast('/', "")?.takeIf { it.isNotEmpty() }

    /**
     * `/storage/emulated/0/Music/Rock` as `Music/Rock`: the volume is the same
     * for nearly everything on a phone and reads as noise. A memory card keeps
     * its name, since that is exactly what tells its folders apart.
     */
    private fun String.readablePath(): String = when {
        startsWith("/storage/emulated/0") -> removePrefix("/storage/emulated/0").trimStart('/')
        startsWith("/storage/") -> removePrefix("/storage/")
        else -> trimStart('/')
    }
}

/**
 * Whether this track is a hit for a query typed into a page's filter box — or
 * into the Search tab with its Library source picked, which has to find the
 * same tracks a folder would.
 */
fun Song.matchesSearch(query: String): Boolean =
    title.contains(query, ignoreCase = true) ||
        artist.contains(query, ignoreCase = true) ||
        albumName?.contains(query, ignoreCase = true) == true

/** The folder filter and Search tab share exact results keyed by snapshot identity. */
private val localSnapshotSearch = LocalSnapshotSearch<Song>(
    matches = { song, query -> song.matchesSearch(query) },
    fallback = { term -> LocalTypoQuery.create(term)?.let { prepared -> { song -> prepared.score(song) } } },
)
suspend fun List<Song>.filterLocalSongs(query: String): List<Song> =
    localSnapshotSearch.search(this, query)

/** A device folder's running order, per the sort its top bar menu picked. */
fun List<Song>.sortedForLibrary(order: LocalMusicSort): List<Song> = when (order) {
    LocalMusicSort.DISCOGRAPHY -> sortedByDiscography()
    LocalMusicSort.TITLE_ASC -> sortedByTitle()
    LocalMusicSort.TITLE_DESC -> sortedWith(compareByDescending(String.CASE_INSENSITIVE_ORDER) { it.title })
    LocalMusicSort.DATE_ADDED -> sortedWith(
        compareByDescending<Song> { it.localDateAddedSeconds ?: Long.MIN_VALUE }
            .thenBy(String.CASE_INSENSITIVE_ORDER) { it.title },
    )
    LocalMusicSort.DATE_MODIFIED -> sortedWith(
        compareByDescending<Song> { it.localDateModifiedSeconds ?: Long.MIN_VALUE }
            .thenBy(String.CASE_INSENSITIVE_ORDER) { it.title },
    )
}

private fun List<Song>.sortedByTitle(): List<Song> =
    sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.title })

/**
 * Release order for one tag-derived album: by the file's own track number,
 * falling back to title only for rows whose tags say nothing. Untagged rows
 * sort after tagged ones rather than interleaving at the head.
 */
fun List<Song>.sortedForAlbum(): List<Song> {
    if (none { it.trackNumber != null }) return this
    return sortedWith(
        compareBy<Song> { it.trackNumber == null }
            .thenBy { it.discNumber ?: 1 }
            .thenBy { it.trackNumber ?: Int.MAX_VALUE }
            .thenBy(String.CASE_INSENSITIVE_ORDER) { it.title },
    )
}

/**
 * Whether a track list is one album's own tracks rather than an artist's mixed
 * rows: every song names the same album and at least one carries a tag number.
 * Only then does a numbered row show the tag's number rather than its place.
 */
fun List<Song>.useTrackTags(): Boolean {
    if (isEmpty() || none { it.trackNumber != null }) return false
    val album = first().albumName ?: return false
    return all { it.albumName == album }
}
