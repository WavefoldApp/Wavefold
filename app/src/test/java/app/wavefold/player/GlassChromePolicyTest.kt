package app.wavefold.player

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import app.wavefold.player.ui.components.floatingtabbar.FloatingTabBarInlineBehavior
import app.wavefold.player.ui.components.floatingtabbar.FloatingTabBarScrollConnection
import app.wavefold.player.ui.components.GlassChromePolicy
import app.wavefold.player.ui.components.shouldUseLowCostScrollChrome
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GlassChromePolicyTest {
    @Test fun backdropAndEdgeOnlyRunForExplicitLiveGlass() {
        for (active in listOf(false, true))
            for (lightweight in listOf(false, true))
                for (reduced in listOf(false, true))
                    for (lowCost in listOf(false, true))
                        for (progressive in listOf(false, true)) {
                            val policy = GlassChromePolicy(active, lightweight, reduced, lowCost, progressive)
                            val live = active && !lightweight && !reduced
                            assertEquals(live, policy.capturePage)
                            assertEquals(live && progressive, policy.progressiveEdge)
                        }
    }

    @Test fun localTabsRespectExplicitFullGlass() {
        for (active in listOf(false, true))
            for (lightweight in listOf(false, true))
                for (reduced in listOf(false, true)) {
                    val regular = GlassChromePolicy(active, lightweight, reduced, false, true)
                    val localHome = GlassChromePolicy(active, lightweight, reduced, true, true)
                    assertTrue(localHome.foldOnScroll)
                    assertEquals(regular.foldOnScroll, localHome.foldOnScroll)
                    assertEquals(regular.capturePage, localHome.capturePage)
                    assertEquals(regular.progressiveEdge, localHome.progressiveEdge)
                    assertEquals(!localHome.capturePage, localHome.staticChrome)
                }
    }

    @Test fun normalThemeCompactsWithoutGlassOrBackdrop() {
        val policy = GlassChromePolicy(false, false, false, false, true)
        assertTrue(policy.useAdaptiveBar)
        assertTrue(policy.foldOnScroll)
        assertFalse(policy.capturePage)
        assertFalse(policy.progressiveEdge)
    }

    @Test fun lightweightDeviceListFoldsWithoutCapture() {
        val cheap = shouldUseLowCostScrollChrome(deviceMusicPage = true, mainTabVisible = false, youtubeEnabled = false)
        val policy = GlassChromePolicy(true, true, false, cheap, true)
        assertTrue(policy.foldOnScroll)
        assertFalse(policy.capturePage)
        assertFalse(policy.progressiveEdge)
    }

    @Test fun floatingBarFoldsDownAndExpandsUpWithoutConsumingScroll() {
        val chrome = FloatingTabBarScrollConnection(scrollThresholdPx = 50f)
        fun drag(y: Float) {
            assertEquals(Offset.Zero, chrome.onPreScroll(Offset(0f, y), NestedScrollSource.UserInput))
        }
        assertFalse(chrome.isInline)
        drag(-20f)
        assertFalse(chrome.isInline)
        drag(-35f)
        assertTrue(chrome.isInline)
        drag(30f)
        assertTrue(chrome.isInline)
        drag(25f)
        assertFalse(chrome.isInline)
    }

    @Test fun turningOffTheAnimationNeverEnablesOrDisablesBackdropCapture() {
        for (active in listOf(false, true))
            for (cheap in listOf(false, true)) {
                val on = GlassChromePolicy(active, false, false, cheap, true, compactBarOnScroll = true)
                val off = GlassChromePolicy(active, false, false, cheap, true, compactBarOnScroll = false)
                assertTrue(on.foldOnScroll)
                assertTrue(on.useAdaptiveBar)
                assertEquals(active, off.useAdaptiveBar)
                assertFalse(off.foldOnScroll)
                assertEquals(on.capturePage, off.capturePage)
                assertEquals(on.progressiveEdge, off.progressiveEdge)
            }
    }

    @Test fun fixedConnectionStaysExpandedInBothDirections() {
        val chrome = FloatingTabBarScrollConnection(
            scrollThresholdPx = 50f, inlineBehavior = FloatingTabBarInlineBehavior.Never,
        )
        for (y in listOf(-200f, 200f)) {
            assertEquals(Offset.Zero, chrome.onPreScroll(Offset(0f, y), NestedScrollSource.UserInput))
            assertFalse(chrome.isInline)
        }
    }

    @Test fun onlyLocalHomeAndDeviceDetailsForceTheCheaperSurface() {
        assertTrue(shouldUseLowCostScrollChrome(false, true, false))
        assertFalse(shouldUseLowCostScrollChrome(false, true, true))
        assertFalse(shouldUseLowCostScrollChrome(false, false, false))
        assertFalse(shouldUseLowCostScrollChrome(false, false, true))
        assertTrue(shouldUseLowCostScrollChrome(true, false, false))
        assertTrue(shouldUseLowCostScrollChrome(true, false, true))
    }
}
