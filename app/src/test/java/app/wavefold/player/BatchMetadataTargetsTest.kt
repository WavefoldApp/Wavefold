package app.wavefold.player

import app.wavefold.player.data.BatchMetadataTargets
import app.wavefold.player.data.LocalReleaseKind
import app.wavefold.player.data.model.Song
import org.junit.Assert.*
import org.junit.Test

class BatchMetadataTargetsTest {
    private fun track(
        id: String, title: String = "Track $id", album: String? = "Release", artist: String = "Artist",
        group: String? = "local:group:release:all:123", kind: String? = null,
        uri: String? = "content://media/external/audio/media/$id", path: String? = "/Music/$artist/$album/$id.flac",
    ) = Song(
        videoId = id, title = title, artist = artist, thumbnailUrl = null, albumName = album,
        localUri = uri, localPath = path, localAlbumPageId = group, localReleaseType = kind,
    )

    @Test fun localOnlyAndStableUriDedup() {
        val existing = track("1", title = "Newest")
        val duplicate = existing.copy(title = "Stale playlist row", videoId = "entry-1")
        val input = listOf(existing, duplicate, track("2", uri = null), track("3", uri = "https://example.invalid/file"), track("4", uri = "file:///Music/4.flac"))
        assertEquals(listOf(existing, input.last()), BatchMetadataTargets.eligible(input))
        assertEquals(existing, BatchMetadataTargets.build(listOf(existing), listOf(duplicate), {}).tracks.single())
    }

    @Test fun scannerPathDeduplicatesContentAndFileAliases() {
        val media = track("1", path = "/Music/Artist/Album/song.flac")
        val alias = media.copy(videoId = "different", localUri = "file:///Music/Artist/Album/song.flac")
        val index = BatchMetadataTargets.build(listOf(media), listOf(alias))
        assertEquals(listOf(media), index.tracks)
        val seed = BatchMetadataTargets.selection(listOf(alias))
        assertTrue(BatchMetadataTargets.identity(media) in seed)
        assertTrue(BatchMetadataTargets.toggle(seed, listOf(media)).isEmpty())
    }

    @Test fun separateAlbumEpSingleAndUnclassifiedPartialAlbum() {
        val a = track("1", album = "Same", group = "local:group:release:all:111")
        val b = track("2", album = "Same", artist = "Other artist", group = "local:group:release:all:222")
        val ep = track("3", album = "EP title", group = "local:group:release:all:333", kind = "EP")
        val single = track("4", album = "Single title", group = "local:group:release:all:444", kind = "SINGLE")
        val unknown = track("5", album = null, group = null)
        val index = BatchMetadataTargets.build(listOf(a,b,ep,single,unknown), emptyList())
        assertEquals(2, index.albums.size)
        assertTrue(index.albums.all { it.kind == LocalReleaseKind.ALBUM })
        assertEquals(listOf(ep), index.eps.single().tracks)
        assertEquals(listOf(single), index.singles.single().tracks)
        assertEquals(5, index.tracks.size)
        assertFalse(index.albums.any { unknown in it.tracks })
    }

    @Test fun fallbackDoesNotMergeSameTitleAcrossArtistsOrFolders() {
        val a = track("1", album = "Hits", group = null, path = "/Music/Artist/Hits/1.flac")
        val b = track("2", album = "Hits", group = null, artist = "Other", path = "/Music/Other/Hits/2.flac")
        val c = track("3", album = "Hits", group = null, path = "/Music/Artist/Hits/3.flac")
        val d = track("4", album = "Hits", group = null, path = "/Music/Artist/Hits deluxe/4.flac")
        val index = BatchMetadataTargets.build(listOf(a,b,c,d), emptyList())
        assertEquals(3, index.albums.size)
        assertTrue(index.albums.any { it.tracks == listOf(a,c) })
    }

    @Test fun mixedSelectionAcrossModesTogglesPartialReleaseWithoutDuplicates() {
        val a = track("1")
        val b = track("2")
        val single = track("3", group = "local:group:release:all:44", kind = "SINGLE")
        val seed = BatchMetadataTargets.selection(listOf(a, single))
        val selected = BatchMetadataTargets.toggle(seed, listOf(a,b,a))
        assertEquals(3, selected.size)
        assertEquals(setOf(BatchMetadataTargets.identity(a),BatchMetadataTargets.identity(b),BatchMetadataTargets.identity(single)), selected.keys)
        assertEquals(mapOf(checkNotNull(BatchMetadataTargets.identity(single)) to single), BatchMetadataTargets.toggle(selected, listOf(a,b)))
        assertEquals(setOf(BatchMetadataTargets.identity(a),BatchMetadataTargets.identity(single)), seed.keys) // immutable original selection
    }

    @Test fun querySearchAndTitleSuffix() {
        val a = track("1", title = "Bússola", artist = "Nome", album = "Aurora – EP", group = null)
        val ep = track("2", title = "Bússola 2", album = "Aurora - EP", group = null)
        val index = BatchMetadataTargets.build(listOf(a,ep), emptyList())
        assertTrue(BatchMetadataTargets.matches(a, BatchMetadataTargets.terms("BÚSSOLA nome")))
        assertFalse(BatchMetadataTargets.matches(a, BatchMetadataTargets.terms("Bússola other")))
        assertEquals(2, index.eps.size)
        assertTrue(index.eps.all { BatchMetadataTargets.matches(it, BatchMetadataTargets.terms("aurora ep")) })
    }

    @Test fun individualSelectionDoesNotRequireReleaseGrouping() {
        val raw = listOf(track("1"), track("2"))
        val tracks = BatchMetadataTargets.tracks(raw, emptyList())
        assertEquals(raw, tracks)
        val grouped = BatchMetadataTargets.group(tracks)
        assertEquals(raw, grouped.albums.single().tracks)
        assertEquals(emptyList<BatchMetadataTargets.Release>(), grouped.releases(BatchMetadataTargets.Mode.TRACKS))
    }

    @Test fun largeCatalogueIsIndexedAndCancellationIsObserved() {
        val many = List(10000) { i -> track(i.toString(), group = "local:group:release:all:${i/10}") }
        var checkpoints = 0
        val index = BatchMetadataTargets.build(many, emptyList()) { checkpoints++ }
        assertEquals(10000, index.tracks.size)
        assertEquals(1000, index.albums.size)
        assertTrue(checkpoints >= 70)
        var called = 0
        assertThrows(IllegalStateException::class.java) {
            BatchMetadataTargets.build(many, emptyList()) { if (++called == 4) error("cancel") }
        }
    }
}
