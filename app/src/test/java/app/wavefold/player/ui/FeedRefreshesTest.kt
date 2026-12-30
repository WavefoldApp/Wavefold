package app.wavefold.player.ui

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class FeedRefreshesTest {
    @Test
    fun `library repeat pulls share one reload and clear after success`() = runTest {
        val refreshes = FeedRefreshes<String>(this) { throw AssertionError(it) }
        val store = CompletableDeferred<List<String>>()
        var tracks = listOf("Old")
        val request = refreshes.start("library") { tracks = store.await() }
        assertSame(request, refreshes.start("library") { error("duplicate scan") })
        assertEquals(setOf("library"), refreshes.active.value)
        assertEquals(listOf("Old"), tracks)
        store.complete(listOf("Old", "New"))
        request.join()
        assertEquals(listOf("Old", "New"), tracks)
        assertTrue(refreshes.active.value.isEmpty())
    }

    @Test
    fun `failed reload does not block retry or reset a different tab`() = runTest {
        val errors = mutableListOf<Exception>()
        val refreshes = FeedRefreshes<String>(this, reportFailure = { errors.add(it) })
        val home = refreshes.start("home") { awaitCancellation() }
        refreshes.start("library") { error("offline") }.join()
        assertEquals(1, errors.size)
        assertEquals(setOf("home"), refreshes.active.value)
        refreshes.start("library") {}.join()
        assertEquals(setOf("home"), refreshes.active.value)
        home.cancelAndJoin()
        assertTrue(refreshes.active.value.isEmpty())
    }

    @Test
    fun `timeout releases spinner even when provider is still unwinding`() = runTest {
        val errors = mutableListOf<Exception>()
        val providerFinishes = CompletableDeferred<Unit>()
        val refreshes = FeedRefreshes<String>(this, timeoutMs = 100, reportFailure = { errors.add(it) })
        refreshes.start("library") { withContext(NonCancellable) { providerFinishes.await() } }
        try {
            runCurrent()
            advanceTimeBy(100)
            runCurrent()
            assertTrue(refreshes.active.value.isEmpty())
            assertEquals(1, errors.size)
            refreshes.start("library") {}.join()
            assertTrue(refreshes.active.value.isEmpty())
        } finally {
            providerFinishes.complete(Unit)
        }
    }

    @Test
    fun `fast and cancelled gestures both complete so the UI can reset the puck`() = runTest {
        val refreshes = FeedRefreshes<String>(this) { throw AssertionError(it) }
        refreshes.start("library") {}.join()
        assertTrue(refreshes.active.value.isEmpty())
        refreshes.start("library") { awaitCancellation() }.cancelAndJoin()
        assertTrue(refreshes.active.value.isEmpty())
    }
}
