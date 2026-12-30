package app.wavefold.player.data

import app.wavefold.player.data.model.Song
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test

class LocalLibraryPerformanceTest {
    @Test
    fun homeLibraryAndSearchShareOneScanOfLargeLibrary() = runBlocking {
        val tracks = List(50_000) { it }
        val cache = LocalLibrarySnapshotCache<Int, List<Int>>(120_000) { 0 }
        var scans = 0
        suspend fun load() = cache.get({ 1 }) {
            scans++
            delay(15)
            tracks
        }
        val readers = List(8) { async { load() } }
        readers.forEach { assertSame(tracks, it.await()) }
        assertSame(tracks, load())
        assertEquals(1, scans)
    }

    @Test
    fun scanInvalidatedDuringReadNeverBecomesCached() = runBlocking {
        var generation = 0
        val entered = CompletableDeferred<Unit>()
        val finish = CompletableDeferred<Unit>()
        val cache = LocalLibrarySnapshotCache<Int, String>(120_000) { 0 }
        val underway = async {
            cache.get({ generation }) {
                entered.complete(Unit)
                finish.await()
                "old"
            }
        }
        entered.await()
        generation++
        finish.complete(Unit)
        assertEquals("old", underway.await())
        assertEquals("fresh", cache.get({ generation }) { "fresh" })
    }

    @Test
    fun keysAndExpiryInvalidateAndFailureDoesNotPolluteCache() = runBlocking {
        var time = 0L
        val cache = LocalLibrarySnapshotCache<String, String>(120_000) { time }
        assertEquals("all", cache.get({ "folder:all" }) { "all" })
        assertNull(cache.get({ "folder:Jazz" }) { null })
        assertEquals("jazz", cache.get({ "folder:Jazz" }) { "jazz" })
        time = 120_000L
        assertEquals("updated", cache.get({ "folder:Jazz" }) { "updated" })
        cache.clear()
        assertEquals("permission restored", cache.get({ "folder:Jazz" }) { "permission restored" })
    }

    @Test
    fun searchesFiftyThousandTracksByTitleArtistAndAlbumInOrder() = runBlocking {
        val tracks = List(50_000) {
            Song(
                videoId = "id-$it",
                title = if (it == 77) "ÁLBUM de teste" else "Track $it",
                artist = if (it == 25_000) "Artista Álbum" else "Artist",
                thumbnailUrl = null,
                albumName = if (it == 49_999) "Um álbum" else "Other",
            )
        }
        assertSame(tracks, tracks.filterLocalSongs(""))
        assertEquals(listOf("id-77", "id-25000", "id-49999"), tracks.filterLocalSongs("álbum").map { it.videoId })
        assertEquals(emptyList<Song>(), tracks.filterLocalSongs("missing"))
    }

    @Test
    fun staticScrollChromeTargetsDeviceMusicOnly() {
        assertEquals(true, LocalGroups.isDeviceMusicPage("local:all"))
        assertEquals(true, LocalGroups.isDeviceMusicPage(LocalGroups.albumPageId("local:all", "Live: 2002")))
        assertEquals(true, LocalGroups.isDeviceMusicPage(LocalGroups.directoryPageId("local:all", "/Music/Albums")))
        assertEquals(false, LocalGroups.isDeviceMusicPage(null))
        assertEquals(false, LocalGroups.isDeviceMusicPage("local:downloads"))
        assertEquals(false, LocalGroups.isDeviceMusicPage(LocalGroups.artistPageId("local:downloads", "Artist")))
    }

    @Test
    fun durationRenderingUnchanged() {
        assertEquals("0:00", localDurationText(250))
        assertEquals("0:05", localDurationText(5_090))
        assertEquals("3:07", localDurationText(187_289))
        assertEquals("60:09", localDurationText(3_609_000))
    }
}
