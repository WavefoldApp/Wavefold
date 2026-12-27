package com.music.bitchord.ui.screens

import com.music.bitchord.sharedui.resources.*
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.IconButton
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.foundation.lazy.grid.GridItemSpan
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.painterResource
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.background
import androidx.compose.foundation.Image
import org.jetbrains.compose.resources.stringResource
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.ScrollableDefaults
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import com.music.bitchord.ui.components.ShelfRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.music.bitchord.data.YtMusicRepository
import com.music.bitchord.data.model.HomeShelf
import com.music.bitchord.data.model.LibraryPage
import com.music.bitchord.data.model.ShelfItem
import com.music.bitchord.data.model.UiState
import com.music.bitchord.data.settings.LibrarySort
import com.music.bitchord.ui.AppUi
import com.music.bitchord.ui.icons.BitChordIcons
import com.music.bitchord.ui.components.LIBRARY_GRID_SPACING
import com.music.bitchord.ui.components.LocalPlayingCollectionId
import com.music.bitchord.ui.components.collectionIsPlaying
import com.music.bitchord.ui.components.MessageState
import com.music.bitchord.ui.components.PAGE_GUTTER
import com.music.bitchord.ui.components.PullToRefresh
import com.music.bitchord.ui.components.SHELF_CARD_WIDTH
import com.music.bitchord.ui.components.libraryGrid
import com.music.bitchord.ui.components.librarySkeleton

