package app.wavefold.player.data

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.util.UUID

/** Local display preferences only, addressed by stable playlist browse IDs. */
@Serializable
internal data class PlaylistFolder(val id: String, val title: String, val color: String = "blue")

@Serializable
internal data class LibraryOrganizationState(
    val folders: List<PlaylistFolder> = emptyList(),
    val placements: Map<String, String> = emptyMap(),
    val archived: Set<String> = emptySet(),
    val collectionOrders: Map<String, List<String>> = emptyMap(),
) {
    /** Pinned shortcuts include folders' contents, but never expose archived items. */
    fun visiblePins(ids: List<String>, available: Set<String>): List<String> =
        ids.distinct().filter { it in available && it !in archived }
    fun root(id: String?): Boolean = id == null || (id !in archived && id !in placements)
    fun visibleAtRoot(id: String?, pins: List<String>): Boolean =
        root(id) && id !in pins
    fun visibleInFolder(id: String?, folderId: String, pins: List<String>): Boolean =
        inFolder(id, folderId) && id !in pins
    fun inFolder(id: String?, folderId: String): Boolean =
        id != null && id !in archived && placements[id] == folderId

    fun move(id: String, folderId: String?): LibraryOrganizationState {
        if (id.isBlank() || (folderId != null && folders.none { it.id == folderId })) return this
        val updated = if (folderId == null) placements - id else placements + (id to folderId)
        return copy(placements = updated, archived = archived - id)
    }
    fun archive(id: String): LibraryOrganizationState = if (id.isBlank()) this else copy(archived = archived + id)
    fun restore(id: String): LibraryOrganizationState = copy(archived = archived - id)
    fun moveFolder(id: String, offset: Int): LibraryOrganizationState {
        val from = folders.indexOfFirst { it.id == id }
        if (from < 0 || offset !in listOf(-1, 1) || from + offset !in folders.indices) return this
        val ordered = folders.toMutableList()
        ordered.add(from + offset, ordered.removeAt(from))
        return copy(folders = ordered)
    }
    /** Pinning is a view change, not a move. Hidden folders retain their original slots. */
    fun visibleFolders(pins: List<String>): List<PlaylistFolder> =
        folders.filterNot { LibraryOrganizationStore.FOLDER_PREFIX + it.id in pins }
    fun moveVisibleFolder(id: String, offset: Int, pins: List<String>): LibraryOrganizationState {
        val visible = visibleFolders(pins)
        val index = visible.indexOfFirst { it.id == id }
        if (index < 0 || offset !in listOf(-1, 1) || index + offset !in visible.indices) return this
        val target = visible[index + offset]
        val from = folders.indexOfFirst { it.id == id }
        val to = folders.indexOfFirst { it.id == target.id }
        val ordered = folders.toMutableList()
        ordered[from] = folders[to]
        ordered[to] = folders[from]
        return copy(folders = ordered)
    }
    fun orderedCards(scope: String, ids: List<String>): List<String> {
        val saved = collectionOrders[scope].orEmpty()
        return saved.filter { it in ids } + ids.filterNot { it in saved }
    }

    /** Reorder only the visible slots; pins and archives keep their former positions. */
    fun reorderCards(scope: String, visible: List<String>, baseline: List<String>, from: String, to: String): LibraryOrganizationState {
        if (from == to || from !in visible || to !in visible || visible.distinct().size != visible.size) return this
        val moved = visible.toMutableList()
        moved.add(visible.indexOf(to), moved.removeAt(visible.indexOf(from)))
        val current = (collectionOrders[scope].orEmpty() + baseline + visible).distinct()
        val replacement = moved.iterator()
        val updated = current.map { if (it in visible) replacement.next() else it }
        return copy(collectionOrders = collectionOrders + (scope to updated))
    }
    fun removeFolder(id: String): LibraryOrganizationState =
        copy(folders = folders.filterNot { it.id == id }, placements = placements.filterValues { it != id },
            collectionOrders = collectionOrders.filterKeys { it != LibraryOrganizationStore.FOLDER_PREFIX + id }.mapValues { (_, ids) -> ids - (LibraryOrganizationStore.FOLDER_PREFIX + id) })
    fun forgetPlaylist(id: String): LibraryOrganizationState =
        copy(placements = placements - id, archived = archived - id, collectionOrders = collectionOrders.mapValues { (_, ids) -> ids - id })
    fun putFolder(folder: PlaylistFolder): LibraryOrganizationState? {
        val title = folder.title.trim()
        if (title.isBlank() || title.length > 80 || folders.any { it.id != folder.id && it.title.equals(title, true) }) return null
        val clean = folder.copy(title = title, color = FolderColors.normalized(folder.color))
        return copy(folders = if (folders.any { it.id == clean.id }) folders.map { if (it.id == clean.id) clean else it } else folders + clean)
    }
}

