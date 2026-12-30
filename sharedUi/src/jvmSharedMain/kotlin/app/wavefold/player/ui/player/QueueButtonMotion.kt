package app.wavefold.player.ui.player

/** Horizontal offset from the right-aligned action slot, driven by queue travel. */
internal fun queueButtonOffset(rest: Float, center: Float, progress: Float): Float =
    rest + (center - rest) * progress.coerceIn(0f, 1f)
