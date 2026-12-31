package app.wavefold.player

/**
 * The active launcher is a convenience entry point, never the player itself.
 * A legacy platform may fail halfway through a sequence: enable and verify
 * the replacement before removing any other entry. Always keep the previous
 * entry on a failed read/enable; repair a missing entry on the next attempt.
 */
internal object LauncherAliasTransition {
    fun <T> apply(
        desired: T,
        readEnabled: () -> Set<T>,
        setEnabled: (T, Boolean) -> Unit,
        atomic: ((Map<T, Boolean>) -> Unit)? = null,
    ): Boolean = try {
        val original = readEnabled()
        if (original == setOf(desired)) true
        else {
            val changes = linkedMapOf<T, Boolean>()
            if (desired !in original) changes[desired] = true
            original.filterNot { it == desired }.forEach { changes[it] = false }
            if (atomic != null) {
                atomic(changes)
            } else {
                if (desired !in original) setEnabled(desired, true)
                // A launcher/OEM may silently refuse a mutation. Never turn
                // off the old aliases until the replacement really exists.
                if (desired in readEnabled()) {
                    original.filterNot { it == desired }.forEach { setEnabled(it, false) }
                }
            }
            readEnabled() == setOf(desired)
        }
    } catch (_: RuntimeException) {
        false
    }
}
