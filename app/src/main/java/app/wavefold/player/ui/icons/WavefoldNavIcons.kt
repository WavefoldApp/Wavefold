package app.wavefold.player.ui.icons

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp

/** Navigation-only original monochrome glyphs (solid Home, outlined Library and Search). The normal and compact bars
 * share these immutable 24-dp vectors. Their tint is supplied by the bar, so
 * selected/inactive contrast, glass and album artwork theming stay unchanged. */
internal object WavefoldNavIcons {
    private fun outlined(name: String, vararg data: String): ImageVector {
        val builder=ImageVector.Builder(name,24.dp,24.dp,24f,24f)
        data.forEach { path ->
            builder.addPath(
                pathData=addPathNodes(path),
                stroke=SolidColor(Color.Black),
                strokeLineWidth=1.9f,
                strokeLineCap=StrokeCap.Round,
                strokeLineJoin=StrokeJoin.Round,
            )
        }
        return builder.build()
    }

    val Home: ImageVector by lazy {
        ImageVector.Builder("WavefoldNavHome",24.dp,24.dp,24f,24f)
            .addPath(
                pathData=addPathNodes("M2.6 10.4 C2.6 9.7 2.9 9.1 3.5 8.6 L10.5 2.7 A2.4 2.4 0 0 1 13.5 2.7 L20.5 8.6 C21.1 9.1 21.4 9.7 21.4 10.4 V18.5 A2.7 2.7 0 0 1 18.7 21.2 H15 V15.4 A3 3 0 0 0 9 15.4 V21.2 H5.3 A2.7 2.7 0 0 1 2.6 18.5 Z"),
                fill=SolidColor(Color.Black),
            ).build()
    }

    val Library: ImageVector by lazy {
        outlined("WavefoldNavLibrary",
            "M 3.5 3.6 H 6.7 Q 7.4 3.6 7.4 4.3 V 19.7 Q 7.4 20.4 6.7 20.4 H 3.5 Q 2.8 20.4 2.8 19.7 V 4.3 Q 2.8 3.6 3.5 3.6 Z",
            "M 8.1 3.6 H 11 Q 11.7 3.6 11.7 4.3 V 19.7 Q 11.7 20.4 11 20.4 H 8.1 Q 7.4 20.4 7.4 19.7 V 4.3 Q 7.4 3.6 8.1 3.6 Z",
            "M 13.4 4.5 L 16.5 3.7 Q 17.1 3.6 17.35 4.25 L 21.4 18.9 Q 21.6 19.5 20.9 19.75 L 17.7 20.5 Q 17.1 20.7 16.9 20.05 L 12.85 5.35 Q 12.65 4.7 13.4 4.5 Z")
    }

    val Search: ImageVector by lazy {
        outlined("WavefoldNavSearch",
            "M 17.4 10.5 A 6.9 6.9 0 1 1 3.6 10.5 A 6.9 6.9 0 1 1 17.4 10.5 Z",
            "M 15.5 15.5 L 20.6 20.6")
    }
}
