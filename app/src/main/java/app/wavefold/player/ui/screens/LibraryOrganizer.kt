package app.wavefold.player.ui.screens

import app.wavefold.player.ui.components.collectionRowFrame
import app.wavefold.player.ui.components.collectionRowFill
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.activity.compose.BackHandler
import androidx.compose.ui.platform.LocalFocusManager
import app.wavefold.player.ui.components.SheetTopBar
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.foundation.Canvas
import androidx.compose.ui.text.style.TextOverflow
import android.widget.Toast
import app.wavefold.player.ui.icons.SfIcons
import app.wavefold.player.ui.icons.WavefoldIcons
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.wavefold.player.R
import app.wavefold.player.data.FolderColors
import app.wavefold.player.data.OfflinePlaylists
import app.wavefold.player.data.settings.AppSettings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import app.wavefold.player.data.LibraryOrganizationState
import app.wavefold.player.data.LibraryOrganizationStore
import app.wavefold.player.data.PlaylistFolder
import app.wavefold.player.data.YtMusicRepository
import app.wavefold.player.data.model.HomeShelf
import app.wavefold.player.data.model.LibraryPage
import app.wavefold.player.data.model.ShelfItem
import app.wavefold.player.data.model.UiState
import app.wavefold.player.ui.components.WavefoldFormField
import app.wavefold.player.ui.components.ActionRow
import app.wavefold.player.ui.components.ActionRowStyle
import app.wavefold.player.ui.components.IosMenuSeparator
import app.wavefold.player.ui.components.LocalActionRowStyle
import app.wavefold.player.ui.components.ConfirmationAlert
import dev.chrisbanes.haze.HazeState

internal sealed interface OrganizerDialog {
    data class EditFolder(val folder: PlaylistFolder?, val movePlaylist: String? = null) : OrganizerDialog
    data class Organize(val id: String, val title: String) : OrganizerDialog
    data class DeleteFolder(val folder: PlaylistFolder) : OrganizerDialog
}