/**
 * The signed-in library: the saved collections, as shelves of cards.
 *
 * Deliberately only the collections. This page used to end with two runs of
 * track rows — "Liked Music" and "Songs" — which are two overlapping answers
 * to the same question and read as one list that couldn't make up its mind: a
 * track that stopped being liked didn't leave the page, it moved down it, into
 * a section most people had taken for more of the same. Liked Music is a
 * playlist, and it is reached the way every other playlist here is, by opening
 * its card.
 *
 * The liked list is still fetched — it is what the rest of the app reads a
 * track's rating off (see MainViewModel's `likeStatuses`); it just isn't a
 * second place to browse it.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LibraryScreen(
    signedIn: Boolean,
    state: UiState<LibraryPage>,
    listState: LazyListState,
    onShelfItemClick: (ShelfItem) -> Unit,
    onShelfItemLongPress: (ShelfItem) -> Unit,
    onNewPlaylist: () -> Unit,

    onImportDevicePlaylist: (() -> Unit)? = null,
    /**
     * A shelf's "Show all" — every shelf's row here stops at five cards (see
     * [LibraryGridShelf]), so this is the only way to reach whatever didn't
     * fit.
     */
    onShowAll: (HomeShelf) -> Unit,
    /**
     * The way in to Replay at the head of the page — the row of Replay cards,
     * their placeholders while the history is read, or nothing at all.
     */
    replay: (@Composable () -> Unit)? = null,
    onSignIn: () -> Unit,
    onRetry: () -> Unit,
    refreshing: Boolean,
    onRefresh: () -> Unit,
    pullState: PullToRefreshState,
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues,
    /**
     * The device's folders — downloads, local files, the remote libraries this
     * build supports — drawn as a list under the Replay cards. Built by the
     * app, since which of those exist is the platform's business.
     */
    links: List<LibraryLink>,
    /**
     * The "On device" shelf under that list: the releases kept on this device
     * whole. Left off the page entirely while there are none.
     */
    deviceItems: List<ShelfItem>,
    localPlaylistItems:List<ShelfItem> = emptyList(),
    extraPlaylistShelves: List<HomeShelf> = emptyList(),
    pinnedShelf: HomeShelf? = null,
    listLayout: Boolean = false,
    /** The big "Library" heading; the desktop's pages carry none. */
    showTitle: Boolean = true,
    onNewDevicePlaylist: (() -> Unit)? = null,
    onNewSmartPlaylist: (() -> Unit)? = null,
    smartPlaylistLabel: String? = null,
    showAccountPrompt: Boolean = true,
    orderCollections: (HomeShelf) -> HomeShelf = { it },
    canReorderCollections: (HomeShelf) -> Boolean = { false },
    reorderCollections: (HomeShelf, String, String) -> Unit = { _, _, _ -> },
) {
    val pinnedPlaylists by AppUi.host.pinnedPlaylists.collectAsStateWithLifecycle()
    val onDevice = stringResource(Res.string.on_device)
    fun reorderFor(shelf: HomeShelf): ((HomeShelf, String, String) -> Unit)? =
        reorderCollections.takeIf { canReorderCollections(shelf) }
    PullToRefresh(
        refreshing = refreshing,
        onRefresh = onRefresh,
        state = pullState,
        modifier = modifier,
    ) {
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = contentPadding,
        ) {
            if (showTitle) {
                item {
                    Text(
                        text = stringResource(Res.string.library),
                        style = MaterialTheme.typography.displayLarge,
                        color = MaterialTheme.colorScheme.onBackground,
                        modifier = Modifier.padding(horizontal = PAGE_GUTTER, vertical = 8.dp),
                    )
                }
            }
            if (replay != null) item(key = "replay") { replay() }
            if (links.isNotEmpty()) {
                item(key = "links") { LibraryLinkList(links = links, onClick = onShelfItemClick) }
            }
            if (deviceItems.isNotEmpty()) {
                item(key = "shelf:$onDevice") {
                    val onDeviceShelf = HomeShelf(title = onDevice, items = deviceItems)
                    LibraryGridShelf(
                        shelf = onDeviceShelf,
                        onItemClick = onShelfItemClick,
                        onItemLongPress = onShelfItemLongPress,
                        onShowAll = { onShowAll(onDeviceShelf) },
                        listLayout = listLayout,
                    )
                }
            }
            fun LazyListScope.addPinnedShelf() {
                pinnedShelf?.takeIf { it.items.isNotEmpty() }?.let { shelf ->
                    item(key = "pinned-shortcuts") {
                        LibraryGridShelf(shelf = shelf, onItemClick = onShelfItemClick,
                            onItemLongPress = onShelfItemLongPress, onShowAll = { onShowAll(shelf) },
                            pinnedPlaylists = pinnedPlaylists, listLayout = listLayout,
                            orderCollections = orderCollections, onReorder = reorderFor(shelf))
                    }
                }
            }
            fun LazyListScope.addExtraPlaylistShelves() {
                extraPlaylistShelves.filter { it.items.isNotEmpty() }.forEach { shelf ->
                    item(key = "extra:" + shelf.title) {
                        LibraryGridShelf(shelf = shelf, onItemClick = onShelfItemClick,
                            onItemLongPress = onShelfItemLongPress, onShowAll = { onShowAll(shelf) },
                            pinnedPlaylists = pinnedPlaylists, listLayout = listLayout,
                            orderCollections = orderCollections, onReorder = reorderFor(shelf))
                    }
                }
            }
            if (!signedIn) {
                addPinnedShelf()
                item(key = "shelf:$PLAYLISTS") {
                    val emptyPlaylists = HomeShelf(PLAYLISTS, localPlaylistItems)
                    PlaylistShelf(
                        shelf = emptyPlaylists,
                        onItemClick = onShelfItemClick,
                        onItemLongPress = onShelfItemLongPress,
                        onNewPlaylist = onNewDevicePlaylist ?: onNewPlaylist,
                        createOnDevice=onNewDevicePlaylist!=null,
                        onNewSmartPlaylist = onNewSmartPlaylist,
                        smartPlaylistLabel = smartPlaylistLabel,

                        onImportDevicePlaylist = onImportDevicePlaylist,
                        onShowAll = { onShowAll(emptyPlaylists) },
                        pinnedPlaylists = pinnedPlaylists,
                        listLayout = listLayout, orderCollections = orderCollections, onReorder = reorderFor(emptyPlaylists),
                    )
                }
                addExtraPlaylistShelves()
                if (showAccountPrompt) item {
                    MessageState(
                        message = stringResource(Res.string.library_sign_in_description),
                        actionLabel = stringResource(Res.string.sign_in),
                        onAction = onSignIn,
                    )
                }
                return@LazyColumn
            }
            when (state) {
                is UiState.Loading -> librarySkeleton()
                is UiState.Error -> item {
                    MessageState(state.message, actionLabel = stringResource(Res.string.retry), onAction = onRetry)
                }
                is UiState.Success -> {
                    // A fresh account has no Playlists shelf at all, and that
                    // is exactly the account most in need of the button that
                    // makes one — so the row is drawn either way, empty but
                    // for the tile that creates the first playlist.
                    val shelves = state.data.shelves
                    if (shelves.none { it.title == PLAYLISTS }) {
                        addPinnedShelf()
                        item(key = "shelf:$PLAYLISTS") {
                            val emptyPlaylists = HomeShelf(PLAYLISTS, localPlaylistItems)
                            PlaylistShelf(
                                shelf = emptyPlaylists,
                                onItemClick = onShelfItemClick,
                                onItemLongPress = onShelfItemLongPress,
                                onNewPlaylist = onNewPlaylist,
                                onNewSmartPlaylist = onNewSmartPlaylist,
                        smartPlaylistLabel = smartPlaylistLabel,

                        onImportDevicePlaylist = onImportDevicePlaylist,
                                onShowAll = { onShowAll(emptyPlaylists) },
                                pinnedPlaylists = pinnedPlaylists,
                        listLayout = listLayout, orderCollections = orderCollections, onReorder = reorderFor(emptyPlaylists),
                            )
                        }
                        addExtraPlaylistShelves()
                    }
                    shelves.forEach { shelf ->
                        if (shelf.title == PLAYLISTS) addPinnedShelf()
                        item(key = "shelf:${shelf.title}") {
                            if (shelf.title == PLAYLISTS) {
                                val pinnedFirst = shelf.copy(items=(localPlaylistItems+shelf.items).distinctBy{it.browseId?:it.title}).pinnedFirst(pinnedPlaylists)
                                PlaylistShelf(
                                    shelf = pinnedFirst,
                                    onItemClick = onShelfItemClick,
                                    onItemLongPress = onShelfItemLongPress,
                                    onNewPlaylist = onNewPlaylist,
                                    onNewSmartPlaylist = onNewSmartPlaylist,
                        smartPlaylistLabel = smartPlaylistLabel,

                        onImportDevicePlaylist = onImportDevicePlaylist,
                                    onShowAll = { onShowAll(pinnedFirst) },
                                    pinnedPlaylists = pinnedPlaylists,
                        listLayout = listLayout, orderCollections = orderCollections, onReorder = reorderFor(pinnedFirst),
                                )
                            } else {
                                LibraryGridShelf(
                                    shelf = shelf,
                                    onItemClick = onShelfItemClick,
                                    onItemLongPress = onShelfItemLongPress,
                                    onShowAll = { onShowAll(shelf) },
                                    listLayout = listLayout,
                                )
                            }
                        }
                        if (shelf.title == PLAYLISTS) addExtraPlaylistShelves()
                    }
                }
            }
            if (state !is UiState.Success) {
                addPinnedShelf()
                addExtraPlaylistShelves()
            }
        }
    }
}

