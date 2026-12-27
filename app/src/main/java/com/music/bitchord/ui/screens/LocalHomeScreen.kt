package com.music.bitchord.ui.screens

import com.music.bitchord.ui.components.ExplicitHomeSubtitle
import com.music.bitchord.data.settings.AppSettings

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.music.bitchord.R
import com.music.bitchord.data.LocalMediaRepository
import com.music.bitchord.data.model.Song
import com.music.bitchord.data.model.UiState
import com.music.bitchord.data.stats.ListeningStats
import com.music.bitchord.data.stats.LocalHomeKind
import com.music.bitchord.data.stats.layoutKey
import com.music.bitchord.data.model.HomeSectionPref
import com.music.bitchord.data.model.arrange
import com.music.bitchord.data.stats.LocalHomeSelection
import com.music.bitchord.data.stats.localHomeRanking
import com.music.bitchord.ui.components.MessageState
import com.music.bitchord.ui.components.SearchPlayingBars
import com.music.bitchord.ui.icons.BitChordIcons
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext

@Composable
internal fun LocalHomeScreen(
    listState: LazyListState,
    contentPadding: PaddingValues,
    librarySongs: StateFlow<UiState<List<Song>>>,
    foreground: Boolean,
    currentTrackId: String?,
    currentTrackUri: String?,
    isPlaying: Boolean,
    onLoadLibrary: () -> Unit,
    onAllowAudio: () -> Unit,
    onOpenLibrary: () -> Unit,
    onOpenStatistics: () -> Unit,
    replayYear: ReplayYearBadge?,
    recapAnnouncement: ReplayYearBadge?,
    onPlay: (List<Song>, Int, String) -> Unit,
    onSongLongPress: (Song) -> Unit,
) {
    val context = LocalContext.current
    val library by librarySongs.collectAsStateWithLifecycle()
    val hideExplicit by AppSettings.hideExplicitContent.collectAsStateWithLifecycle()
    val hasAudio = LocalMediaRepository.hasStoragePermission(context)
    LaunchedEffect(foreground, hasAudio) {
        if (foreground && hasAudio) onLoadLibrary()
    }

    // MediaStore can publish thousands of tracks. Build the lookup off the
    // compose thread and leave it intact while the player changes frames.
    val folderUri by AppSettings.localMusicFolderUri.collectAsStateWithLifecycle()
    val homeScope = Triple(folderUri, hasAudio, hideExplicit)
    val available = localBackgroundValueRetained(homeScope, LocalSnapshotIdentity(library)) {
        if (!hasAudio) emptyMap() else {
            (library as? UiState.Success)?.data.orEmpty().asSequence()
                .filter { song -> !hideExplicit || song.isExplicit != true }
                .filter { song ->
                    song.localUri?.let { it.startsWith("content://") || it.startsWith("file://") } == true
                }
                .associateBy(Song::videoId)
        }
    }
    var selections by remember(homeScope) { mutableStateOf<List<LocalHomeSelection>?>(null) }
    LaunchedEffect(available, foreground) {
        val tracks = available ?: return@LaunchedEffect
        if (!foreground) return@LaunchedEffect
        val ids = tracks.keys
        ListeningStats.localHomeRevision.collectLatest {
            // Replay histories can be imported in a burst. Rank only the
            // settled snapshot, off the composition and never per player tick.
            if (selections != null) delay(250)
            val scores = ListeningStats.localHomeScores(ids)
            selections = withContext(Dispatchers.Default) { localHomeRanking(scores) }
        }
    }
    val homeLayout by AppSettings.homeLayout.collectAsStateWithLifecycle()
    val visible = remember(selections, available, homeLayout) {
        val shelves=selections.orEmpty().mapNotNull { shelf ->
            val tracks=shelf.ids.mapNotNull(available.orEmpty()::get)
            if(tracks.isEmpty())null else shelf.kind to tracks
        }
        val byKey=shelves.associateBy{it.first.layoutKey()}
        homeLayout.arrange(shelves.map{HomeSectionPref(it.first.layoutKey(),it.first.name)})
            .mapNotNull{byKey[it.key]}
    }

    val colors = MaterialTheme.colorScheme
    // The root only paints a backdrop (not a Surface), so its ambient content
    // color can be black even in dark mode. Use the actual page color pair.
    CompositionLocalProvider(LocalContentColor provides colors.onBackground) {
        LazyColumn(
            state = listState,
            contentPadding = homeBrandContentPadding(contentPadding),
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item(key = "local:heading") {
                HomeBrandHeader(replayYear)
            }
            recapAnnouncement?.let { badge ->
                item(key = "local:recap-announcement:${badge.year}") {
                    RecapAnnouncementBanner(badge)
                }
            }
            item(key = "local:statistics") {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 24.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .background(colors.surfaceVariant)
                        .clickable(role = Role.Button, onClick = onOpenStatistics)
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Icon(Icons.Rounded.BarChart, contentDescription = null, tint = colors.onSurfaceVariant)
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(stringResource(R.string.listening_statistics), color = colors.onSurface,
                            style = MaterialTheme.typography.titleMedium)
                        Text(stringResource(R.string.local_home_statistics_hint), color = colors.onSurfaceVariant,
                            style = MaterialTheme.typography.bodySmall)
                    }
                    Icon(BitChordIcons.ChevronRight, contentDescription = null, tint = colors.onSurfaceVariant)
                }
            }
            when {
                !hasAudio -> item(key = "local:permission") {
                    MessageState(
                        message = stringResource(R.string.local_home_permission),
                        actionLabel = stringResource(R.string.local_home_allow_audio),
                        onAction = onAllowAudio,
                    )
                }
                library is UiState.Loading || available == null || selections == null -> item(key = "local:loading") {
                    Text(
                        stringResource(R.string.local_home_loading),
                        modifier = Modifier.padding(horizontal = 24.dp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                visible.isEmpty() -> item(key = "local:empty") {
                    MessageState(
                        message = stringResource(R.string.local_home_empty),
                        actionLabel = stringResource(R.string.local_home_open_library),
                        onAction = onOpenLibrary,
                    )
                }
                else -> visible.forEach { (kind, songs) ->
                    item(key = kind) {
                        val label = stringResource(when (kind) {
                            LocalHomeKind.ON_REPEAT -> R.string.local_home_on_repeat
                            LocalHomeKind.RECENT -> R.string.local_home_recent
                            LocalHomeKind.TOP -> R.string.local_home_top
                        })
                        Column {
                            Row(
                                Modifier.fillMaxWidth().padding(start = 24.dp, end = 12.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(label, style = MaterialTheme.typography.titleLarge, color = colors.onBackground,
                                    modifier = Modifier.weight(1f))
                                IconButton(onClick = { onPlay(songs, 0, label) }) {
                                    Icon(BitChordIcons.Play, stringResource(R.string.local_home_play_selection, label),
                                        tint = colors.onBackground)
                                }
                            }
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 24.dp),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                itemsIndexed(songs, key = { _, song -> song.videoId }) { index, song ->
                                    LocalHomeTrack(
                                        song = song,
                                        showPlaying = localHomeTrackIsPlaying(
                                            song.videoId, song.localUri, currentTrackId, currentTrackUri, isPlaying,
                                        ),
                                        onClick = { onPlay(songs, index, label) },
                                        onLongClick = { onSongLongPress(song) },
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LocalHomeTrack(
    song: Song,
    showPlaying: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
) {
    Column(
        Modifier.width(108.dp)
            // Round the artwork, not the whole card: the lower corner was
            // cutting through the first letter of the artist's name.
            .combinedClickable(role = Role.Button, onClick = onClick, onLongClick = onLongClick)
            .padding(bottom = 4.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        val artwork = song.thumbnailUrl?.takeIf {
            it.startsWith("content://") || it.startsWith("file://")
        }
        Box(
            Modifier.size(108.dp).clip(RoundedCornerShape(14.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant),
            contentAlignment = Alignment.Center,
        ) {
            if (artwork == null) {
                Icon(BitChordIcons.MusicNote, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            } else AsyncImage(
                model = artwork,
                contentDescription = null,
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize(),
            )
            // Same indicator as the original online Home and search. Its
            // canvas honours LocalPlayingBarsMotion from MainActivity, so
            // it stops redrawing when the page isn't visible.
            if (showPlaying) SearchPlayingBars(Modifier.align(Alignment.Center))
        }
        Text(song.title, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onBackground,
            maxLines = 2, overflow = TextOverflow.Ellipsis)
        ExplicitHomeSubtitle(song.artist, song.isExplicit == true, MaterialTheme.typography.bodySmall,
            MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2)
    }
}

// Original Wavefold banner with brand-red gradient, no cover decoding or
// continuously animated assets. Flexible height respects the system font size.
@Composable
private fun RecapAnnouncementBanner(badge:ReplayYearBadge) {
    val shape=RoundedCornerShape(24.dp)
    Row(
        modifier=Modifier.fillMaxWidth().padding(horizontal=24.dp)
            .clip(shape)
            .background(Brush.horizontalGradient(listOf(Color(0xff651126),Color(0xffa91d35),Color(0xff80152b))))
            .clickable(role=Role.Button,onClick=badge.onOpen)
            .padding(horizontal=18.dp,vertical=19.dp),
        verticalAlignment=Alignment.CenterVertically,
        horizontalArrangement=Arrangement.spacedBy(14.dp),
    ) {
        Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(4.dp)) {
            Text(stringResource(R.string.wavefold_recap_title,badge.year),
                color=Color.White,style=MaterialTheme.typography.headlineSmall)
            Text(stringResource(R.string.replay_year_opener_detail),
                color=Color(0xfffce9ed),style=MaterialTheme.typography.bodyMedium)
        }
        Box(Modifier.size(48.dp).clip(RoundedCornerShape(50))
            .background(Color.White.copy(alpha=.18f)),
            contentAlignment=Alignment.Center) {
            Icon(Icons.Rounded.PlayArrow,contentDescription=null,tint=Color.White,
                modifier=Modifier.size(29.dp))
        }
    }
}
