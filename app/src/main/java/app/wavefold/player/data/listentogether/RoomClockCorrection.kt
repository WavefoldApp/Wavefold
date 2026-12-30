package app.wavefold.player.data.listentogether

import kotlin.math.abs

/**
 * Estimate relative packet age from authenticated host monotonic timestamps.
 * Clock origins can differ arbitrarily; never subtract wall clocks. Minimum
 * observed transit absorbs origin offset, and RTT/2 estimates its remaining
 * one-way component. This is bounded jitter compensation, not exact network time.
 */
internal class RoomClockCorrection {
    private var minimumTransit:Long?=null
    private var baselineHalfRtt=0L
    private var lastHost:Long?=null
    fun reset() { minimumTransit=null;baselineHalfRtt=0L;lastHost=null }

    fun adjust(snapshot:PrivatePlaybackSnapshot,receivedAtMs:Long,rttMs:Long):PrivatePlaybackSnapshot {
        val capture=snapshot.capturedAtMs ?: return snapshot
        if (!snapshot.shared || receivedAtMs<0L) return snapshot
        if(lastHost?.let{capture<it}==true)reset()
        lastHost=capture
        val transit=receivedAtMs-capture
        val best=minimumTransit?.let{minOf(it,transit)} ?: transit
        // A long suspend or route change invalidates the prior estimate.
        val skew=(transit-best).coerceAtLeast(0L)
        if(minimumTransit==null || transit<minimumTransit!! || skew>15_000L) {
            minimumTransit=transit
            baselineHalfRtt=(rttMs/2).coerceIn(0L,1500L)
        } else if(transit==minimumTransit) {
            baselineHalfRtt=minOf(baselineHalfRtt,(rttMs/2).coerceIn(0L,1500L))
        }
        if(!snapshot.playing)return snapshot
        val correction=((transit-(minimumTransit ?: transit)).coerceIn(0L,2500L)+
            baselineHalfRtt).coerceAtMost(3000L)
        return snapshot.copy(positionMs=(snapshot.positionMs+correction)
            .coerceAtMost(PrivatePlaybackSnapshot.MAX_POSITION_MS))
    }
}

/** Avoid audible seek oscillation caused by a single delayed Tor packet. */
internal class RoomDriftPolicy {
    private var lastDirection=0
    private var streak=0
    fun reset(){lastDirection=0;streak=0}

    fun shouldSeek(actual:Long,target:Long,playing:Boolean):Boolean {
        val diff=target-actual
        val magnitude=abs(diff)
        if(!playing){ reset();return magnitude>100L }
        if(magnitude>=2000L){ reset();return true }
        if(magnitude<220L){reset();return false}
        val direction=if(diff>0)1 else -1
        streak=if(direction==lastDirection)streak+1 else 1
        lastDirection=direction
        val required=if(magnitude>=650L)2 else 3
        return (streak>=required).also{if(it) reset()}
    }
}
