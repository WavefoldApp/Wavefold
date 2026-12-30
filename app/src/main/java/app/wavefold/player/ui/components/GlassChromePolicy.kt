package app.wavefold.player.ui.components

import androidx.compose.runtime.staticCompositionLocalOf
internal val LocalConstrainedUi = staticCompositionLocalOf { false }

/** Keep the visual cost of glass separate from the scroll gesture of the navigation controls. */
internal class GlassChromePolicy(
    glassActive: Boolean,
    lightweight: Boolean,
    reducedBlur: Boolean,
    lowCostSurface: Boolean,
    progressive: Boolean,
    compactBarOnScroll: Boolean = true,
) {
    // An explicit full-glass choice must work on every tab, even local and low-RAM devices.
    // Only the user-facing performance/reduced-blur settings disable live capture.
    val capturePage = glassActive && !lightweight && !reducedBlur
    val staticChrome = lowCostSurface && !capturePage
    // Compact and expanded are layout states, not glass render modes.
    val foldOnScroll = compactBarOnScroll
    val useAdaptiveBar = glassActive || foldOnScroll
    val progressiveEdge = capturePage && progressive
}

/** Local Home and device lists avoid live capture; other destinations keep their setting. */
internal fun shouldUseLowCostScrollChrome(
    deviceMusicPage: Boolean,
    mainTabVisible: Boolean,
    youtubeEnabled: Boolean,
): Boolean = deviceMusicPage || (mainTabVisible && !youtubeEnabled)
