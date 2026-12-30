package app.wavefold.player.ui.screens

import app.wavefold.player.data.settings.AppSettings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import app.wavefold.player.R
import app.wavefold.player.data.LocalMediaRepository
import app.wavefold.player.data.OfflinePlaylists
import app.wavefold.player.data.OfflinePlaylist
import app.wavefold.player.data.stats.ByWavefoldMix
import app.wavefold.player.data.stats.WavefoldDayPart
import app.wavefold.player.ui.theme.rememberWavefoldDay
import app.wavefold.player.ui.theme.recentCardPalette
import app.wavefold.player.data.model.Song
import app.wavefold.player.data.model.ShelfItem
import app.wavefold.player.data.model.UiState
import app.wavefold.player.data.stats.ListeningStats
import app.wavefold.player.data.stats.LocalHomeKind
import app.wavefold.player.data.stats.localRecentRanking
import app.wavefold.player.data.stats.layoutKey
import app.wavefold.player.data.model.HomeSectionPref
import app.wavefold.player.data.model.arrange
import app.wavefold.player.ui.components.MessageState
import app.wavefold.player.ui.components.SearchPlayingBars
import app.wavefold.player.ui.icons.WavefoldIcons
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
    recapRevisit: ReplayYearBadge?,
    recapAnnouncement: ReplayYearBadge?,
    onPlay: (List<Song>, Int, String) -> Unit,
    onSongLongPress: (Song) -> Unit,
    mixCards: List<ShelfItem> = emptyList(),
    onOpenMix: (ShelfItem) -> Unit = {},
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
    var recentIds by remember(homeScope) { mutableStateOf<List<String>?>(null) }
    LaunchedEffect(available, foreground) {
        val tracks = available ?: return@LaunchedEffect
        if (!foreground) return@LaunchedEffect
        val ids = tracks.keys
        ListeningStats.localHomeRevision.collectLatest {
            // Replay histories can be imported in a burst. Rank only the
            // settled snapshot, off the composition and never per player tick.
            if (recentIds != null) delay(250)
            val scores = ListeningStats.localHomeScores(ids)
            recentIds = withContext(Dispatchers.Default) { localRecentRanking(scores) }
        }
    }
    val homeLayout by AppSettings.homeLayout.collectAsStateWithLifecycle()
    val recentTracks = remember(recentIds, available) {
        recentIds.orEmpty().mapNotNull(available.orEmpty()::get)
    }
    val showRecent = remember(homeLayout) {
        homeLayout.arrange(listOf(HomeSectionPref(LocalHomeKind.RECENT.layoutKey(), LocalHomeKind.RECENT.name))).isNotEmpty()
    }

    val day = rememberWavefoldDay()
    val greet by AppSettings.homeGreeting.collectAsStateWithLifecycle()
    val name = rememberLocalProfileName()
    val phrase = stringResource(when (day.part) {
        WavefoldDayPart.DAWN -> R.string.wavefold_greeting_dawn
        WavefoldDayPart.MORNING -> R.string.wavefold_greeting_morning
        WavefoldDayPart.AFTERNOON -> R.string.wavefold_greeting_afternoon
        WavefoldDayPart.NIGHT -> R.string.wavefold_greeting_night
    })
    val greeting = if (name.isBlank()) phrase else stringResource(R.string.wavefold_greeting_named, phrase, name)
    val automatic by OfflinePlaylists.automaticMixes.collectAsStateWithLifecycle()
    val editorial = remember(automatic, day.part) {
        automatic.filter { OfflinePlaylists.isByWavefoldPage(it.browseId) }
            .sortedBy { playlist ->
                val kind = ByWavefoldMix.entries.firstOrNull { playlist.id == OfflinePlaylists.BY_WAVEFOLD_PREFIX + it.key }
                if (kind?.part == day.part) -1 else kind?.ordinal ?: Int.MAX_VALUE
            }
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
                HomeBrandHeader(title = if (greet) greeting else stringResource(R.string.home),
                    titleMaxLines = if (greet) 2 else 1)
            }
            (recapAnnouncement ?: recapRevisit)?.let { badge ->
                item(key = "local:recap:${badge.year}") {
                    if (recapAnnouncement != null) RecapAnnouncementBanner(badge)
                    else RecapRevisitCard(badge)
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
                    Icon(WavefoldIcons.ChevronRight, contentDescription = null, tint = colors.onSurfaceVariant)
                }
            }
            if (showRecent && recentTracks.isNotEmpty()) item(key = "local:recent-feature") {
                val section = stringResource(R.string.local_home_recent)
                RecentListeningCarousel(
                    songs = recentTracks,
                    label = section,
                    showPlaying = { song -> localHomeTrackIsPlaying(
                        song.videoId, song.localUri, currentTrackId, currentTrackUri, isPlaying,
                    ) },
                    onPlay = { index -> onPlay(recentTracks, index, section) },
                    onLongClick = onSongLongPress,
                )
            }
            if (hasAudio && editorial.isNotEmpty()) item(key = "local:by-wavefold") {
                ByWavefoldShelf(editorial, onOpenMix)
            }
            if (hasAudio && mixCards.isNotEmpty()) item(key = "local:mixes") {
                Column(Modifier.padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(stringResource(R.string.wavefold_auto_mixes), style = MaterialTheme.typography.titleLarge, color = colors.onBackground)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        mixCards.take(2).forEach { mix ->
                            Box(Modifier.weight(1f).height(116.dp).clip(RoundedCornerShape(20.dp))
                                .background(colors.surfaceVariant).clickable { onOpenMix(mix) }) {
                                AsyncImage(mix.thumbnailUrl, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                                Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = .78f)))))
                                Text(mix.title, Modifier.align(Alignment.BottomStart).padding(12.dp), color = Color.White,
                                    style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            }
                        }
                        if (mixCards.size == 1) Spacer(Modifier.weight(1f))
                    }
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
                library is UiState.Loading || available == null || recentIds == null -> item(key = "local:loading") {
                    Text(
                        stringResource(R.string.local_home_loading),
                        modifier = Modifier.padding(horizontal = 24.dp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                showRecent && recentTracks.isEmpty() && mixCards.isEmpty() && editorial.isEmpty() -> item(key = "local:empty") {
                    MessageState(
                        message = stringResource(R.string.local_home_empty),
                        actionLabel = stringResource(R.string.local_home_open_library),
                        onAction = onOpenLibrary,
                    )
                }
                else -> Unit
            }
        }
    }
}

