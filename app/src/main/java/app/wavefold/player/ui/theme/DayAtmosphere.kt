package app.wavefold.player.ui.theme

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.wavefold.player.data.settings.AppSettings
import app.wavefold.player.data.stats.WavefoldDayPart
import kotlinx.coroutines.delay
import java.time.LocalDate
import java.time.ZonedDateTime
import java.time.ZoneId

internal data class WavefoldDay(val date: LocalDate, val part: WavefoldDayPart, val zone: ZoneId)

private fun currentDay(): WavefoldDay = ZonedDateTime.now().let {
    WavefoldDay(it.toLocalDate(), WavefoldDayPart.atHour(it.hour), it.zone)
}

/** No background polling: refresh at resume and minute boundaries while visible. */
@Composable
internal fun rememberWavefoldDay(): WavefoldDay {
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    var moment by remember { mutableStateOf(currentDay()) }
    LaunchedEffect(lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                moment = currentDay()
                delay(60_000L - System.currentTimeMillis() % 60_000L)
            }
        }
    }
    return moment
}

internal val LocalDayAtmosphere = staticCompositionLocalOf { Color.Transparent }

@Composable
internal fun rememberDayTint(): Color {
    val enabled by AppSettings.dayAtmosphere.collectAsStateWithLifecycle()
    val reduced by AppSettings.reduceAnimation.collectAsStateWithLifecycle()
    val day = rememberWavefoldDay()
    val target = if (!enabled) Color.Transparent else when (day.part) {
        WavefoldDayPart.DAWN -> Color(0xFF65558D)
        WavefoldDayPart.MORNING -> Color(0xFFD89B63)
        WavefoldDayPart.AFTERNOON -> Color(0xFF72B6B8)
        WavefoldDayPart.NIGHT -> Color(0xFF666BBA)
    }
    val tint by animateColorAsState(target, tween(if (reduced) 0 else 1600), label = "day atmosphere")
    return tint
}

/** Small amounts of color preserve light/dark contrast and existing foregrounds. */
internal fun dayBlend(base: Color, tint: Color, amount: Float): Color =
    lerp(base, tint.copy(alpha = 1f), amount * tint.alpha)

@Composable
internal fun wavefoldPageBrush(): Brush {
    val base = MaterialTheme.colorScheme.background
    val tint = LocalDayAtmosphere.current
    return remember(base, tint) {
        Brush.verticalGradient(listOf(dayBlend(base, tint, 0.17f), dayBlend(base, tint, 0.06f), base))
    }
}
