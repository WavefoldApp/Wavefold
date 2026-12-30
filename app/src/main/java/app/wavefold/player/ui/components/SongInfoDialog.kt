package app.wavefold.player.ui.components

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.wavefold.player.R
import app.wavefold.player.data.SongInfo
import app.wavefold.player.data.SongInfoRepository
import app.wavefold.player.data.compactCount
import app.wavefold.player.data.model.Song
import app.wavefold.player.data.model.ArtistRef
import app.wavefold.player.ui.icons.SfIcons

internal data class SongMenuFollowup(val song: Song, val artists: List<ArtistRef>? = null)

/** Both follow-up panels are contents of the actual player/menu popover. */
@Composable
internal fun TrackDetailHeader(title: String, song: Song, icon: ImageVector) {
    val colors = iosMenuColors()
    Row(
        Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, contentDescription = null, tint = colors.label, modifier = Modifier.size(23.dp))
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(
                title,
                color = colors.label,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
            )
            Text(song.title, color = colors.label, style = MaterialTheme.typography.bodyMedium,
                maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (song.artist.isNotBlank()) Text(
                song.artist, color = colors.secondaryLabel, style = MaterialTheme.typography.bodySmall,
                maxLines = 2, overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/**
 * A menu's row vocabulary, with labels and values stacked rather than fighting
 * over horizontal space. Long titles, translations and large fonts wrap
 * normally; the whole card is scrollable within the same bounded popover.
 */
@Composable
private fun SongInfoRow(icon: ImageVector, label: String, value: String) {
    val colors = iosMenuColors()
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.width(28.dp), contentAlignment = Alignment.Center) {
            Icon(icon, contentDescription = null, tint = colors.label, modifier = Modifier.size(21.dp))
        }
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(label, color = colors.secondaryLabel, style = MaterialTheme.typography.bodySmall)
            Text(value, color = colors.label, style = MaterialTheme.typography.bodyLarge.copy(
                fontSize = 16.sp, lineHeight = 20.sp,
            ))
        }
    }
}

@Composable
internal fun SongInfoMenu(
    song: Song,
    youtubeEnabled: Boolean,
    onDismiss: () -> Unit,
) {
    // Device-file metadata is independent of account/source settings. A
    // downloaded song also describes its own file, not a streaming upload.
    val local = song.localUri != null
    val online = youtubeEnabled && !local && song.videoId.matches(Regex("[A-Za-z0-9_-]{11}"))
    var retry by remember(song.videoId) { mutableIntStateOf(0) }
    val info by produceState<SongInfo?>(null, song, retry, online) {
        value = null
        if (online) value = SongInfoRepository.load(song)
    }
    val colors = iosMenuColors()
    val unavailable = stringResource(R.string.song_info_unavailable)

    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState())) {
        TrackDetailHeader(stringResource(R.string.song_info), song, SfIcons.Info)
        IosMenuSeparator()
        SongInfoRow(SfIcons.Album, stringResource(R.string.song_info_album),
            info?.album ?: song.albumName?.takeIf(String::isNotBlank) ?: unavailable)
        SongInfoRow(SfIcons.Clock, stringResource(R.string.song_info_release_date),
            info?.releaseDate ?: info?.releaseYear ?: song.localReleaseDate ?: unavailable)
        if (local) {
            song.localAlbumArtist?.takeIf(String::isNotBlank)?.let {
                SongInfoRow(SfIcons.Artist, stringResource(R.string.metadata_editor_album_artist), it)
            }
            song.trackNumber?.let { SongInfoRow(SfIcons.MusicNote, stringResource(R.string.sort_track_number), it.toString()) }
            song.discNumber?.let { SongInfoRow(SfIcons.RadioButtonChecked, stringResource(R.string.metadata_editor_disc), it.toString()) }
            song.durationText?.takeIf(String::isNotBlank)?.let {
                SongInfoRow(SfIcons.Clock, stringResource(R.string.wavefold_song_info_duration), it)
            }
            // Only a known extension or format label, never inferred codec or quality.
            val format = song.localPath?.substringAfterLast('.', "")?.takeIf { it.matches(Regex("[A-Za-z0-9]{1,8}")) }
            format?.let { SongInfoRow(SfIcons.Storage, stringResource(R.string.pipeline_format), it.uppercase(java.util.Locale.ROOT)) }
        }
        if (online) {
            IosMenuSeparator()
            if (info == null) {
                Box(Modifier.fillMaxWidth().padding(12.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(Modifier.size(20.dp), color = colors.label, strokeWidth = 2.dp)
                }
            } else {
                SongInfoRow(SfIcons.ShowChart, stringResource(R.string.song_info_views), info?.views?.let(::compactCount) ?: unavailable)
                SongInfoRow(SfIcons.Heart, stringResource(R.string.song_info_likes), info?.likes ?: unavailable)
                SongInfoRow(SfIcons.Notes, stringResource(R.string.song_info_comments), info?.comments ?: unavailable)
                info?.credits?.takeIf { it.isNotEmpty() }?.let { credits ->
                    IosMenuSeparator()
                    credits.forEach { SongInfoRow(SfIcons.Artist, it.role, it.text) }
                }
                if (info?.failed == true) {
                    Text(
                        stringResource(R.string.song_info_error),
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
                        color = colors.secondaryLabel,
                        style = MaterialTheme.typography.bodySmall,
                    )
                    IosMenuRow(stringResource(R.string.song_info_retry), SfIcons.Cached, { retry++ })
                }
            }
        }
        IosMenuSeparator()
        IosMenuRow(stringResource(R.string.done), SfIcons.Check, onDismiss)
    }
}