/** Separate editorial shelf; the library's existing mixes are unchanged. */
@Composable
private fun ByWavefoldShelf(playlists: List<OfflinePlaylist>, onOpen: (ShelfItem) -> Unit) {
    val colors = MaterialTheme.colorScheme
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(stringResource(R.string.by_wavefold), Modifier.padding(horizontal = 20.dp),
            style = MaterialTheme.typography.titleLarge, color = colors.onBackground)
        LazyRow(
            contentPadding = PaddingValues(horizontal = 20.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            items(playlists, key = { it.id }) { playlist ->
                val count = androidx.compose.ui.res.pluralStringResource(
                    R.plurals.song_count_plural, playlist.songs.size, playlist.songs.size,
                )
                val item = ShelfItem(title = playlist.title, subtitle = count,
                    thumbnailUrl = OfflinePlaylists.artwork(playlist), browseId = playlist.browseId, videoId = null)
                Column(
                    Modifier.width(148.dp).clip(RoundedCornerShape(16.dp))
                        .clickable(role = Role.Button) { onOpen(item) },
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    AsyncImage(item.thumbnailUrl, null,
                        Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(16.dp))
                            .background(colors.surfaceVariant),
                        contentScale = ContentScale.Crop)
                    Text(item.title, style = MaterialTheme.typography.titleMedium, color = colors.onBackground,
                        maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text(count, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                }
            }
        }
    }
}

/** Play the selected historical track in its original recency queue.
 * Equal visible 36dp peeks on both sides signal the horizontal swipe.
 * With only one track, use the normal full-width margins. */
@Composable
private fun RecentListeningCarousel(
    songs: List<Song>,
    label: String,
    showPlaying: (Song) -> Boolean,
    onPlay: (Int) -> Unit,
    onLongClick: (Song) -> Unit,
) {
    if (songs.isEmpty()) return
    val pagerState = rememberPagerState(pageCount = { songs.size })
    HorizontalPager(
        state = pagerState,
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = if (songs.size > 1) 48.dp else 20.dp),
        pageSpacing = 12.dp,
        key = { songs[it].videoId },
        userScrollEnabled = songs.size > 1,
    ) { index ->
        val song = songs[index]
        RecentListeningCard(song, label,
            modifier = Modifier.fillMaxWidth(),
            showPlaying = showPlaying(song),
            onClick = { onPlay(index) }, onLongClick = { onLongClick(song) })
    }
}

/** A real listening-history pick, not a simulated recommendation or online feed. */
@Composable
private fun RecentListeningCard(
    song: Song,
    label: String,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier.fillMaxWidth(),
    showPlaying: Boolean = false,
) {
    val colors = MaterialTheme.colorScheme
    val palette = recentCardPalette(colors.background, colors.surface, colors.surfaceContainerHighest, colors.onSurface)
    val shape = RoundedCornerShape(24.dp)
    val fontScale = LocalDensity.current.fontScale
    // Pager pages receive the same width; their height must depend on that
    // width and accessibility settings, never title length or artwork shape.
    BoxWithConstraints(modifier) {
        val coverSize = ((maxWidth - 32.dp) * .49f).coerceIn(0.dp, 208.dp)
        val cardHeight = maxOf(194.dp, coverSize + 20.dp) + 100.dp * (fontScale - 1f).coerceIn(0f, 1.5f)
        // The square artwork is vertically centered in the padded row.
        // Start the text at that same top edge, not at the card's top padding.
        val coverTopInset = ((cardHeight - 20.dp - coverSize) / 2).coerceAtLeast(0.dp)
        Row(Modifier.fillMaxWidth().height(cardHeight).clip(shape)
            .background(palette.fill)
            .then(palette.outline?.let { Modifier.border(1.dp, it, shape) } ?: Modifier)
            .combinedClickable(role = Role.Button, onClick = onClick, onLongClick = onLongClick)
            .padding(10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(Modifier.size(coverSize).clip(RoundedCornerShape(18.dp)).background(colors.surfaceVariant),
                contentAlignment = Alignment.Center) {
                val url = song.thumbnailUrl?.takeIf { it.startsWith("content://") || it.startsWith("file://") }
                if (url == null) Icon(WavefoldIcons.MusicNote, null, tint = colors.onSurfaceVariant)
                else AsyncImage(url, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                if (showPlaying) SearchPlayingBars(Modifier.align(Alignment.Center))
            }
            Column(Modifier.weight(1f).fillMaxHeight().padding(top = coverTopInset, bottom = 4.dp)) {
                Text(label, color = colors.primary, style = MaterialTheme.typography.labelMedium,
                    maxLines = 2, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.height(5.dp))
                Text(song.title, color = colors.onSurface, style = MaterialTheme.typography.headlineSmall,
                    maxLines = 2, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.height(4.dp))
                Text(song.artist, color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.weight(1f))
                IconButton(onClick = onClick, modifier = Modifier.align(Alignment.End)) {
                    Icon(Icons.Rounded.PlayArrow, stringResource(R.string.play), tint = colors.primary)
                }
            }
        }
    }
}
