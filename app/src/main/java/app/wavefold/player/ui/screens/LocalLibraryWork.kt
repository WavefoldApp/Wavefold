package app.wavefold.player.ui.screens

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Equality of a MediaStore snapshot is cheap; the same list is shared across screens. */
internal class LocalSnapshotIdentity(private val snapshot: Any) {
    override fun equals(other: Any?): Boolean =
        other is LocalSnapshotIdentity && snapshot === other.snapshot

    override fun hashCode(): Int = System.identityHashCode(snapshot)
}

/** Do not display the result of a previous query, tab, or source snapshot. */
@Composable
internal fun <T : Any> localBackgroundValue(
    vararg inputs: Any?,
    calculate: suspend () -> T,
): T? {
    val result = remember(inputs.asList()) { mutableStateOf<T?>(null) }
    LaunchedEffect(result) {
        result.value = withContext(Dispatchers.Default) { calculate() }
    }
    return result.value
}

/**
 * Recalculate a displayed collection on Default without replacing its rows
 * with a spinner during metadata-only refreshes. Changing the actual source,
 * query, or explicit-filter policy creates a new scope and drops stale data.
 * A cancelled older calculation can never publish over the newer result.
 */
@Composable
internal fun <T : Any> localBackgroundValueRetained(
    scope: Any?,
    vararg inputs: Any?,
    calculate: suspend () -> T,
): T? {
    val result = remember(scope) { mutableStateOf<T?>(null) }
    LaunchedEffect(scope, inputs.asList()) {
        result.value = withContext(Dispatchers.Default) { calculate() }
    }
    return result.value
}
