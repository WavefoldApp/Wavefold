package app.wavefold.player.data.spotify

import app.wavefold.player.data.RetiredMusicServices
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Replaced obsolete online playlist parser tests with the retirement invariant. */
class SpotifyLibraryTest {
    @Test fun serviceRemainsRetired() {
        assertFalse(RetiredMusicServices.spotifyAvailable)
        listOf("open.spotify.com","SPOTIFY.COM.","i.scdn.co","spotify.link","spoti.fi").forEach {
            assertTrue(RetiredMusicServices.blocks(it),it)
        }
        assertFalse(RetiredMusicServices.blocks("notspotify.com"))
        assertFalse(RetiredMusicServices.blocks("example.org"))
    }
}
