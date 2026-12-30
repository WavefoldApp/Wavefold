package app.wavefold.player.ui.screens

import app.wavefold.player.ui.components.collectionRowFrame
import app.wavefold.player.ui.components.collectionRowFill
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import app.wavefold.player.R
import app.wavefold.player.data.*
import app.wavefold.player.data.model.*
import app.wavefold.player.data.settings.SearchHistory
import app.wavefold.player.ui.components.SearchField
import app.wavefold.player.ui.components.SongRow
import app.wavefold.player.ui.components.MessageState
import app.wavefold.player.ui.icons.WavefoldIcons
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

private fun LocalSearchKind.labelId(): Int = when (this) {
    LocalSearchKind.ALL -> R.string.local_search_all
    LocalSearchKind.TRACKS -> R.string.songs
    LocalSearchKind.ARTISTS -> R.string.artists
    LocalSearchKind.ALBUMS -> R.string.albums
    LocalSearchKind.EPS -> R.string.wavefold_artist_eps
    LocalSearchKind.SINGLES -> R.string.wavefold_artist_singles
    LocalSearchKind.PLAYLISTS -> R.string.playlists
}

@Composable
internal fun LocalSearchScreen(
    query: String, onQueryChange: (String) -> Unit, onSubmit: () -> Unit,
    library: UiState<List<Song>>, playlists: List<ShelfItem>, hideExplicit: Boolean = false,
    currentSong: Song?, isPlaying: Boolean, listState: LazyListState,
    topPadding: Dp, contentPadding: PaddingValues,
    focusRequested: Boolean, onFocusHandled: () -> Unit,
    sourceSwitcher: (@Composable () -> Unit)? = null,
    onPlay: (List<Song>,Int) -> Unit, onLongPress: (Song) -> Unit, onSwipe: (Song) -> Unit,
    onOpen: (BrowseItem) -> Unit, onBrowseLongPress: (BrowseItem) -> Unit,
) {
    val focus = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    val history by SearchHistory.localRecent.collectAsStateWithLifecycle()
    var category by rememberSaveable { mutableStateOf(LocalSearchKind.ALL) }
    val term = query.trim()
    val browsing = term.isNotEmpty() || category != LocalSearchKind.ALL
    val source = (library as? UiState.Success)?.data.orEmpty()
    var result by remember(term, category, hideExplicit) {
        mutableStateOf<LocalSearchResults?>(null)
    }
    LaunchedEffect(term, category, LocalSnapshotIdentity(source), playlists, hideExplicit) {
        if (browsing && library !is UiState.Loading) {
            if (term.isNotEmpty()) delay(100)
            result = withContext(Dispatchers.Default) { searchLocalCatalog(source, playlists, term, category, hideExplicit) }
        }
    }
    LaunchedEffect(term, category) { listState.scrollToItem(0) }
    LaunchedEffect(focusRequested) {
        if (focusRequested) {
            if (query.isBlank()) category = LocalSearchKind.ALL
            focus.requestFocus(); keyboard?.show(); onFocusHandled()
        }
    }
    fun record() { if (term.isNotBlank()) SearchHistory.recordLocalQuery(term) }
    fun changeQuery(text: String) {
        onQueryChange(text)
        if (text.isBlank()) category = LocalSearchKind.ALL
    }
    val colors = MaterialTheme.colorScheme
    val sampleCovers = remember(LocalSnapshotIdentity(source)) {
        source.asSequence().take(64).mapNotNull { it.thumbnailUrl?.takeIf { url -> url.startsWith("file://") || url.startsWith("content://") } }.distinct().take(5).toList()
    }
    Column(Modifier.fillMaxSize().padding(top = topPadding)) {
        SearchField(query, ::changeQuery, onSubmit, focus,
            placeholder = stringResource(R.string.local_search_hint),
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp))
        if (sourceSwitcher != null && term.isBlank()) {
            Box(Modifier.padding(horizontal = 20.dp)) { sourceSwitcher() }
        }
        if (browsing) LazyRow(
            contentPadding = PaddingValues(horizontal = 20.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(LocalSearchKind.entries) { type ->
                val selected = category == type
                val shape = RoundedCornerShape(24.dp)
                Text(stringResource(type.labelId()),
                    color = if (selected) colors.onPrimary else colors.onSurface,
                    style = MaterialTheme.typography.labelLarge,
                    modifier = Modifier.clip(shape).background(if (selected) colors.primary else colors.surface)
                        .clickable { category = type }.padding(horizontal = 16.dp, vertical = 11.dp))
            }
        }
        LazyColumn(state = listState, modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(bottom = contentPadding.calculateBottomPadding(), top = 12.dp)) {
            if (!browsing) {
                if (history.isNotEmpty()) {
                    item {
                        Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(stringResource(R.string.recent_searches), style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f), color = colors.onBackground)
                            TextButton(onClick = SearchHistory::clearLocalQueries) { Text(stringResource(R.string.clear)) }
                        }
                    }
                    items(history, key = { "history:$it" }) { text ->
                        Row(Modifier.fillMaxWidth().clickable { onQueryChange(text); SearchHistory.recordLocalQuery(text) }
                            .padding(start = 20.dp, end = 10.dp, top = 4.dp, bottom = 4.dp),
                            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Icon(Icons.Rounded.History, null, tint = colors.onSurfaceVariant)
                            Text(text, Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis, color = colors.onBackground)
                            IconButton(onClick = { SearchHistory.removeLocalQuery(text) }) { Icon(Icons.Rounded.Close, stringResource(R.string.clear), tint = colors.onSurfaceVariant) }
                        }
                    }
                }
                item {
                    Text(stringResource(R.string.local_search_explore), Modifier.padding(horizontal = 20.dp, vertical = 16.dp),
                        style = MaterialTheme.typography.titleLarge, color = colors.onBackground)
                }
                LocalSearchKind.entries.filter { it != LocalSearchKind.ALL && it != LocalSearchKind.TRACKS }.chunked(2).forEach { row ->
                    item {
                        Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            row.forEach { type ->
                                val shape = RoundedCornerShape(18.dp)
                                val image = sampleCovers.getOrNull(type.ordinal - LocalSearchKind.ARTISTS.ordinal)
                                Box(Modifier.weight(1f).heightIn(min = 96.dp).clip(shape).background(colors.surfaceVariant)
                                    .clickable { category = type }) {
                                    if (image != null) {
                                        AsyncImage(image,null,Modifier.matchParentSize(),contentScale = ContentScale.Crop)
                                        Box(Modifier.matchParentSize().background(Brush.verticalGradient(listOf(Color.Black.copy(alpha=.25f), Color.Black.copy(alpha=.8f)))))
                                    }
                                    Icon(if (type == LocalSearchKind.PLAYLISTS) Icons.Rounded.PlayArrow else WavefoldIcons.MusicNote,
                                        null, tint = if (image == null) colors.primary else Color.White, modifier = Modifier.align(Alignment.TopEnd).padding(10.dp).size(24.dp))
                                    Text(stringResource(type.labelId()), Modifier.align(Alignment.BottomStart).padding(12.dp),
                                        style = MaterialTheme.typography.titleMedium, color = if (image == null) colors.onSurface else Color.White)
                                }
                            }
                            if (row.size == 1) Spacer(Modifier.weight(1f))
                        }
                    }
                }
                return@LazyColumn
            }
            val data = result
            if (data == null) {
                item { LinearProgressIndicator(Modifier.fillMaxWidth().padding(horizontal = 20.dp)) }
                return@LazyColumn
            }
            if (data.tracks.isEmpty() && data.groups.isEmpty()) {
                item { MessageState(stringResource(R.string.no_tracks_here)) }
            }
            val all = category == LocalSearchKind.ALL
            val best = data.bestIndex
            if (all && best != null) {
                val song = data.tracks[best]
                item(key = "top") {
                    Text(stringResource(R.string.local_search_best), Modifier.padding(20.dp, 10.dp), style = MaterialTheme.typography.titleLarge, color = colors.onBackground)
                    Row(Modifier.padding(horizontal = 20.dp).fillMaxWidth().clip(RoundedCornerShape(20.dp))
                        .background(colors.surface).clickable { record(); onPlay(data.tracks, best) }.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        AsyncImage(song.thumbnailUrl, null, Modifier.size(72.dp).clip(RoundedCornerShape(14.dp)), contentScale = ContentScale.Crop)
                        Column(Modifier.weight(1f)) {
                            Text(song.title, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleMedium, color = colors.onSurface)
                            Text(song.artist, maxLines = 1, overflow = TextOverflow.Ellipsis, color = colors.onSurfaceVariant)
                        }
                        Icon(Icons.Rounded.PlayArrow, stringResource(R.string.play), tint = colors.primary)
                    }
                }
            }
            if (data.tracks.isNotEmpty()) {
                item { SearchSectionLabel(LocalSearchKind.TRACKS, all && data.tracks.size > 5) { category = LocalSearchKind.TRACKS } }
                val visible = if (all) data.tracks.take(5) else data.tracks
                val current = playingRowMatcher(visible,currentSong)
                itemsIndexed(visible, key = { index, song -> "track:${song.videoId}:$index" }) { index, song ->
                    SongRow(song, onClick = { record(); onPlay(data.tracks,index) }, onLongPress = { onLongPress(song) },
                        onSwipeToQueue = { onSwipe(song) }, isCurrent = current(song), isPlaying = isPlaying && current(song),
                        searchPlayingStyle = true, lowCostScrolling = true)
                }
            }
            for (type in LocalSearchKind.entries.filter { it !in listOf(LocalSearchKind.ALL, LocalSearchKind.TRACKS) }) {
                val matching = data.byKind[type].orEmpty()
                if (matching.isEmpty()) continue
                item { SearchSectionLabel(type, all && matching.size > 5) { category = type } }
                items(if (all) matching.take(5) else matching, key = { "group:${it.item.browseId}" }) { hit ->
                    val item = hit.item
                    Row(Modifier.collectionRowFrame(collectionRowFill()).clickable { record(); onOpen(item) }.padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Box(Modifier.size(54.dp).clip(RoundedCornerShape(if (type == LocalSearchKind.ARTISTS) 27.dp else 12.dp)).background(colors.surfaceVariant), contentAlignment = Alignment.Center) {
                            if (item.thumbnailUrl != null) AsyncImage(item.thumbnailUrl, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                            else Icon(WavefoldIcons.MusicNote, null, tint = colors.onSurfaceVariant)
                        }
                        Column(Modifier.weight(1f)) {
                            Text(item.title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis, color = colors.onBackground)
                            if (item.subtitle.isNotBlank()) Text(item.subtitle, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        if (type != LocalSearchKind.ARTISTS) IconButton(onClick = { onBrowseLongPress(item) }) { Icon(Icons.Rounded.MoreVert, stringResource(R.string.more), tint = colors.onSurfaceVariant) }
                    }
                }
            }
        }
    }
}

@Composable
private fun SearchSectionLabel(kind: LocalSearchKind, showAll: Boolean, onShowAll: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(stringResource(kind.labelId()), style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onBackground, modifier = Modifier.weight(1f))
        if (showAll) TextButton(onClick = onShowAll) { Text(stringResource(R.string.show_all)) }
    }
}
