package app.wavefold.player

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import app.wavefold.player.ui.theme.recentCardPalette
import org.junit.Assert.*
import org.junit.Test

class RecentCardPaletteTest {
    private fun contrast(a: Color, b: Color): Float {
        val l = a.luminance()
        val r = b.luminance()
        return (maxOf(l, r) + .05f) / (minOf(l, r) + .05f)
    }

    @Test fun darkCardRemainsDistinctAcrossAllDayAtmospheres() {
        val base = Color(0xFF161217)
        val surface = Color(0xFF251E24)
        val elevated = Color(0xFF3A3037)
        val foreground = Color(0xFFFFF5EF)
        for (tint in listOf(base, Color(0xFF65558D), Color(0xFFD89B63), Color(0xFF72B6B8), Color(0xFF666BBA))) {
            val bg = lerp(base, tint, .04f)
            val palette = recentCardPalette(bg, lerp(surface, tint, .06f), lerp(elevated, tint, .08f), foreground)
            val outline = requireNotNull(palette.outline)
            for (page in listOf(bg, lerp(bg, tint, .06f), lerp(bg, tint, .17f))) {
                assertTrue("card should be brighter than page", palette.fill.luminance() > page.luminance())
                assertTrue("outline should separate from page", contrast(outline, page) >= 2f)
            }
            assertTrue("title remains legible", contrast(foreground, palette.fill) >= 4.5f)
            assertTrue("secondary text remains legible", contrast(Color(0xFFD1C2C7), palette.fill) >= 4.5f)
            assertTrue("accent remains legible", contrast(Color(0xFFFF7787), palette.fill) >= 3f)
        }
    }

    @Test fun lightCardRetainsItsOriginalSurface() {
        val surface = Color(0xFFF3E8DF)
        val result = recentCardPalette(Color(0xFFFAF3EA), surface, Color(0xFFE9DCD5), Color(0xFF21191C))
        assertEquals(surface, result.fill)
        assertNull(result.outline)
    }
}