/** One of the Library's folder rows: the page [item] opens, behind [icon]. */
/** [logo], when set, is drawn in place of [icon] — a service's own mark. */
data class LibraryLink(val item: ShelfItem, val icon: ImageVector, val logo: DrawableResource? = null)

/**
 * The folders as a plain list — icon, name, chevron, hairlines between — the
 * way a music app's library has always opened, rather than as cards that all
 * look alike because none of them has artwork.
 */
@Composable
private fun LibraryLinkList(links: List<LibraryLink>, onClick: (ShelfItem) -> Unit) {
    Column(Modifier.padding(top = 4.dp, bottom = 22.dp)) {
        links.forEachIndexed { index, link ->
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 54.dp)
                    .clickable { onClick(link.item) }
                    .padding(horizontal = PAGE_GUTTER),
            ) {
                if (link.logo != null) {
                    // A mark, not a glyph: white on dark, black on light, with
                    // its cut-outs left clear.
                    Icon(
                        painter = painterResource(link.logo),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onBackground,
                        modifier = Modifier.size(LINK_ICON_SIZE),
                    )
                } else {
                    Icon(
                        imageVector = link.icon,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(LINK_ICON_SIZE),
                    )
                }
                Spacer(Modifier.width(LINK_ICON_GAP))
                Text(
                    text = link.item.title,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onBackground,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Icon(
                    imageVector = BitChordIcons.ChevronRight,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = .6f),
                    modifier = Modifier.size(20.dp),
                )
            }
            if (index < links.lastIndex) {
                HorizontalDivider(
                    modifier = Modifier.padding(start = PAGE_GUTTER + LINK_ICON_SIZE + LINK_ICON_GAP),
                    thickness = 0.5.dp,
                    color = MaterialTheme.colorScheme.outline,
                )
            }
        }
    }
}

