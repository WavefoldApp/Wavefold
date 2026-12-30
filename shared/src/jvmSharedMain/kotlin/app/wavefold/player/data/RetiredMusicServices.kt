package app.wavefold.player.data

import java.util.Locale

/**
 * Built-in streaming integrations retired from Wavefold. The rule is not a
 * preference: old settings, imported backup records and stale links cannot
 * re-enable these providers. Other optional integrations remain independent.
 */
object RetiredMusicServices {
    const val youtubeAvailable = false
    const val spotifyAvailable = false

    private val domains = listOf(
        "youtube.com", "youtu.be", "youtubei.googleapis.com", "youtube.googleapis.com",
        "youtube-nocookie.com", "googlevideo.com", "ytimg.com", "ggpht.com",
        "yt3.googleusercontent.com",
        "spotify.com", "spotifycdn.com", "spotifycdn.net", "scdn.co", "pscdn.co",
        "spotify.link", "spoti.fi",
    )

    fun blocks(host: String): Boolean {
        val name = host.lowercase(Locale.ROOT).trimEnd('.')
        return domains.any { name == it || name.endsWith(".$it") }
    }
}
