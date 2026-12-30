package app.wavefold.player

import app.wavefold.player.data.LocalGroups
import app.wavefold.player.data.model.BrowseType
import app.wavefold.player.data.model.Song
import app.wavefold.player.download.DownloadedCollection
import app.wavefold.player.download.Downloads
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LocalGroupsTest {

    private fun song(id: String, title: String, artist: String = "Artist", album: String? = "Album", track: Int? = null) =
        Song(videoId = id, title = title, artist = artist, thumbnailUrl = null, albumName = album, trackNumber = track)

    @Test
    fun coalescedMediaStoreIdDoesNotMergeAlbumEpAndSingle() {
        val rawId = LocalGroups.mediaStoreAlbumPageId(123)
        val ep = song("ep", "Blue", album="Release - EP", track=1)
            .copy(localAlbumPageId=rawId,localUri="content://media/ep",localDeclaredReleaseType="EP")
        val single = song("single", "Blue", album="Release - Single", track=1)
            .copy(localAlbumPageId=rawId,localUri="content://media/single",localDeclaredReleaseType="SINGLE")
        val album = song("album", "Blue", album="Release", track=1)
            .copy(localAlbumPageId=rawId,localUri="content://media/album",localDeclaredReleaseType="ALBUM")
        val rows=listOf(ep,single,album)
        val groups = LocalGroups.albumsOf("local:all",rows,emptyList())
        assertEquals(3, groups.size)
        assertEquals(3, groups.map { it.browseId }.distinct().size)
        for (group in groups) {
            assertEquals(group.songs,LocalGroups.songsOf(group.browseId,rows))
            assertEquals(BrowseType.ALBUM,LocalGroups.typeOf(group.browseId))
        }
        val artist=LocalGroups.artistPageId("local:all","Artist")
        val cards=LocalGroups.artistReleaseCards(artist,rows,rows)
        assertEquals(setOf("ALBUM","EP","SINGLE"), cards.map{it.kind.name}.toSet())
        val partial=LocalGroups.artistReleaseCards(artist,listOf(ep),rows).single()
        assertEquals("EP",partial.kind.name)
        assertEquals(listOf(ep),LocalGroups.songsOf(checkNotNull(partial.item.browseId),rows))
    }

    @Test
    fun eachCommaSeparatedCreditOpensItsOwnLocalPage() {
        val collab = song("collab", "B", artist = "Érica,  Zeca, , ÉRICA")
            .copy(localUri = "content://media/external/audio/media/7")
        val solo = song("solo", "A", artist = "zeca")
            .copy(localUri = "content://media/external/audio/media/8")
        val nameWithAmpersand = song("band", "C", artist = "Simon & Garfunkel")
        val all = listOf(collab, solo, nameWithAmpersand)

        val artists = LocalGroups.artistsOf("local:all", all)
        assertEquals(listOf("Érica", "Simon & Garfunkel", "Zeca"), artists.map { it.title })
        val links = LocalGroups.artistDestinations(collab)
        assertEquals(listOf("Érica", "Zeca"), links.map { it.name })
        assertEquals(listOf(collab), LocalGroups.songsOf(checkNotNull(links[0].browseId), all))
        assertEquals(listOf(solo, collab), LocalGroups.songsOf(checkNotNull(links[1].browseId), all))
        assertEquals("Érica,  Zeca, , ÉRICA", collab.artist)
        assertTrue(LocalGroups.artistDestinations(collab.copy(localUri = null)).isEmpty())
        val downloads = LocalGroups.artistDestinations(collab.copy(playbackSourceId = "local:downloads"))
        assertEquals("local:downloads", LocalGroups.folderOf(downloads[1].browseId))
    }

    @Test
    fun artistHierarchyOpensCompleteAlbumsInDiscAndTrackOrder() {
        val first = LocalGroups.mediaStoreAlbumPageId(100)
        val second = LocalGroups.mediaStoreAlbumPageId(101)
        val discTwo = song("a3", "A", artist = "Érica", album = "Greatest Hits", track = 1)
            .copy(localAlbumPageId = first, localUri = "content://media/external/audio/media/13", discNumber = 2)
        val discOneTrackTwo = song("a2", "B", artist = "Érica", album = "Greatest Hits", track = 2)
            .copy(localAlbumPageId = first, localUri = "content://media/external/audio/media/13", discNumber = 1)
        val guestTrack = song("a1", "C", artist = "Banda", album = "Greatest Hits", track = 1)
            .copy(localAlbumPageId = first, localUri = "content://media/external/audio/media/13", discNumber = 1)
        val otherRelease = song("b1", "D", artist = "Zeca", album = "Greatest Hits", track = 1)
            .copy(localAlbumPageId = second, discNumber = 1)
        val tracks = listOf(discTwo, otherRelease, discOneTrackTwo, guestTrack)
        val artists = LocalGroups.artistsOf("local:all", tracks)
        assertEquals(listOf("Banda", "Érica", "Zeca"), artists.map { it.title })
        val artist = artists[1]
        val found = LocalGroups.albumsOf(artist.browseId, artist.songs, emptyList()).single()
        assertEquals(first, found.browseId)
        val shelf = LocalGroups.artistAlbumCards(artist.browseId, artist.songs)
        assertEquals(first, shelf.single().browseId)
        assertEquals("Greatest Hits", shelf.single().title)
        assertNull(shelf.single().videoId)
        assertTrue(LocalGroups.artistAlbumCards("local:all", tracks).isEmpty())
        assertTrue(LocalGroups.artistAlbumCards(artist.browseId, listOf(song("none", "No album", album = null))).isEmpty())
        assertEquals("local:all", LocalGroups.folderOf(found.browseId))
        assertEquals(listOf(first, second).toSet(), LocalGroups.albumsOf("local:all", tracks, emptyList()).map { it.browseId }.toSet())
        val releaseTracks = LocalGroups.songsOf(found.browseId, tracks)
        assertEquals(listOf("a1", "a2", "a3"), releaseTracks.map { it.videoId })
        assertEquals("Greatest Hits", LocalGroups.groupOf(found.browseId, releaseTracks)?.title)
        assertEquals(first, LocalGroups.albumDestination(discTwo, youtubeEnabled = false))
    }

    @Test
    fun discIdentityIsKeptSeparatelyFromTrackNumber() {
        assertEquals(2, app.wavefold.player.data.LocalMediaRepository.discNumberFromMediaStore(2001))
        assertEquals(1, app.wavefold.player.data.LocalMediaRepository.trackNumberFromMediaStore(2001))
        assertNull(app.wavefold.player.data.LocalMediaRepository.discNumberFromMediaStore(1))
    }

    @Test
    fun menuAlbumDestinationOpensOfflineTracksByTag() {
        val track = song("file-id", "Midnight", album = "Dark Sun: Deluxe", track = 5)
            .copy(localUri = "content://media/external/audio/media/42")
        val older = song("older", "Dreamstate", album = "Dark Sun: Deluxe", track = 1)
        val other = song("other", "Other", album = "Other Album", track = 1)
        val id = LocalGroups.albumDestination(track, youtubeEnabled = false)
        assertEquals(LocalGroups.albumPageId("local:all", "Dark Sun: Deluxe"), id)
        assertEquals(listOf(older, track), LocalGroups.songsOf(checkNotNull(id), listOf(track, older, other)))
    }

    @Test
    fun menuAlbumDestinationKeepsOnlineAndDownloadTargetsSeparate() {
        val track = song("yt-id", "Song").copy(albumId = "MPREb_test")
        assertEquals("MPREb_test", LocalGroups.albumDestination(track, youtubeEnabled = true))
        assertNull(LocalGroups.albumDestination(track, youtubeEnabled = false))
        val download = track.copy(localUri = "file:///music/song.flac", playbackSourceId = "local:downloads")
        assertEquals(
            LocalGroups.albumPageId("local:downloads", "Album"),
            LocalGroups.albumDestination(download, youtubeEnabled = false),
        )
        assertNull(LocalGroups.albumDestination(download.copy(albumName = "<unknown>"), youtubeEnabled = false))
        assertNull(LocalGroups.albumDestination(download.copy(albumName = "  "), youtubeEnabled = false))
    }

    @Test
    fun pageIds_roundTripNamesWithColons() {
        val id = LocalGroups.albumPageId("local:downloads", "Live: At The Hall")
        assertEquals("local:downloads", LocalGroups.folderOf(id))
        assertEquals(BrowseType.ALBUM, LocalGroups.typeOf(id))
        assertFalse(LocalGroups.isArtist(id))

        val artist = LocalGroups.artistPageId("local:all", "AC/DC")
        assertEquals("local:all", LocalGroups.folderOf(artist))
        assertEquals(BrowseType.ARTIST, LocalGroups.typeOf(artist))
        assertTrue(LocalGroups.isArtist(artist))
    }

    @Test
    fun folderOf_ignoresEverythingElse() {
        assertNull(LocalGroups.folderOf("local:downloads"))
        assertNull(LocalGroups.folderOf(Downloads.pageIdFor("MPREb_x")))
        assertNull(LocalGroups.folderOf("local:group:bogus:all:x"))
        assertNull(LocalGroups.folderOf(null))
    }

    @Test
    fun songsOf_rebuildsTheGroupInReleaseOrder() {
        val folder = listOf(
            song("b", "B", album = "Live: At The Hall", track = 2),
            song("x", "X", album = "Other"),
            song("a", "A", album = "Live: At The Hall", track = 1),
        )
        val id = LocalGroups.albumPageId("local:all", "Live: At The Hall")
        assertEquals(listOf("a", "b"), LocalGroups.songsOf(id, folder).map { it.videoId })
    }

    @Test
    fun albumsOf_namedReleaseWinsOverItsOwnTags() {
        val tracks = listOf(song("a", "A", album = "Record"), song("b", "B", album = "Tagged"))
        val downloaded = DownloadedCollection(
            id = "MPREb_1",
            title = "record",
            subtitle = "",
            thumbnailUrl = "art",
            playlist = false,
            songs = listOf(tracks[0]),
        )
        val albums = LocalGroups.albumsOf("local:downloads", tracks, listOf(downloaded))
        assertEquals(listOf("record", "Tagged"), albums.map { it.title })
        assertEquals(Downloads.pageIdFor("MPREb_1"), albums[0].browseId)
        assertEquals("MPREb_1", albums[0].downloadId)
        assertEquals("Artist", albums[0].subtitle)
        assertNull(albums[1].downloadId)
    }

    private fun file(id: String, title: String, path: String?) =
        Song(videoId = id, title = title, artist = "Artist", thumbnailUrl = null, localUri = "content://$id", localPath = path)

    @Test
    fun directoryPageIds_roundTripPaths() {
        val id = LocalGroups.directoryPageId("local:all", "/storage/emulated/0/Music/Live: 2019")
        assertEquals("local:all", LocalGroups.folderOf(id))
        assertEquals(BrowseType.PLAYLIST, LocalGroups.typeOf(id))
        assertTrue(LocalGroups.isDirectory(id))
        assertFalse(LocalGroups.isArtist(id))
        assertFalse(LocalGroups.isDirectory(LocalGroups.albumPageId("local:all", "Live: 2019")))
    }

    @Test
    fun foldersOf_groupsByDirectoryAndSkipsPathless() {
        val tracks = listOf(
            file("b", "B", "/storage/emulated/0/Music/Rock/b.mp3"),
            file("a", "A", "/storage/emulated/0/Music/Rock/a.mp3"),
            file("c", "C", "/storage/1A2B-3C4D/Music/c.flac"),
            file("d", "D", "/storage/emulated/0/Download/d.mp3"),
            file("x", "X", null),
        )
        val folders = LocalGroups.foldersOf("local:all", tracks)
        assertEquals(listOf("Download", "Music", "Rock"), folders.map { it.title })
        assertEquals(listOf("", "1A2B-3C4D", "Music"), folders.map { it.subtitle })
        val rock = folders.last()
        assertEquals(listOf("a", "b"), rock.songs.map { it.videoId })
        // The page reads the same rows back off a fresh listing.
        assertEquals(listOf("a", "b"), LocalGroups.songsOf(rock.browseId, tracks).map { it.videoId })
    }
}
