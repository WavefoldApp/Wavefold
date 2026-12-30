package app.wavefold.player.data

import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test

class LocalLibrarySnapshotCacheTest {
    @Test
    fun `manual revision reloads a huge library once and shares the result`() = runTest {
        val cache = LocalLibrarySnapshotCache<Long, List<Int>>(120_000L) { 0L }
        var revision = 0L
        var reads = 0
        var mediaStore = List(50_000) { it }
        suspend fun get() = cache.get({ revision }) { ++reads; mediaStore }

        assertEquals(50_000, get()?.size)
        mediaStore = mediaStore + 50_000
        assertEquals(50_000, get()?.size)
        revision++  // localRepository.refreshLocalMusic()
        assertSame(mediaStore, get())
        assertSame(mediaStore, get())
        assertEquals(2, reads)
    }

    @Test
    fun `failed fresh query does not poison the cache or block retries`() = runTest {
        val cache = LocalLibrarySnapshotCache<Long, List<Int>>(120_000L) { 0L }
        var revision = 0L
        assertEquals(listOf(1), cache.get({ revision }) { listOf(1) })
        revision++
        assertNull(cache.get({ revision }) { null })
        assertEquals(listOf(1, 2), cache.get({ revision }) { listOf(1, 2) })
    }
}
