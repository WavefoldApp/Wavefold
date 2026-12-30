package app.wavefold.player.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import app.wavefold.player.R
import app.wavefold.player.data.ArtistPortraits
import app.wavefold.player.data.model.ArtistRef
import app.wavefold.player.data.model.ROW_ART_PX
import app.wavefold.player.data.model.Song
import app.wavefold.player.data.model.artworkAt
import app.wavefold.player.ui.icons.SfIcons

/** Artist choices live in the same frosted player popup — no stacked Dialog. */
@Composable
internal fun ArtistPickerMenu(
    song: Song,
    artists: List<ArtistRef>,
    youtubeEnabled: Boolean,
    onPick: (ArtistRef) -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = iosMenuColors()
    var picked by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState())) {
        TrackDetailHeader(stringResource(R.string.open_artist), song, SfIcons.Person)
        IosMenuSeparator()
        artists.forEach { artist ->
            val interaction = remember { MutableInteractionSource() }
            val pressed by interaction.collectIsPressedAsState()
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(if (pressed) colors.pressed else Color.Transparent)
                    .clickable(
                        indication = null, interactionSource = interaction,
                        enabled = !picked, onClick = { if (!picked) { picked = true; onPick(artist) } },
                    )
                    .heightIn(min = 48.dp)
                    .padding(start = 12.dp, end = 14.dp, top = 8.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ArtistAvatar(artist, 36.dp, youtubeEnabled && song.localUri == null)
                Spacer(Modifier.width(12.dp))
                Text(
                    artist.name, color = colors.label, style = MaterialTheme.typography.bodyLarge.copy(
                        fontSize = 17.sp, lineHeight = 21.sp,
                    ),
                    modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.width(10.dp))
                Icon(SfIcons.ChevronRight, contentDescription = null, tint = colors.secondaryLabel,
                    modifier = Modifier.size(15.dp))
            }
        }
        IosMenuSeparator()
        IosMenuRow(stringResource(R.string.done), SfIcons.Check, onDismiss)
    }
}

@Composable
private fun ArtistAvatar(artist: ArtistRef, size: Dp, youtubeEnabled: Boolean) {
    val browseId = artist.browseId?.takeUnless { !youtubeEnabled || it.startsWith("local:") }
    val portrait by produceState(
        initialValue = browseId?.let(ArtistPortraits::cached),
        browseId,
    ) {
        if (browseId != null && value == null) value = ArtistPortraits.load(browseId)
    }
    Box(
        modifier = Modifier
            .size(size)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.surfaceVariant),
        contentAlignment = Alignment.Center,
    ) {
        val url = rememberLocalArtistArtwork(artist.browseId) ?: portrait
        if (url != null) {
            AsyncImage(
                model = url.artworkAt(ROW_ART_PX),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            Icon(
                imageVector = SfIcons.Person,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}
