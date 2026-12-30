package app.wavefold.player

import android.content.Intent
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Explicit, navigation-only intents from the Android launcher. */
internal object WavefoldLauncherShortcut {
    enum class Target { SEARCH, LIBRARY, LIKED, HISTORY }
    private val _pending = MutableStateFlow<Target?>(null)
    val pending = _pending.asStateFlow()
    fun consume(intent: Intent?): Boolean {
        val target = when (intent?.action) {
            "app.wavefold.player.shortcut.SEARCH" -> Target.SEARCH
            "app.wavefold.player.shortcut.LIBRARY" -> Target.LIBRARY
            "app.wavefold.player.shortcut.LIKED" -> Target.LIKED
            "app.wavefold.player.shortcut.HISTORY" -> Target.HISTORY
            else -> return false
        }
        _pending.value = target
        return true
    }
    fun handled(target: Target) { _pending.compareAndSet(target, null) }
}
