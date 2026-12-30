package app.wavefold.player.data

import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.delay
import kotlin.coroutines.cancellation.CancellationException

/** Automatic, bounded traversal shared by foreground/import and host tests.
 * The quick pass visits all releases before the slower edition resolution.
 * 0: quick new; 1: deep new; 2: unresolved; 3: revalidate confirmed.
 * Retry a failed batch without restarting the entire catalogue. */
internal object LocalCatalogueScanPlan {
    data class Progress(val phase:Int,val visited:Int)

    suspend fun <T,K> walk(
        songs:List<T>,
        groupKey:(T)->K,
        isOnline:()->Boolean,
        waitMs:()->Long?,
        scan:suspend (List<T>,Int)->Unit,
        onError:(Exception)->Unit={},
        onBatch:(Progress)->Unit={},
        pause:suspend(Long)->Unit={delay(it)}
    ) {
        // Preserve import order within the group; split oversized releases.
        val groups=songs.groupBy(groupKey).values
        for(phase in 0..3) {
            var visited=0
            for(group in groups) {
                for(batch in group.chunked(64)) {
                    currentCoroutineContext().ensureActive()
                    if(!isOnline())return
                    for(attempt in 0..1) {
                        waitMs()?.let { pause(it.coerceAtLeast(1000L)) }
                        if(!isOnline())return
                        try {
                            scan(batch,phase)
                            if(waitMs()==null)break
                        } catch(e:CancellationException){throw e}
                        catch(e:Exception){onError(e)}
                    }
                    visited+=batch.size
                    onBatch(Progress(phase,visited))
                }
            }
        }
    }
}