private val LINK_ICON_SIZE = 24.dp
private val LINK_ICON_GAP = 16.dp

/**
 * The one shelf on this page that can be written to: it leads with the tile
 * that creates a playlist, and holding a card gets rename and delete on top of
 * the queue actions every other shelf's menu offers.
 */
@Composable
private fun PlaylistShelf(
    shelf: HomeShelf,
    onItemClick: (ShelfItem) -> Unit,
    onItemLongPress: (ShelfItem) -> Unit,
    onNewPlaylist: (() -> Unit)?,
    onNewSmartPlaylist: (() -> Unit)? = null,
    smartPlaylistLabel: String? = null,

    onImportDevicePlaylist: (() -> Unit)? = null,
    createOnDevice:Boolean=false,
    onShowAll: () -> Unit,
    pinnedPlaylists: List<String> = emptyList(),
    listLayout: Boolean = false,
    orderCollections: (HomeShelf) -> HomeShelf = { it },
    onReorder: ((HomeShelf, String, String) -> Unit)? = null,
) {
    val creationActions: @Composable () -> Unit = {
            if (onNewPlaylist != null) NewShelfCard(
                icon = BitChordIcons.Plus,
                label = stringResource(Res.string.new_playlist),
                subtitle = stringResource(if(createOnDevice)Res.string.saved_on_this_device else Res.string.saved_to_youtube_music),
                onClick = onNewPlaylist, listLayout = listLayout, modifier = if (listLayout) Modifier.fillMaxWidth() else Modifier.width(SHELF_CARD_WIDTH),
            )
            if (onNewSmartPlaylist != null && smartPlaylistLabel != null) NewShelfCard(
                icon = BitChordIcons.Plus,
                label = smartPlaylistLabel,
                subtitle = stringResource(Res.string.saved_on_this_device),
                onClick = onNewSmartPlaylist, listLayout = listLayout, modifier = if (listLayout) Modifier.fillMaxWidth() else Modifier.width(SHELF_CARD_WIDTH),
            )
            if(onImportDevicePlaylist!=null) NewShelfCard(icon=BitChordIcons.Download,
                label=if(java.util.Locale.getDefault().language=="pt") "Importar playlist" else "Import playlist",
                subtitle="M3U · CSV",onClick=onImportDevicePlaylist, listLayout = listLayout, modifier = if (listLayout) Modifier.fillMaxWidth() else Modifier.width(SHELF_CARD_WIDTH))
    }
    val creationCards: @Composable () -> Unit = {
        if (listLayout) Column { creationActions() }
        else Row(horizontalArrangement = Arrangement.spacedBy(LIBRARY_GRID_SPACING)) { creationActions() }
    }

    val hasPlaylists = shelf.items.isNotEmpty()

    LibraryGridShelf(
        shelf = shelf,
        onItemClick = onItemClick,
        onItemLongPress = onItemLongPress,
        onShowAll = onShowAll,
        pinnedPlaylists = pinnedPlaylists,
        listLayout = listLayout,
        orderCollections = orderCollections, onReorder = onReorder,
        leadingCard = if (!hasPlaylists) creationCards else null,
        trailingCard = if (hasPlaylists) creationCards else null,
    )
}

