package app.wavefold.player.playback

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MediaSessionAuthorizationTest {

    @Test
    fun `own app and system media controllers are allowed`() {
        assertTrue(isControllerAllowed("app.wavefold.player", "app.wavefold.player", false, false, false))
        assertTrue(isControllerAllowed("com.android.systemui", "app.wavefold.player", false, false, false))
        assertTrue(isControllerAllowed("com.google.android.projection.gearhead", "app.wavefold.player", false, false, false))
    }

    @Test
    fun `automotive and trusted controllers keep working`() {
        assertTrue(isControllerAllowed("vendor.car", "app.wavefold.player", false, true, false))
        assertTrue(isControllerAllowed("vendor.companion", "app.wavefold.player", false, false, true))
        assertTrue(isControllerAllowed("vendor.trusted", "app.wavefold.player", true, false, false))
    }

    @Test
    fun `an app granted media control by the user is allowed`() {
        // Dynamic Island / game-booster apps with notification access, which
        // Media3 reports as untrusted under package visibility.
        assertTrue(isControllerAllowed("app.island", "app.wavefold.player", false, false, false, mediaControlGranted = true))
    }

    @Test
    fun `an unknown third-party app is rejected`() {
        assertFalse(isControllerAllowed("com.example.malware", "app.wavefold.player", false, false, false))
    }
}
