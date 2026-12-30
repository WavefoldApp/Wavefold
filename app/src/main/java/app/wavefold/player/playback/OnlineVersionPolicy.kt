package app.wavefold.player.playback

/** Alternate audio/video versions are online catalogue lookups, not file conversions. */
internal fun canSwitchOnlineVersion(youtubeEnabled: Boolean, localUri: String?): Boolean =
    youtubeEnabled && localUri == null