/** A Library shelf's preview row never swipes past this many cards. */
private const val LIBRARY_ROW_MAX_ITEMS = 5

/**
 * A Library shelf: a sideways-scrolling row of [SHELF_CARD_WIDTH] cards, the
 * same as every other shelf, but stopped at [LIBRARY_ROW_MAX_ITEMS] rather
 * than left to run the shelf's whole length — with a "Show all" beside the
 * title whenever there's more than that, opening the rest as a
 * vertically-scrolling grid instead. See [LibraryGridPage].
 *
 * [leadingCard], if given, occupies the first slot and counts against that
 * cap — see [PlaylistShelf].
 */
@Composable
internal fun LibraryGridShelf(
    shelf: HomeShelf,
    onItemClick: (ShelfItem) -> Unit,
    onItemLongPress: (ShelfItem) -> Unit,
    onShowAll: () -> Unit,
    leadingCard: (@Composable () -> Unit)? = null,
    trailingCard: (@Composable () -> Unit)? = null,
    pinnedPlaylists: List<String> = emptyList(),
    listLayout: Boolean = false,
    orderCollections: (HomeShelf) -> HomeShelf = { it },
    onReorder: ((HomeShelf, String, String) -> Unit)? = null,
) {
    val activePlaylist = LocalPlayingCollectionId.current
    val extraCount = (if (leadingCard != null) 1 else 0) + (if (trailingCard != null) 1 else 0)
    val orderedShelf = orderCollections(if (shelf.moreBrowseId == "wavefold:organization:index") shelf else shelf.pinnedFirst(pinnedPlaylists))
    val drag = remember(listLayout, shelf.title) { LibraryCardDrag(if (listLayout) LibraryCardDrag.DragAxis.Vertical else LibraryCardDrag.DragAxis.Horizontal) }
    val drop: ((String, String) -> Unit)? = onReorder?.let { callback -> { from, to -> callback(orderedShelf, from, to) } }
    val visibleItems = orderedShelf.items.take((LIBRARY_ROW_MAX_ITEMS - extraCount).coerceAtLeast(0))
    val cardKeys = remember(visibleItems) { shelfCardKeys(visibleItems) }
    Column(Modifier.padding(bottom = 26.dp)) {
        SectionHeader(
            title = shelf.title,
            subtitle = shelf.subtitle,
            onShowAll = onShowAll.takeIf { shelf.items.size + extraCount > LIBRARY_ROW_MAX_ITEMS },
        )
        if (listLayout) {
            Column(Modifier.fillMaxWidth().padding(horizontal = PAGE_GUTTER)) {
                leadingCard?.invoke()
                visibleItems.forEachIndexed { index, item ->
                    androidx.compose.runtime.key(cardKeys[index]) {
                        ReorderableLibraryCard(item, { onItemClick(item) }, { onItemLongPress(item) },
                            modifier = Modifier.fillMaxWidth(), isPinned = item.browseId != null && item.browseId in pinnedPlaylists,
                            isCurrent = collectionIsPlaying(item.browseId, activePlaylist), isPlaying = activePlaylist != null, listLayout = true, drag = drag, onReorder = drop)
                    }
                }
                trailingCard?.invoke()
            }
        } else ShelfRow(
            contentPadding = PaddingValues(horizontal = PAGE_GUTTER),
            horizontalArrangement = Arrangement.spacedBy(LIBRARY_GRID_SPACING),
            flingBehavior = ScrollableDefaults.flingBehavior(),
        ) {
            leadingCard?.let { card -> item(key = "leading") { card() } }
            items(visibleItems.size, key = { cardKeys[it] }) { index ->
                val item = visibleItems[index]
                ReorderableLibraryCard(
                    item = item,
                    onClick = { onItemClick(item) },
                    onLongPress = { onItemLongPress(item) },
                    isPinned = item.browseId != null && item.browseId in pinnedPlaylists,
                    isCurrent = collectionIsPlaying(item.browseId, activePlaylist),
                    isPlaying = activePlaylist != null, drag = drag, onReorder = drop,
                )
            }
            trailingCard?.let { card -> item(key = "trailing") { card() } }
        }
    }
}

