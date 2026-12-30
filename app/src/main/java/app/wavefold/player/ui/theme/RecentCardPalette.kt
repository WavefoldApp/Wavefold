package app.wavefold.player.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance

/** Elevate only the featured history card above the tinted dark Home background. */
internal data class RecentCardPalette(val fill: Color, val outline: Color?)

internal fun recentCardPalette(background: Color, surface: Color, elevated: Color, foreground: Color): RecentCardPalette {
    if (background.luminance() >= 0.5f) return RecentCardPalette(surface, null)
    val fill = lerp(elevated, foreground, 0.09f)
    return RecentCardPalette(fill, lerp(fill, foreground, 0.22f))
}
