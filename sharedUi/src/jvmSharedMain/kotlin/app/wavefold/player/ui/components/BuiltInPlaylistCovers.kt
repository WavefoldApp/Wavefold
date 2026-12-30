package app.wavefold.player.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import app.wavefold.player.sharedui.resources.Res
import app.wavefold.player.sharedui.resources.spotify_logo
import org.jetbrains.compose.resources.painterResource
import app.wavefold.player.ui.icons.WavefoldIcons
import app.wavefold.player.ui.player.MeshGradientBackground
import app.wavefold.player.ui.player.MeshPalette

/** The same green collection artwork on the library card and the opened page. */
@Composable
fun LocalMusicCollectionCover(
    modifier: Modifier = Modifier.fillMaxWidth().aspectRatio(1f),
    showPlaying: Boolean = false,
) {
    val palette = remember { MeshPalette(listOf(Color(0xFF134E5E), Color(0xFF71B280))) }
    Box(modifier.clip(RoundedCornerShape(12.dp)), contentAlignment = Alignment.Center) {
        // Preserve the mesh's colours and shape, but keep its background still:
        // just the playing bars move, even on lower-memory phones.
        MeshGradientBackground(
            palette = palette,
            trackKey = "local:all",
            animated = false,
            continuous = false,
            blurRadius = 24.dp,
        )
        Icon(
            imageVector = Icons.Rounded.LibraryMusic,
            contentDescription = null,
            tint = Color.White,
            modifier = Modifier.fillMaxSize(0.36f),
        )
        if (showPlaying) SearchPlayingBars(Modifier.align(Alignment.Center))
    }
}

/** Downloads gets its own fixed blue sleeve, shared by card and detail. */
@Composable
fun DownloadsCollectionCover(
    modifier: Modifier = Modifier.fillMaxWidth().aspectRatio(1f),
    showPlaying: Boolean = false,
) {
    val palette = remember { MeshPalette(listOf(Color(0xFF1E3C72), Color(0xFF2A5298))) }
    Box(modifier.clip(RoundedCornerShape(12.dp)), contentAlignment = Alignment.Center) {
        MeshGradientBackground(
            palette = palette,
            trackKey = "local:downloads",
            animated = false,
            continuous = false,
            blurRadius = 24.dp,
        )
        Icon(
            imageVector = WavefoldIcons.Download,
            contentDescription = null,
            tint = Color.White,
            modifier = Modifier.fillMaxSize(0.36f),
        )
        if (showPlaying) SearchPlayingBars(Modifier.align(Alignment.Center))
    }
}

/** Import is an action card, not a saved playlist. Give it its own
 * Spotify-green/ink sleeve with the existing monochrome service glyph. */
@Composable
fun SpotifyImportCollectionCover(
    modifier: Modifier = Modifier.fillMaxWidth().aspectRatio(1f),
) {
    val palette = remember { MeshPalette(listOf(Color(0xFF102B20), Color(0xFF1DB954), Color(0xFF0D5735))) }
    Box(modifier.clip(RoundedCornerShape(12.dp)), contentAlignment = Alignment.Center) {
        MeshGradientBackground(
            palette = palette,
            trackKey = "wavefold:spotify-import",
            animated = false,
            continuous = false,
            blurRadius = 24.dp,
        )
        Icon(
            painter = painterResource(Res.drawable.spotify_logo),
            contentDescription = null,
            tint = Color.White,
            modifier = Modifier.fillMaxSize(0.36f),
        )
    }
}

/** Fixed pastel artwork with the same rounded heart on every surface. */
@Composable
fun LikedMusicCollectionCover(
    modifier: Modifier = Modifier.fillMaxWidth().aspectRatio(1f),
    showPlaying: Boolean = false,
) {
    // The same soft, multi-point composition as Music local, in a fixed
    // pastel blue/rose palette. Cache the brushes; only the playback bars animate.
    Box(
        modifier.clip(RoundedCornerShape(12.dp)).drawWithCache {
            val extent = size.maxDimension
            val blue = Brush.radialGradient(listOf(Color(0xFF8BD1F0), Color(0x008BD1F0)),
                center = Offset(size.width * 0.85f, size.height * 0.05f), radius = extent * 0.87f)
            val rose = Brush.radialGradient(listOf(Color(0xFFF6C7D9), Color(0x00F6C7D9)),
                center = Offset(size.width * 0.1f, size.height * 0.95f), radius = extent * 0.85f)
            val lavender = Brush.radialGradient(listOf(Color(0xFF8EA2D2), Color(0x008EA2D2)),
                center = Offset(size.width * 0.95f, size.height * 0.93f), radius = extent * 0.74f)
            onDrawBehind {
                drawRect(Color(0xFF526FA0))
                drawRect(blue)
                drawRect(rose)
                drawRect(lavender)
            }
        },
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = Icons.Rounded.Favorite,
            contentDescription = null,
            tint = Color.White,
            modifier = Modifier.fillMaxSize(0.36f),
        )
        if (showPlaying) SearchPlayingBars(Modifier.align(Alignment.Center))
    }
}
