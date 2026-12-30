package app.wavefold.player.ui.player

import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import app.wavefold.player.sharedui.resources.Res
import app.wavefold.player.sharedui.resources.cancel
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import dev.chrisbanes.haze.HazeState
import org.jetbrains.compose.resources.stringResource

/** The player's existing bounded frost captures the view once, not every frame. */
@Composable
internal fun PlayerArtworkPreview(
    request: ImageRequest,
    title: String,
    hazeState: HazeState,
    onDismiss: () -> Unit,
) {
    val dismissLabel = stringResource(Res.string.cancel)
    BoxWithConstraints(
        Modifier.fillMaxSize()
            .playerMenuSurface(RectangleShape, hazeState, slabAlpha = .38f)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClickLabel = dismissLabel,
                onClick = onDismiss,
            ),
        contentAlignment = Alignment.Center,
    ) {
        val side = minOf(maxWidth - 24.dp, maxHeight - 100.dp, 760.dp).coerceAtLeast(1.dp)
        AsyncImage(
            model = request,
            contentDescription = title,
            modifier = Modifier.size(side).clip(RoundedCornerShape(24.dp)),
            contentScale = ContentScale.Fit,
        )
        IconButton(
            onClick = onDismiss,
            modifier = Modifier.align(Alignment.TopEnd).padding(top = 36.dp, end = 12.dp),
        ) {
            Icon(Icons.Rounded.Close, contentDescription = dismissLabel, tint = Color.White)
        }
    }
}