/** A folder is a view of the existing collection cards, never a second playlist store. */
internal class LibraryOrganizerUi(
    val state: LibraryOrganizationState,
    val allCards: List<ShelfItem>,
    val rootLocal: List<ShelfItem>,
    val remote: UiState<LibraryPage>,
    val foldersShelf: HomeShelf,
    val pinnedShelf: HomeShelf?,
    private val pinnedIds: List<String>,
    val visibleMixes: HomeShelf?,
    val visibleRecaps: HomeShelf?,
    private val archiveTitle: String,
    private val dialog: MutableState<OrganizerDialog?>,
) {
    val extraShelves: List<HomeShelf> get() = listOfNotNull(visibleMixes, visibleRecaps, foldersShelf)
    fun canOrganize(id: String): Boolean = allCards.any { it.browseId == id }
    fun organize(id: String, title: String) { dialog.value = OrganizerDialog.Organize(id, title) }
    /** Uses the exact same HeldContextMenu/ActionRow surface as other Library cards. */
    @Composable
    fun FolderMenu(folderId: String, onDismiss: () -> Unit, onOpen: () -> Unit) {
        val folder = state.folders.firstOrNull { it.id == folderId } ?: return
        val context = LocalContext.current
        val pins by AppSettings.pinnedPlaylists.collectAsStateWithLifecycle()
        val cardId = LibraryOrganizationStore.FOLDER_PREFIX + folder.id
        val pinned = cardId in pins
        var confirmingDelete by remember(folderId) { mutableStateOf(false) }
        CompositionLocalProvider(LocalActionRowStyle provides ActionRowStyle.Menu) {
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState())) {
                ActionRow(SfIcons.Open, stringResource(R.string.wavefold_folder_open), onClick = onOpen)
                IosMenuSeparator()
                ActionRow(SfIcons.Pencil, stringResource(R.string.wavefold_edit_folder)) {
                    onDismiss(); dialog.value = OrganizerDialog.EditFolder(folder)
                }
                ActionRow(WavefoldIcons.Pin, stringResource(if (pinned) R.string.wavefold_folder_unpin else R.string.wavefold_folder_pin)) {
                    if (!AppSettings.togglePinnedPlaylist(cardId) && !pinned)
                        Toast.makeText(context, context.getString(R.string.wavefold_pin_limit, AppSettings.MAX_PINNED_PLAYLISTS), Toast.LENGTH_SHORT).show()
                    onDismiss()
                }
                IosMenuSeparator()
                if (confirmingDelete) {
                    ActionRow(SfIcons.Trash, stringResource(R.string.wavefold_folder_delete_confirm),
                        tint = MaterialTheme.colorScheme.error, description = stringResource(R.string.wavefold_folder_delete_detail, folder.title)) {
                        onDismiss(); LibraryOrganizationStore.deleteFolder(folder.id); AppSettings.unpinPlaylist(cardId)
                    }
                } else ActionRow(SfIcons.Trash, stringResource(R.string.wavefold_folder_delete)) { confirmingDelete = true }
            }
        }
    }
    fun openCard(id: String): HomeShelf? {
        if (id == LibraryOrganizationStore.CREATE_CARD) {
            dialog.value = OrganizerDialog.EditFolder(null)
            return null
        }
        return page(id)
    }
    fun page(id: String): HomeShelf? = when (id) {
        LibraryOrganizationStore.INDEX_CARD -> foldersShelf
        LibraryOrganizationStore.ARCHIVE_CARD -> HomeShelf(archiveTitle, allCards.filter { it.browseId in state.archived }, moreBrowseId = id)
        else -> LibraryOrganizationStore.folderId(id)?.let { folderId ->
            val folder = state.folders.firstOrNull { it.id == folderId } ?: return@let null
            HomeShelf(folder.title, allCards.filter { state.visibleInFolder(it.browseId, folderId, pinnedIds) }, moreBrowseId = id)
        }
    }
    fun root(shelf: HomeShelf): HomeShelf = shelf.copy(items = shelf.items.filter { state.visibleAtRoot(it.browseId, pinnedIds) })
    private fun orderScope(shelf: HomeShelf): String? = when {
        shelf.moreBrowseId == LibraryOrganizationStore.ARCHIVE_CARD -> null
        shelf.moreBrowseId == LibraryOrganizationStore.INDEX_CARD -> "folders"
        LibraryOrganizationStore.folderId(shelf.moreBrowseId) != null -> shelf.moreBrowseId
        shelf.title == YtMusicRepository.PLAYLISTS_SHELF -> "playlists"
        shelf.title == pinnedShelf?.title -> "pinned"
        shelf.title == visibleMixes?.title -> "mixes"
        shelf.title == visibleRecaps?.title -> "recaps"
        else -> null
    }
    private fun realId(item: ShelfItem): String? =
        item.browseId?.takeUnless { it == LibraryOrganizationStore.CREATE_CARD || it == LibraryOrganizationStore.ARCHIVE_CARD }
    fun canReorder(shelf: HomeShelf): Boolean = orderScope(shelf) != null && shelf.items.count { realId(it) != null } > 1
    fun ordered(shelf: HomeShelf): HomeShelf {
        val scope = orderScope(shelf) ?: return shelf
        val cards = shelf.items.mapNotNull { c -> realId(c)?.let { it to c } }.toMap()
        val ordered = state.orderedCards(scope, cards.keys.toList()).mapNotNull(cards::get)
        return shelf.copy(items = ordered + shelf.items.filter { realId(it) == null })
    }
    fun reorder(shelf: HomeShelf, from: String, to: String) {
        val scope = orderScope(shelf) ?: return
        val visible = shelf.items.mapNotNull(::realId).distinct()
        val baseline = when (scope) {
            "folders" -> state.folders.map { LibraryOrganizationStore.FOLDER_PREFIX + it.id }
            "pinned" -> pinnedIds
            "playlists" -> allCards.mapNotNull(::realId).filterNot { OfflinePlaylists.isAutomaticPage(it) || it.startsWith(OfflinePlaylists.PREFIX + OfflinePlaylists.RECAP_PREFIX) }
            "mixes" -> allCards.mapNotNull(::realId).filter(OfflinePlaylists::isAutomaticPage)
            "recaps" -> allCards.mapNotNull(::realId).filter { it.startsWith(OfflinePlaylists.PREFIX + OfflinePlaylists.RECAP_PREFIX) }
            else -> allCards.mapNotNull(::realId).filter { state.placements[it] == LibraryOrganizationStore.folderId(scope) }
        }
        if (from in visible && to in visible) {
            LibraryOrganizationStore.reorderCards(scope, visible, baseline, from, to)
            app.wavefold.player.data.settings.AppSettings.setLibrarySort(app.wavefold.player.data.settings.LibrarySort.DEFAULT)
        }
    }
    @Composable
    fun Dialogs(hazeState: HazeState) {
        when (val current = dialog.value) {
            is OrganizerDialog.EditFolder -> FolderEditor(current.folder,
                onDismiss = { dialog.value = null },
                onSave = { title, color ->
                    LibraryOrganizationStore.saveFolder(current.folder?.id, title, color, current.movePlaylist).also {
                        if (it) dialog.value = null
                    }
                },
                onDelete = current.folder?.let { folder -> { dialog.value = OrganizerDialog.DeleteFolder(folder) } })
            is OrganizerDialog.Organize -> OrganizePlaylistDialog(current.title, current.id, state,
                onDismiss = { dialog.value = null },
                onCreate = { dialog.value = OrganizerDialog.EditFolder(null, current.id) })
            is OrganizerDialog.DeleteFolder -> {
                BackHandler { dialog.value = null }
                ConfirmationAlert(
                    hazeState = hazeState,
                    title = stringResource(R.string.wavefold_folder_delete),
                    description = stringResource(R.string.wavefold_folder_delete_detail, current.folder.title),
                    confirmLabel = stringResource(R.string.wavefold_folder_delete),
                    onConfirm = { LibraryOrganizationStore.deleteFolder(current.folder.id)
                        AppSettings.unpinPlaylist(LibraryOrganizationStore.FOLDER_PREFIX + current.folder.id); dialog.value = null },
                    onDismiss = { dialog.value = null },
                )
            }
            null -> Unit
        }
    }
}

