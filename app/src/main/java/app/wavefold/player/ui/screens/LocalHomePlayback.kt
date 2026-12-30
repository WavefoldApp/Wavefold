package app.wavefold.player.ui.screens

/** Local file identity wins over matched catalogue identifiers when both are known. */
internal fun localHomeTrackIsPlaying(
    trackId: String,
    trackUri: String?,
    currentTrackId: String?,
    currentTrackUri: String?,
    isPlaying: Boolean,
): Boolean {
    if (!isPlaying || currentTrackId.isNullOrBlank()) return false
    if (!trackUri.isNullOrBlank() && !currentTrackUri.isNullOrBlank()) {
        return trackUri == currentTrackUri
    }
    return trackId == currentTrackId
}
