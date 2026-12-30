package app.wavefold.player.playback

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OnlineVersionPolicyTest {
    @Test fun localModeNeverOffersCatalogueConversion() {
        assertFalse(canSwitchOnlineVersion(false, null))
        assertFalse(canSwitchOnlineVersion(false, "content://music/42"))
    }

    @Test fun filesAndDownloadsDoNotOfferCatalogueConversionEvenInOnlineMode() {
        for (uri in listOf("file:///Music/song.flac", "content://media/audio/7", "https://server.local/audio.flac")) {
            assertFalse(canSwitchOnlineVersion(true, uri))
        }
    }

    @Test fun streamingTracksStillOfferCatalogueConversionInOnlineMode() {
        assertTrue(canSwitchOnlineVersion(true, null))
    }
}
