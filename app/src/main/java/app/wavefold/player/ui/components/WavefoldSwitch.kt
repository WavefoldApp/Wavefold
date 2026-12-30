package app.wavefold.player.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import app.wavefold.player.ui.haptics.Haptic
import app.wavefold.player.ui.haptics.rememberHaptics

/** Compact, theme-aware switch with a circular thumb and a full touch target.
 * A null callback leaves the parent row in charge of the toggle.
 */
@Composable
fun WavefoldSwitch(
    checked: Boolean,
    onCheckedChange: ((Boolean) -> Unit)?,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val scheme = MaterialTheme.colorScheme
    val position by animateFloatAsState(
        targetValue = if (checked) 1f else 0f,
        animationSpec = tween(150),
        label = "wavefoldSwitchThumb",
    )
    val track by animateColorAsState(
        targetValue = if (checked) scheme.primary else scheme.onSurface.copy(alpha = 0.10f),
        animationSpec = tween(150),
        label = "wavefoldSwitchTrack",
    )
    val outline by animateColorAsState(
        targetValue = if (checked) scheme.primary else scheme.outline,
        animationSpec = tween(150),
        label = "wavefoldSwitchOutline",
    )
    val thumb by animateColorAsState(
        targetValue = if (checked) scheme.onPrimary else scheme.onSurfaceVariant,
        animationSpec = tween(150),
        label = "wavefoldSwitchInk",
    )
    val ltr = LocalLayoutDirection.current == LayoutDirection.Ltr
    val haptics = rememberHaptics()
    // A restored or newly composed setting must not vibrate.
    var settled by remember { mutableStateOf(false) }
    LaunchedEffect(checked) {
        if (settled && enabled) haptics.play(if (checked) Haptic.ToggleOn else Haptic.ToggleOff)
        settled = true
    }

    Box(
        modifier = modifier
            .alpha(if (enabled) 1f else 0.45f)
            .then(
                if (onCheckedChange != null) {
                    Modifier.size(48.dp).toggleable(
                        value = checked,
                        enabled = enabled,
                        role = Role.Switch,
                        onValueChange = onCheckedChange,
                    )
                } else Modifier.size(TrackWidth, TrackHeight),
            ),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier.size(TrackWidth, TrackHeight)
                .background(track, CircleShape)
                .border(1.dp, outline, CircleShape),
            contentAlignment = Alignment.CenterStart,
        ) {
            Box(
                Modifier.graphicsLayer {
                    val travel = (TrackWidth - ThumbSize - ThumbPadding * 2).toPx()
                    val x = ThumbPadding.toPx() + travel * position
                    translationX = if (ltr) x else -x
                }
                    .size(ThumbSize)
                    .background(thumb, CircleShape),
            )
        }
    }
}

private val TrackWidth = 42.dp
private val TrackHeight = 24.dp
private val ThumbSize = 16.dp
private val ThumbPadding = 4.dp
