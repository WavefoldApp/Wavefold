package com.music.bitchord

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
        assertEquals(listOf(AppIcon.Default, AppIcon.Monochrome), appIconsByGroup.getValue(AppIconGroup.STANDARD))
        assertEquals(7, appIconsByGroup.getValue(AppIconGroup.GRADIENTS).size)
        assertEquals(17, appIconsByGroup.getValue(AppIconGroup.GLASS).size)
        assertEquals(18, appIconsByGroup.getValue(AppIconGroup.EXTRAS).size)
    }
}
