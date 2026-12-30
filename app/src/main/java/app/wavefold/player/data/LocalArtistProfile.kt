package app.wavefold.player.data

import app.wavefold.player.data.model.ArtistPage
import app.wavefold.player.data.model.isExactArtistMatch

/** Only public header metadata; no catalogue tracks, playback URLs or account actions. */
data class LocalArtistProfile(
    val thumbnailUrl: String?,
    val description: String?,
    val subscriberCountText: String?,
    val monthlyListenerCount: String?,
) {
    companion object {
        @JvmStatic
        fun fromLanding(wanted: String, page: ArtistPage): LocalArtistProfile? {
            if (page.name?.let { isExactArtistMatch(it, wanted) } != true) return null
            val profile = LocalArtistProfile(
                thumbnailUrl = page.thumbnailUrl?.takeIf { it.isNotBlank() && it.startsWith("https://") },
                description = page.description?.takeIf { it.isNotBlank() },
                subscriberCountText = page.subscriberCountText?.takeIf { it.isNotBlank() },
                monthlyListenerCount = page.monthlyListenerCount?.takeIf { it.isNotBlank() },
            )
            return profile.takeIf {
                it.thumbnailUrl != null || it.description != null ||
                    it.subscriberCountText != null || it.monthlyListenerCount != null
            }
        }
    }
}
