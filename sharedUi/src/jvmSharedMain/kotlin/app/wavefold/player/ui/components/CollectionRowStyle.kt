package app.wavefold.player.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** One visual rhythm for track, artist, release, playlist and folder rows. */
val CollectionRowShape = RoundedCornerShape(14.dp)
val CollectionRowGap = 6.dp

@Composable
fun collectionRowFill(): Color = lerp(MaterialTheme.colorScheme.background, MaterialTheme.colorScheme.surfaceVariant, .65f)

/** Padding is outside the clickable and clipped card; swipe content supplies
 * its own opaque foreground so the queue reveal remains visible. */
fun Modifier.collectionRowFrame(fill: Color = Color.Transparent, horizontal: Dp = 12.dp): Modifier =
    fillMaxWidth().padding(horizontal = horizontal, vertical = CollectionRowGap / 2)
        .clip(CollectionRowShape).background(fill)
