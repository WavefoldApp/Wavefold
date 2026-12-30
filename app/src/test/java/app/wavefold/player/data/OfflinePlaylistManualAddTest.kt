package app.wavefold.player.data

import app.wavefold.player.data.model.Song
import org.junit.Assert.*
import org.junit.Test

class OfflinePlaylistManualAddTest {
    @Test fun heartIsTheOnlyWayToInsertFavorites() {
        val uri = "content://test/favorites/" + java.util.UUID.randomUUID()
        val song = Song(videoId = uri, title = "Test", artist = "Test", thumbnailUrl = null, localUri = uri)
        val normal = OfflinePlaylists.create("Test manual adds")
        try {
            assertFalse(OfflinePlaylists.get(OfflinePlaylists.PREFIX + OfflinePlaylists.LIKED_ID)!!.allowsManualAdd)
            assertTrue(normal.allowsManualAdd)
            assertFalse(OfflinePlaylist("recap:2026", "Recap", emptyList()).allowsManualAdd)
            assertFalse(OfflinePlaylist("mix:daily", "Mix", emptyList()).allowsManualAdd)
            val rejected = OfflinePlaylists.add(listOf(OfflinePlaylists.LIKED_ID), listOf(song))
            assertEquals(0, rejected.added)
            assertEquals(0, rejected.alreadyThere)
            assertFalse(OfflinePlaylists.isLiked(song))
            val mixed = OfflinePlaylists.add(listOf(normal.id, OfflinePlaylists.LIKED_ID), listOf(song))
            assertEquals(1, mixed.added)
            assertEquals(1, OfflinePlaylists.get(normal.browseId)!!.songs.size)
            assertFalse(OfflinePlaylists.isLiked(song))
            assertTrue(OfflinePlaylists.toggleLike(song))
            assertTrue(OfflinePlaylists.isLiked(song))
            assertFalse(OfflinePlaylists.toggleLike(song))
            assertFalse(OfflinePlaylists.isLiked(song))
        } finally {
            if (OfflinePlaylists.isLiked(song)) OfflinePlaylists.toggleLike(song)
            OfflinePlaylists.delete(normal.browseId)
        }
    }
}