/** Stores names, colors and membership, never audio or copies of playlists. */
internal object LibraryOrganizationStore {
    const val FOLDER_PREFIX = "wavefold:folder:"
    const val CREATE_CARD = "wavefold:organization:create"
    const val ARCHIVE_CARD = "wavefold:organization:archive"
    const val INDEX_CARD = "wavefold:organization:index"
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val _state = MutableStateFlow(LibraryOrganizationState())
    val state = _state.asStateFlow()
    private lateinit var prefs: SharedPreferences
    @Synchronized
    fun init(context: Context) {
        if (this::prefs.isInitialized) return
        prefs = context.getSharedPreferences("wavefold_library_organization_v1", Context.MODE_PRIVATE)
        _state.value = runCatching {
            prefs.getString("organization", null)?.let { json.decodeFromString(LibraryOrganizationState.serializer(), it) }
        }.getOrNull() ?: LibraryOrganizationState()
    }
    @Synchronized
    internal fun exportBackupJson(): String =
        json.encodeToString(LibraryOrganizationState.serializer(), _state.value)

    internal fun validateBackupJson(raw: String): LibraryOrganizationState {
        val value = json.decodeFromString(LibraryOrganizationState.serializer(), raw)
        val ids = value.folders.map { it.id }.toSet()
        require(ids.size == value.folders.size)
        require(value.folders.all { it.id.isNotBlank() && it.id.length <= 256 &&
            it.title.isNotBlank() && it.title.length <= 80 && FolderColors.parse(it.color) != null })
        require(value.placements.values.all { it in ids })
        return value
    }

    @Synchronized
    internal fun restoreBackupState(value: LibraryOrganizationState): Boolean {
        if (!this::prefs.isInitialized) return false
        if (!prefs.edit().putString("organization", json.encodeToString(LibraryOrganizationState.serializer(), value)).commit()) return false
        _state.value = value
        return true
    }

    fun folderId(cardId: String?): String? = cardId?.takeIf { it.startsWith(FOLDER_PREFIX) }?.removePrefix(FOLDER_PREFIX)
    fun isCard(id: String?): Boolean = folderId(id) != null || id == CREATE_CARD || id == ARCHIVE_CARD || id == INDEX_CARD

    @Synchronized
    private fun edit(action: (LibraryOrganizationState) -> LibraryOrganizationState) {
        if (!this::prefs.isInitialized) return
        val next = action(_state.value)
        if (next == _state.value) return
        _state.value = next
        prefs.edit().putString("organization", json.encodeToString(LibraryOrganizationState.serializer(), next)).apply()
    }

    @Synchronized
    fun saveFolder(id: String?, title: String, color: String, playlistToMove: String?): Boolean {
        if (!this::prefs.isInitialized) return false
        val folderId = id ?: UUID.randomUUID().toString()
        val created = _state.value.putFolder(PlaylistFolder(folderId, title, color)) ?: return false
        edit { if (playlistToMove != null) created.move(playlistToMove, folderId) else created }
        return true
    }
    fun move(id: String, folderId: String?) = edit { it.move(id, folderId) }
    fun archive(id: String) = edit { it.archive(id) }
    fun restore(id: String) = edit { it.restore(id) }
    fun reorderFolder(id: String, offset: Int, pins: List<String>) = edit { it.moveVisibleFolder(id, offset, pins) }
    fun reorderCards(scope: String, visible: List<String>, baseline: List<String>, from: String, to: String) =
        edit { it.reorderCards(scope, visible, baseline, from, to) }
    fun deleteFolder(id: String) = edit { it.removeFolder(id) }
    fun forget(id: String) = edit { it.forgetPlaylist(id) }
}