/**
 * One key per card in a shelf row, unique however the cards repeat. A lazy row
 * throws on a key it has seen twice, and two cards can share a browse id (a
 * shelf that lists one twice) or, with none, a title. Prefixed so no card's
 * key can be the row's "leading" or "trailing" card's.
 */
internal fun shelfCardKeys(items: List<ShelfItem>): List<String> {
    val seen = HashMap<String, Int>()
    return items.map { item ->
        val base = "card:" + (item.browseId ?: item.videoId ?: item.title)
        val count = (seen[base] ?: 0) + 1
        seen[base] = count
        if (count == 1) base else "$base#$count"
    }
}

/**
 * Everything a Library shelf's "Show all" opens onto — the same cards, at the
 * same [libraryGrid] width, run down the screen instead of stopping at one row.
 */
@Composable
fun LibraryGridPage(
    shelf: HomeShelf,
    gridState: LazyGridState,
    onItemClick: (ShelfItem) -> Unit,
    onItemLongPress: (ShelfItem) -> Unit,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
    onNewPlaylist: (() -> Unit)? = null,
    createOnDevice:Boolean=false,
    emptyMessage: String? = null,
    listLayout: Boolean = false,
    orderCollections: (HomeShelf) -> HomeShelf = { it },
    onReorder: ((HomeShelf, String, String) -> Unit)? = null,
) {
    // Re-read live rather than trusting [shelf] to already be sorted: this page
    // is opened from a snapshot (see `AppRoute.LibraryShowAll`), and a
    // pin toggled from this page's own long-press menu must move the card
    // immediately rather than waiting for the row underneath to be revisited.
    val pinnedPlaylists by AppUi.host.pinnedPlaylists.collectAsStateWithLifecycle()
    val librarySort by AppUi.host.librarySort.collectAsStateWithLifecycle()
    // Fixed playlists stay on top even when the other cards are sorted.
    val activePlaylist = LocalPlayingCollectionId.current
    val manual = orderCollections(if (shelf.moreBrowseId == "wavefold:organization:index") shelf else shelf.pinnedFirst(pinnedPlaylists))
    val sortedShelf = if (shelf.moreBrowseId == "wavefold:organization:index" || librarySort == LibrarySort.DEFAULT) manual else manual.sortedForLibrary(librarySort)
    var query by rememberSaveable(shelf.title, shelf.moreBrowseId) { mutableStateOf("") }
    val visibleItems = remember(sortedShelf, query) { sortedShelf.items.filter { it.matchesLibraryQuery(query) } }
    val drag = remember(listLayout, shelf.title, query) { LibraryCardDrag(if (listLayout) LibraryCardDrag.DragAxis.Vertical else LibraryCardDrag.DragAxis.Grid) }
    val drop: ((String, String) -> Unit)? = onReorder?.takeIf { query.isBlank() }?.let { callback -> { from, to -> callback(sortedShelf, from, to) } }
    if (sortedShelf.items.isEmpty() && emptyMessage != null && onNewPlaylist == null) {
        Column(modifier.fillMaxSize().padding(contentPadding).padding(horizontal = PAGE_GUTTER),
            verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
            MessageState(emptyMessage)
        }
        return
    }
    BoxWithConstraints(modifier.fillMaxSize()) {
        val grid = libraryGrid(maxWidth - PAGE_GUTTER * 2)
        LazyVerticalGrid(
            columns = GridCells.Fixed(if (listLayout) 1 else grid.columns),
            state = gridState,
            contentPadding = contentPadding,
            horizontalArrangement = Arrangement.spacedBy(LIBRARY_GRID_SPACING),
            verticalArrangement = Arrangement.spacedBy(if (listLayout) 4.dp else 20.dp),
            modifier = Modifier.padding(horizontal = PAGE_GUTTER),
        ) {
            item(key = "wavefold:shelf-search", span = { GridItemSpan(maxLineSpan) }) {
                LibrarySearchField(query, { query = it }, stringResource(Res.string.library_search_in, localizeShelfTitle(shelf.title)), modifier = Modifier.padding(vertical = 8.dp))
            }
            if (query.isNotBlank() && visibleItems.isEmpty()) {
                item(key = "wavefold:shelf-empty", span = { GridItemSpan(maxLineSpan) }) {
                    MessageState(stringResource(Res.string.library_search_no_matches))
                }
            }
            if (onNewPlaylist != null && query.isBlank()) {
                item(key = "leading") {
                    NewShelfCard(
                        icon = BitChordIcons.Plus,
                        label = stringResource(Res.string.new_playlist),
                        subtitle = stringResource(if(createOnDevice)Res.string.saved_on_this_device else Res.string.saved_to_youtube_music),
                        onClick = onNewPlaylist,
                        modifier = Modifier.fillMaxWidth(),
                        listLayout = listLayout,
                    )
                }
            }
            items(visibleItems, key = { it.browseId ?: it.title }) { item ->
                ReorderableLibraryCard(
                    item = item,
                    onClick = { onItemClick(item) },
                    onLongPress = { onItemLongPress(item) },
                    modifier = Modifier.fillMaxWidth(),
                        listLayout = listLayout,
                    isPinned = item.browseId != null && item.browseId in pinnedPlaylists,
                    isCurrent = collectionIsPlaying(item.browseId, activePlaylist),
                    isPlaying = activePlaylist != null, drag = drag, onReorder = drop,
                )
            }
        }
    }
}