@Composable
internal fun rememberLibraryOrganizer(
    localCards: List<ShelfItem>, mixCards: List<ShelfItem>, recapCards: List<ShelfItem>,
    remote: UiState<LibraryPage>, signedIn: Boolean,
): LibraryOrganizerUi {
    val context = LocalContext.current
    remember(context.applicationContext) { LibraryOrganizationStore.init(context.applicationContext) }
    val state by LibraryOrganizationStore.state.collectAsStateWithLifecycle()
    val dialog = remember { mutableStateOf<OrganizerDialog?>(null) }
    val remoteCards = if (signedIn) (remote as? UiState.Success)?.data?.shelves.orEmpty()
        .filter { it.title == YtMusicRepository.PLAYLISTS_SHELF }.flatMap { it.items } else emptyList()
    val all = (localCards + remoteCards + mixCards + recapCards).distinctBy { it.browseId ?: it.title }
    val pinnedIds by AppSettings.pinnedPlaylists.collectAsStateWithLifecycle()
    val rootLocal = localCards.filter { state.visibleAtRoot(it.browseId, pinnedIds) }
    val filteredRemote = if (remote is UiState.Success) UiState.Success(remote.data.copy(shelves = remote.data.shelves.map { shelf ->
        if (shelf.title == YtMusicRepository.PLAYLISTS_SHELF) shelf.copy(items = shelf.items.filter { state.visibleAtRoot(it.browseId, pinnedIds) }) else shelf
    })) else remote
    fun art(id: Int) = "android.resource://${context.packageName}/$id"
    val folders = state.folders.map { folder -> key(folder.id) {
        val size = all.count { state.visibleInFolder(it.browseId, folder.id, pinnedIds) }
        ShelfItem(folder.title, pluralStringResource(R.plurals.wavefold_playlist_count, size, size),
            folderArtworkUrl(folder.color), null, LibraryOrganizationStore.FOLDER_PREFIX + folder.id)
    } }
    val cardsById = (all + folders).mapNotNull { card -> card.browseId?.let { it to card } }.toMap()
    val pinnedCards = state.visiblePins(pinnedIds, cardsById.keys).mapNotNull(cardsById::get)
    val pinnedShelf = pinnedCards.takeIf { it.isNotEmpty() }?.let {
        HomeShelf(stringResource(R.string.wavefold_pinned_playlists), it)
    }
    val archiveTitle = stringResource(R.string.wavefold_archived_playlists)
    val archiveSize = all.count { it.browseId in state.archived }
    val archive = if (state.archived.isNotEmpty()) listOf(ShelfItem(archiveTitle,
        pluralStringResource(R.plurals.wavefold_playlist_count, archiveSize, archiveSize),
        art(R.drawable.wavefold_folder_archive), null, LibraryOrganizationStore.ARCHIVE_CARD)) else emptyList()
    val create = ShelfItem(stringResource(R.string.wavefold_new_folder), stringResource(R.string.wavefold_folder_create_hint),
        art(R.drawable.wavefold_folder_new), null, LibraryOrganizationStore.CREATE_CARD)
    val foldersShelf = HomeShelf(stringResource(R.string.wavefold_folders), folders.filterNot { it.browseId in pinnedIds } + archive + create,
        moreBrowseId = LibraryOrganizationStore.INDEX_CARD)
    val visibleMixes = mixCards.filter { state.visibleAtRoot(it.browseId, pinnedIds) }.takeIf { it.isNotEmpty() }?.let {
        HomeShelf(stringResource(R.string.wavefold_auto_mixes), it)
    }
    val visibleRecaps = recapCards.filter { state.visibleAtRoot(it.browseId, pinnedIds) }.takeIf { it.isNotEmpty() }?.let {
        HomeShelf(stringResource(if (it.size == 1) R.string.wavefold_recap else R.string.wavefold_recaps), it)
    }
    return LibraryOrganizerUi(state, all, rootLocal, filteredRemote, foldersShelf, pinnedShelf, pinnedIds, visibleMixes, visibleRecaps, archiveTitle, dialog)
}

