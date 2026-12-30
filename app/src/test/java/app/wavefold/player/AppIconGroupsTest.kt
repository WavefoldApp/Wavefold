package app.wavefold.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AppIconGroupsTest {
    @Test
    fun eachLauncherAliasAppearsExactlyOnce() {
        val shown = AppIconGroup.entries.flatMap { appIconsByGroup.getValue(it) }
        assertEquals(AppIcon.entries.size, shown.map { it.alias }.toSet().size)
        assertEquals(AppIcon.entries.size, shown.size)
        assertTrue(AppIconGroup.entries.all { appIconsByGroup.getValue(it).isNotEmpty() })
    }

    @Test
    fun groupingKeepsOriginalAndGlassVariantsSeparate() {
        assertEquals(listOf(AppIcon.Default, AppIcon.Monochrome),
            appIconsByGroup.getValue(AppIconGroup.STANDARD).take(2))
        assertEquals(AppIconGroup.STANDARD, AppIcon.PaletteGraphite.group)
        assertEquals(AppIconGroup.GRADIENTS, AppIcon.PaletteLagoon.group)
        assertEquals(AppIconGroup.GRADIENTS, AppIcon.EncaixeFigoEVinho.group)
        assertEquals(AppIconGroup.GLASS, AppIcon.LiquidGlass.group)
        assertEquals(AppIconGroup.GLASS, AppIcon.EncaixeVidroChampanhe.group)
        assertEquals(AppIconGroup.EXTRAS, AppIcon.NeonSilver.group)
        assertEquals(AppIconGroup.ANNIVERSARY, AppIcon.Anniversary01.group)
        assertEquals(AppIconGroup.ANNIVERSARY, AppIcon.SeasonChristmas.group)
        assertTrue(AppIcon.entries.filter { it.isSeasonal || it.anniversaryYear != null }
            .all { it.group == AppIconGroup.ANNIVERSARY })
    }
}
