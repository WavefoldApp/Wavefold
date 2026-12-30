package app.wavefold.player.ui

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/**
 * All start and completion calls are confined to the view-model dispatcher.
 * A timeout stops waiting even when a repository is slow to acknowledge
 * cancellation, so a feed can always be refreshed again.
 */
internal class FeedRefreshes<F>(
    private val scope: CoroutineScope,
    private val timeoutMs: Long = 15_000L,
    private val reportFailure: (Exception) -> Unit,
) {
    private val jobs = mutableMapOf<F, Job>()
    private val _active = MutableStateFlow(emptySet<F>())
    val active = _active.asStateFlow()

    fun start(feed: F, refresh: suspend () -> Unit): Job {
        jobs[feed]?.let { return it }
        val job = scope.launch(start = CoroutineStart.LAZY) {
            // Sibling of the waiter, not its child: join can time out even if
            // some of the invalidated work is still unwinding on IO.
            val work = scope.launch(start = CoroutineStart.LAZY) {
                try {
                    refresh()
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (failure: Exception) {
                    reportFailure(failure)
                }
            }
            try {
                val completed = withTimeoutOrNull(timeoutMs) { work.join(); true }
                if (completed != true) reportFailure(IllegalStateException("Timed out refreshing $feed"))
            } finally {
                if (!work.isCompleted) work.cancel()
            }
        }
        jobs[feed] = job
        _active.value = _active.value + feed
        job.invokeOnCompletion {
            jobs.remove(feed)
            _active.value = _active.value - feed
        }
        job.start()
        return job
    }
}
