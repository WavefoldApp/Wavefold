package app.wavefold.player.playback

internal object AudioPlaybackPolicy {
    fun normalizationAllowed(enabled: Boolean, exclusiveOutput: Boolean, speakerBypass: Boolean, onSpeaker: Boolean): Boolean =
        enabled && !exclusiveOutput && !(speakerBypass && onSpeaker)

    /** A known release identity beats ambiguous title/artist spelling,
     * including compilations and deluxe editions sharing a display name. */
    fun preserveAlbum(
        mixAlbumTracks: Boolean,
        album: String?, albumArtist: String?, nextAlbum: String?, nextAlbumArtist: String?,
        albumIdentity: String? = null, nextAlbumIdentity: String? = null,
    ): Boolean {
        if (mixAlbumTracks) return false
        val first=albumIdentity?.takeIf { it.isNotBlank() }
        val second=nextAlbumIdentity?.takeIf { it.isNotBlank() }
        if(first!=null && second!=null)return first==second
        val title = album?.trim().orEmpty()
        val artist = albumArtist?.trim().orEmpty()
        return title.isNotEmpty() && artist.isNotEmpty() &&
            title.equals(nextAlbum?.trim(), ignoreCase = true) &&
            artist.equals(nextAlbumArtist?.trim(), ignoreCase = true)
    }
}
