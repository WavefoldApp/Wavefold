package app.wavefold.player.data.listentogether

import java.io.IOException
import java.security.GeneralSecurityException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Lifecycle-owned scheduler for an explicitly authorized room. It has no discovery,
 * fallback, account, or intent entry point. An authenticated invite determines the guest
 * connection. Do not invoke from normal playback until the production gate is validated.
 */
internal class PrivateRoomSync(
    private val scope: CoroutineScope,
    private val binding: PrivatePlayerBinding,
    private val nowMs: () -> Long,
) {
    internal enum class Status { INACTIVE, HOSTING, DEGRADED, CONNECTING, FOLLOWING, BUFFERING_SHARED, STREAM_FAILED, NO_LOCAL_TRACK, OFFLINE, UNVERIFIED }

    private var job: Job? = null
    private val hostWake=Channel<Unit>(Channel.CONFLATED)
    private var hostActive=false
    fun notifyHostPlaybackChanged(){if(hostActive)hostWake.trySend(Unit)}
    private val mutableStatus = MutableStateFlow(Status.INACTIVE)
    val status = mutableStatus.asStateFlow()

    // Main-thread owner only; all network work is in binding's IO dispatcher.
    fun startHost(group: PrivatePlaybackGroup) {
        stop()
        hostActive=true
        mutableStatus.value = Status.HOSTING
        job = scope.launch {
            while (isActive) {
                try {
                    val delivery = binding.hostTick(group)
                    mutableStatus.value = if (delivery?.failed?.isNotEmpty() == true) Status.DEGRADED else Status.HOSTING
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: GeneralSecurityException) {
                    mutableStatus.value = Status.UNVERIFIED
                    return@launch
                } catch (_: IOException) {
                    mutableStatus.value = Status.OFFLINE
                }
                // Send the newest state only after the previous bounded fan-out completed.
                // Immediate wake for play/pause/seek/track changes; cap bursts
                // and retain the idle signed heartbeat for reconnects.
                if(withTimeoutOrNull(650L){hostWake.receive()}!=null)delay(125L)
            }
        }
    }

    fun startGuest(guest: PrivatePlaybackChannel.Guest) {
        stop()
        mutableStatus.value = Status.CONNECTING
        binding.resetGuestClock()
        job = scope.launch {
            var lastAuthenticated = nowMs()
            var ownedPlayback = false
            var pausedForGap = false
            var backoff = 250L
            // The network coroutine can spend 20 seconds in a slow Tor
            // request. Pause stale room audio independently of that request.
            val watchdog = launch {
                while (isActive) {
                    delay(1_000)
                    if (ownedPlayback && !pausedForGap && nowMs() - lastAuthenticated >= 12_000L) {
                        pausedForGap = true
                        binding.pauseOwnedPlayback()
                        mutableStatus.value = Status.OFFLINE
                    }
                }
            }
            try {
                while (isActive) {
                    try {
                        when (binding.guestTick(guest)) {
                            PrivateApplyResult.APPLIED -> {
                                lastAuthenticated = nowMs()
                                ownedPlayback = true
                                pausedForGap = false
                                mutableStatus.value = Status.FOLLOWING
                            }
                            PrivateApplyResult.BUFFERING_SHARED -> {
                                lastAuthenticated=nowMs()
                                // A streaming decoder may be buffering but already owns the player.
                                // The watchdog must still pause it if authenticated snapshots stop.
                                ownedPlayback=true
                                mutableStatus.value=Status.BUFFERING_SHARED
                            }
                            PrivateApplyResult.STREAM_FAILED -> {
                                lastAuthenticated=nowMs()
                                ownedPlayback=true
                                pausedForGap=false
                                mutableStatus.value=Status.STREAM_FAILED
                            }
                            PrivateApplyResult.NO_LOCAL_MATCH -> {
                                lastAuthenticated = nowMs()
                                ownedPlayback = false
                                mutableStatus.value = Status.NO_LOCAL_TRACK
                            }
                            PrivateApplyResult.NO_PLAYER -> {
                                lastAuthenticated = nowMs()
                                ownedPlayback = false
                                mutableStatus.value = Status.CONNECTING
                            }
                            PrivateApplyResult.NO_SNAPSHOT -> Unit
                        }
                        backoff = 250L
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (_: GeneralSecurityException) {
                        if (ownedPlayback) binding.pauseOwnedPlayback()
                        mutableStatus.value = Status.UNVERIFIED
                        return@launch
                    } catch (_: IOException) {
                        mutableStatus.value = Status.OFFLINE
                        backoff = (backoff * 2).coerceAtMost(8_000)
                    }
                    delay(backoff)
                }
            } finally { watchdog.cancel() }
        }
    }

    // Stop polling immediately. The UI must explicitly close/remove the host membership,
    // and decide whether to restore the participant's personal playback queue.
    fun stop() {
        hostActive=false
        while(hostWake.tryReceive().isSuccess){}
        job?.cancel()
        job = null
        mutableStatus.value = Status.INACTIVE
    }
}
