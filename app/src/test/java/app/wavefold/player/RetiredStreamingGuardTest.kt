package app.wavefold.player

import app.wavefold.player.data.RetiredMusicServices
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Ensure old streaming integrations cannot regain network access after retirement. */
class RetiredStreamingGuardTest {
    @Test
    fun `all former Spotify login playback and image hosts are blocked`() {
        assertFalse(RetiredMusicServices.spotifyAvailable)
        listOf("open.spotify.com", "accounts.spotify.com", "api.spotify.com",
            "SPOTIFY.COM.", "i.scdn.co", "image-cdn.spotifycdn.com", "spotifycdn.net",
            "spotify.link", "spoti.fi", "p.pscdn.co").forEach { host ->
            assertTrue(host, RetiredMusicServices.blocks(host))
        }
    }

    @Test
    fun `only real retired domains are blocked and official updates stay reachable`() {
        assertFalse(RetiredMusicServices.youtubeAvailable)
        listOf("music.youtube.com", "rr1---sn-example.googlevideo.com", "youtubei.googleapis.com").forEach { host ->
            assertTrue(host, RetiredMusicServices.blocks(host))
        }
        listOf("open.spotify.com.evil.example", "notspotify.com", "notyoutube.com",
            "github.com", "api.github.com", "release-assets.githubusercontent.com",
            "discord.com", "localhost", "example.org").forEach { host ->
            assertFalse(host, RetiredMusicServices.blocks(host))
        }
    }
}
