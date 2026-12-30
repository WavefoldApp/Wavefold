package app.wavefold.player.playback

/** No periodic notification updates when no time-varying lyrics can be displayed. */
internal fun notificationLyricsTickNeeded(enabled: Boolean, playing: Boolean, inCar: Boolean, hasTimedLyrics: Boolean): Boolean =
    enabled && playing && !inCar && hasTimedLyrics
