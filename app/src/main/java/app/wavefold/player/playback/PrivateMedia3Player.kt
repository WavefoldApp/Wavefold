package app.wavefold.player.playback
/** Removed player binding: existing local player callbacks are harmless no-ops. */
internal object PrivateRoomPlaybackRuntime {
    fun notifyHostPlaybackChanged()=Unit
    fun detach()=Unit
}
