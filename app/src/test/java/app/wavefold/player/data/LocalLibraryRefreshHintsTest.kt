package app.wavefold.player.data

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
class LocalLibraryRefreshHintsTest {
    @Test
    fun burstsConflateWithoutInterruptingAnActiveScan() = runTest {
        val changes = MutableStateFlow(0L)
        val scanned = mutableListOf<Long>()
        val finish = CompletableDeferred<Unit>()
        val job = backgroundScope.launch {
            changes.collectLibraryRefreshHints { revision ->
                scanned += revision
                if (revision == 0L) finish.await()
            }
        }
        runCurrent()
        advanceTimeBy(451L)
        assertEquals(listOf(0L), scanned)
        repeat(10_000) { changes.value = it + 1L }
        runCurrent()
        assertEquals(listOf(0L), scanned)
        finish.complete(Unit)
        runCurrent()
        advanceTimeBy(451L)
        assertEquals(listOf(0L, 10_000L), scanned)
        job.cancel()
    }
}
