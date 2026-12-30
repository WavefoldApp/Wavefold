package app.wavefold.player.playback

/** Temporary room audio must not be persisted or sent to external catalog services. */
internal object SharedRoomAudio {
    const val MEDIA_PREFIX="file://wavefold-room-audio/"
    fun isId(id:String?)=id?.startsWith(MEDIA_PREFIX)==true
}