/**
 * A card's title is all a Library shelf carries, so [LibrarySort.DEFAULT] is
 * the only option that isn't alphabetical — everything else sorts on it.
 */
private fun HomeShelf.sortedForLibrary(sort: LibrarySort): HomeShelf = when (sort) {
    LibrarySort.DEFAULT -> this
    LibrarySort.TITLE_ASC -> copy(items = items.sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.title }))
    LibrarySort.TITLE_DESC -> copy(
        items = items.sortedWith(compareByDescending(String.CASE_INSENSITIVE_ORDER) { it.title }),
    )
}

/** The library feed whose cards are the account's own — see [PlaylistShelf]. */
private const val PLAYLISTS = YtMusicRepository.PLAYLISTS_SHELF

internal fun ShelfItem.matchesLibraryQuery(query: String): Boolean {
    val words = query.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
    if (words.isEmpty()) return true
    val haystack = "$title $subtitle"
    return words.all { haystack.contains(it, ignoreCase = true) }
}


@Composable
internal fun LibrarySearchField(
    query: String,
    onQueryChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
) {
    val focus = LocalFocusManager.current
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .fillMaxWidth()
            .height(44.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .padding(horizontal = 12.dp),
    ) {
        Icon(
            Icons.Rounded.Search,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(20.dp),
        )
        Spacer(Modifier.width(10.dp))
        Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
            if (query.isEmpty()) {
                Text(
                    text = placeholder,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            BasicTextField(
                value = query,
                onValueChange = onQueryChange,
                singleLine = true,
                textStyle = MaterialTheme.typography.bodyLarge.copy(color = MaterialTheme.colorScheme.onSurface),
                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { focus.clearFocus() }),
                modifier = Modifier.fillMaxWidth(),
            )
        }
        if (query.isNotEmpty()) {
            IconButton(onClick = { onQueryChange("") }, modifier = Modifier.size(32.dp)) {
                Icon(
                    Icons.Rounded.Close,
                    contentDescription = stringResource(Res.string.clear),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}