@Composable
private fun folderArtworkUrl(token: String): String {
    val context = LocalContext.current
    val fallback = "android.resource://${context.packageName}/${R.drawable.wavefold_folder_blue}"
    val legacy = when (token) {
        "blue" -> R.drawable.wavefold_folder_blue
        "rose" -> R.drawable.wavefold_folder_rose
        "green" -> R.drawable.wavefold_folder_green
        "amber" -> R.drawable.wavefold_folder_amber
        "slate" -> R.drawable.wavefold_folder_slate
        "lilac" -> R.drawable.wavefold_folder_lilac
        else -> null
    }
    if (legacy != null) return "android.resource://${context.packageName}/$legacy"
    val spec = remember(token) { FolderColors.parse(token) ?: FolderColors.legacy.getValue("blue") }
    val url by produceState(fallback, context, token) {
        value = withContext(Dispatchers.IO) { FolderColorArtwork.url(context.applicationContext, spec) } ?: fallback
    }
    return url
}

/** Full-height editor, using the very same top bar and sheet as New Playlist. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FolderEditor(
    folder: PlaylistFolder?, onDismiss: () -> Unit, onSave: (String, String) -> Boolean, onDelete: (() -> Unit)?,
) {
    var name by rememberSaveable(folder?.id) { mutableStateOf(folder?.title.orEmpty()) }
    var color by rememberSaveable(folder?.id) { mutableStateOf(folder?.color ?: "blue") }
    var error by rememberSaveable(folder?.id) { mutableStateOf(false) }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val focus = LocalFocusManager.current
    val dismiss = { focus.clearFocus(); onDismiss() }
    val submit = {
        if (name.isNotBlank()) {
            focus.clearFocus()
            error = !onSave(name, color)
        }
    }
    ModalBottomSheet(
        onDismissRequest = dismiss, sheetState = sheetState,
        shape = RectangleShape, containerColor = MaterialTheme.colorScheme.background,
        dragHandle = null, contentWindowInsets = { WindowInsets(0, 0, 0, 0) },
        properties = ModalBottomSheetProperties(shouldDismissOnBackPress = false),
    ) {
        BackHandler(onBack = dismiss)
        Column(Modifier.fillMaxSize().statusBarsPadding().imePadding().navigationBarsPadding()) {
            SheetTopBar(
                leadingIcon = SfIcons.Close,
                leadingDescription = stringResource(R.string.close),
                onLeading = dismiss, confirmDescription = stringResource(R.string.wavefold_folder_save),
                confirmEnabled = name.isNotBlank(), onConfirm = submit,
                title = {
                    Column(Modifier.weight(1f)) {
                        Text(stringResource(if (folder == null) R.string.wavefold_new_folder else R.string.wavefold_edit_folder),
                            style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onBackground)
                        Text(stringResource(R.string.wavefold_folder_saved_locally),
                            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            )
            HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outline)
            Column(Modifier.fillMaxWidth().weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 22.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)) {
                WavefoldFormField(name, { name = it.take(80); error = false },
                    label = stringResource(R.string.wavefold_folder_name), modifier = Modifier.fillMaxWidth())
                if (error) Text(stringResource(R.string.wavefold_folder_name_error), color = MaterialTheme.colorScheme.error)
                FolderColorPicker(color, onChange = { color = it })
                onDelete?.let { action -> FolderOption(stringResource(R.string.wavefold_folder_delete), SfIcons.DeleteSweep, action, danger = true) }
                Spacer(Modifier.height(12.dp))
            }
        }
    }
}

/** Rounded destination row consistent with the library collection list. */
@Composable
private fun FolderOption(
    label: String, icon: ImageVector, onClick: () -> Unit,
    selected: Boolean = false, enabled: Boolean = true, danger: Boolean = false,
    folder: PlaylistFolder? = null,
) {
    val theme = MaterialTheme.colorScheme
    val ink = if (danger) theme.error else theme.onBackground
    Row(Modifier.collectionRowFrame(collectionRowFill(), horizontal = 0.dp).clickable(enabled = enabled, onClick = onClick)
        .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        if (folder != null) {
            val spec = FolderColors.parse(folder.color) ?: FolderColors.legacy.getValue("blue")
            Canvas(Modifier.size(44.dp).clip(RoundedCornerShape(7.dp))) {
                drawIntoCanvas { FolderColorArtwork.draw(it.nativeCanvas, size.width, spec) }
            }
        } else Box(Modifier.size(44.dp).clip(RoundedCornerShape(7.dp)).background(theme.surfaceVariant), contentAlignment = Alignment.Center) {
            Icon(icon, null, tint = ink.copy(alpha = if (enabled) 1f else 0.38f), modifier = Modifier.size(22.dp))
        }
        Text(label, style = MaterialTheme.typography.bodyLarge, color = ink.copy(alpha = if (enabled) 1f else 0.38f),
            modifier = Modifier.weight(1f), maxLines = 2, overflow = TextOverflow.Ellipsis)
        if (selected) Icon(SfIcons.Check, null, tint = theme.onSurface, modifier = Modifier.size(20.dp))
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun OrganizePlaylistDialog(title: String, id: String, state: LibraryOrganizationState, onDismiss: () -> Unit, onCreate: () -> Unit) {
    val archived = id in state.archived
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState,
        shape = RectangleShape, containerColor = MaterialTheme.colorScheme.background, dragHandle = null,
        contentWindowInsets = { WindowInsets(0, 0, 0, 0) },
        properties = ModalBottomSheetProperties(shouldDismissOnBackPress = false)) {
        BackHandler(onBack = onDismiss)
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
            SheetTopBar(leadingIcon = SfIcons.Close, leadingDescription = stringResource(R.string.close), onLeading = onDismiss,
                confirmDescription = stringResource(R.string.close), confirmEnabled = true, onConfirm = onDismiss,
                title = { Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.wavefold_organize_playlist), style = MaterialTheme.typography.titleMedium)
                    Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                } })
            HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outline)
            Column(Modifier.fillMaxWidth().weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 22.dp, vertical = 12.dp)) {
                Text(stringResource(R.string.wavefold_move_to), style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(vertical = 8.dp))
                FolderOption(stringResource(R.string.wavefold_move_root), SfIcons.LibraryMusic,
                    { LibraryOrganizationStore.move(id, null); onDismiss() }, selected = !archived && state.placements[id] == null)
                state.folders.forEach { folder ->
                    FolderOption(folder.title, SfIcons.Folder,
                        { LibraryOrganizationStore.move(id, folder.id); onDismiss() },
                        selected = !archived && state.placements[id] == folder.id, folder = folder)
                }
                FolderOption(stringResource(R.string.wavefold_new_folder), SfIcons.Add, onCreate)
                Spacer(Modifier.height(12.dp))
                FolderOption(stringResource(if (archived) R.string.wavefold_restore_playlist else R.string.wavefold_archive_playlist), SfIcons.YourData, {
                    if (archived) LibraryOrganizationStore.restore(id) else LibraryOrganizationStore.archive(id)
                    onDismiss()
                })
                Text(stringResource(R.string.wavefold_archive_explanation), style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(16.dp))
            }
        }
    }
}
