package app.wavefold.player.data.listentogether

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal enum class PrivateApplyResult { APPLIED, NO_SNAPSHOT, NO_LOCAL_MATCH, BUFFERING_SHARED, STREAM_FAILED, NO_PLAYER }

/** Platform port only accepts validated states and resolves them against the local library. */
internal interface PrivateLocalPlayerPort {
    suspend fun capture(): PrivatePlaybackSnapshot?
    suspend fun apply(snapshot: PrivatePlaybackSnapshot): PrivateApplyResult
    suspend fun pauseOwnedPlayback() = Unit
    suspend fun playShared(track:HostedAudioStore.Track):Boolean=false
    suspend fun resumeShared(track:HostedAudioStore.Track):Boolean=false
    suspend fun controlShared(track:HostedAudioStore.Track,play:Boolean?,position:Long?):Boolean=false
    suspend fun clearShared()=Unit
}

/** Explicit host/guest tick. Keep network and expensive crypto off Android's main thread. */
internal class PrivatePlayerBinding(
    private val player: PrivateLocalPlayerPort,
    private val network: CoroutineDispatcher = Dispatchers.IO,
    private val monotonic:()->Long={System.nanoTime()/1_000_000L},
) {
    private val clock=RoomClockCorrection()
    fun resetGuestClock()=clock.reset()
    suspend fun hostTick(group: PrivatePlaybackGroup): PrivatePlaybackGroup.Delivery? {
        val state = player.capture() ?: return null // never send a stream ID/path
        return withContext(network) { group.publish(state) }
    }

    suspend fun pauseOwnedPlayback() = player.pauseOwnedPlayback()

    suspend fun guestTick(authenticatedGuest: PrivatePlaybackChannel.Guest): PrivateApplyResult {
        val sentAt=monotonic()
        val state = withContext(network) { authenticatedGuest.poll() } ?: return PrivateApplyResult.NO_SNAPSHOT
        val receivedAt=monotonic()
        return player.apply(clock.adjust(state,receivedAt,(receivedAt-sentAt).coerceAtLeast(0L)))
    }
}
