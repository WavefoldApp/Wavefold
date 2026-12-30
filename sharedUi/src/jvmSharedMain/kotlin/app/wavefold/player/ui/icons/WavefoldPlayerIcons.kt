package app.wavefold.player.ui.icons

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp

/** Symbols specific to Wavefold's player. Their tint follows the player chrome. */
object WavefoldPlayerIcons {
    /**
     * Three filled people, matching the group motif from Settings, with
     * rounded shoulders, clean separation, and the optical height of the
     * other glyphs in the output capsule.
     */
    val ListenTogether: ImageVector by lazy {
        ImageVector.Builder(
            name = "WavefoldPlayerListenTogetherGroup",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
        ).addPath(
            pathData = addPathNodes(
                "M 15.25 6.8 A 3.25 3.25 0 1 1 8.75 6.8 A 3.25 3.25 0 1 1 15.25 6.8 Z " +
                "M 5.85 9.3 A 2.05 2.05 0 1 1 1.75 9.3 A 2.05 2.05 0 1 1 5.85 9.3 Z " +
                "M 22.25 9.3 A 2.05 2.05 0 1 1 18.15 9.3 A 2.05 2.05 0 1 1 22.25 9.3 Z " +
                "M 6.1 18.9 V 16.7 Q 6.1 12.1 12 12.1 Q 17.9 12.1 17.9 16.7 V 18.9 Q 17.9 19.6 17.2 19.6 H 6.8 Q 6.1 19.6 6.1 18.9 Z " +
                "M 4.6 13.4 Q 0.9 13.5 0.9 16.9 V 18.9 Q 0.9 19.6 1.6 19.6 H 4.6 V 16.9 Q 4.6 14.8 5.4 13.4 Z " +
                "M 19.4 13.4 Q 23.1 13.5 23.1 16.9 V 18.9 Q 23.1 19.6 22.4 19.6 H 19.4 V 16.9 Q 19.4 14.8 18.6 13.4 Z",
            ),
            fill = SolidColor(Color.Black),
        ).build()
    }
}
