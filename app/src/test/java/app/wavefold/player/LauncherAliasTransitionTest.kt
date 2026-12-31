package app.wavefold.player

import org.junit.Assert.*
import org.junit.Test

class LauncherAliasTransitionTest {
    private class Launcher(var active: MutableSet<String> = mutableSetOf("normal")) {
        val steps = mutableListOf<Pair<String, Boolean>>()
        var failEnable = false
        var silentEnable = false
        var failDisable = false
        fun read(): Set<String> = active.toSet()
        fun write(name: String, enabled: Boolean) {
            steps += name to enabled
            if (enabled && failEnable || !enabled && failDisable) error("platform rejected mutation")
            if (enabled && !silentEnable) active.add(name)
            if (!enabled) active.remove(name)
            assertTrue("a working entry must remain", active.isNotEmpty())
        }
    }
    @Test fun sequentialSwitchEnablesBeforeDisabling() {
        val launcher = Launcher()
        assertTrue(LauncherAliasTransition.apply("festive", launcher::read, launcher::write))
        assertEquals(listOf("festive" to true, "normal" to false), launcher.steps)
    }
    @Test fun failedEnableKeepsOldAlias() {
        val launcher = Launcher().apply { failEnable = true }
        assertFalse(LauncherAliasTransition.apply("festive", launcher::read, launcher::write))
        assertEquals(setOf("normal"), launcher.active)
    }
    @Test fun silentlyIgnoredEnableKeepsOldAlias() {
        val launcher = Launcher().apply { silentEnable = true }
        assertFalse(LauncherAliasTransition.apply("festive", launcher::read, launcher::write))
        assertEquals(listOf("festive" to true), launcher.steps)
        assertEquals(setOf("normal"), launcher.active)
    }
    @Test fun interruptedDisableIsSafeAndRetried() {
        val launcher = Launcher().apply { failDisable = true }
        assertFalse(LauncherAliasTransition.apply("festive", launcher::read, launcher::write))
        assertEquals(setOf("normal", "festive"), launcher.active)
        launcher.failDisable = false
        assertTrue(LauncherAliasTransition.apply("festive", launcher::read, launcher::write))
        assertEquals(setOf("festive"), launcher.active)
    }
    @Test fun atomicSwitchAndRestoreNormal() {
        val launcher = Launcher()
        val batches = mutableListOf<Map<String, Boolean>>()
        val atomic: (Map<String, Boolean>) -> Unit = { changes ->
            batches += changes.toMap()
            launcher.active = (launcher.active + changes.filterValues { it }.keys -
                changes.filterValues { !it }.keys).toMutableSet()
            assertTrue(launcher.active.isNotEmpty())
        }
        assertTrue(LauncherAliasTransition.apply("festive", launcher::read, launcher::write, atomic))
        assertTrue(LauncherAliasTransition.apply("normal", launcher::read, launcher::write, atomic))
        assertEquals(setOf("normal"), launcher.active)
        assertEquals(2, batches.size)
        assertTrue(launcher.steps.isEmpty())
    }
    @Test fun atomicFailureKeepsOriginal() {
        val launcher = Launcher()
        assertFalse(LauncherAliasTransition.apply("festive", launcher::read, launcher::write) { error("rejected") })
        assertEquals(setOf("normal"), launcher.active)
        assertTrue(launcher.steps.isEmpty())
    }
    @Test fun noOpCreatesNoMutations() {
        val launcher = Launcher()
        assertTrue(LauncherAliasTransition.apply("normal", launcher::read, launcher::write))
        assertTrue(launcher.steps.isEmpty())
    }
    @Test fun recoverEmptySet() {
        val launcher = Launcher(mutableSetOf())
        assertTrue(LauncherAliasTransition.apply("normal", launcher::read, launcher::write))
        assertEquals(setOf("normal"), launcher.active)
    }
    @Test fun failedReadNeverWrites() {
        val launcher = Launcher()
        assertFalse(LauncherAliasTransition.apply("festive", { error("read failed") }, launcher::write))
        assertTrue(launcher.steps.isEmpty())
    }
}
