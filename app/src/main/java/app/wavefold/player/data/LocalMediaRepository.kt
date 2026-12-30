package app.wavefold.player.data

import android.Manifest
import android.content.ContentUris
import android.content.Context
import android.content.pm.PackageManager
import android.database.ContentObserver
import android.database.Cursor
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.os.CancellationSignal
import android.os.SystemClock
import android.provider.DocumentsContract
import android.provider.MediaStore
import android.provider.OpenableColumns
import app.wavefold.player.data.DebugLog as Log
import androidx.core.content.ContextCompat
import app.wavefold.player.data.model.Song
import app.wavefold.player.data.settings.AppSettings
import app.wavefold.player.download.DownloadStore
import app.wavefold.player.download.Downloads
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlin.coroutines.resume
import java.io.File
import java.util.Locale
import kotlinx.coroutines.flow.update

object LocalMediaRepository {

    private const val TAG = "Wavefold"
    private const val MIN_LOCAL_MUSIC_DURATION_MS = 30_000L

    // `mp4` only ever reaches this list as an audio row — MediaStore files a
    // video .mp4 under Video, not Audio — so it is the audio-only MP4s Dolby
    // and Apple music downloads come as (AC-4, E-AC-3, ALAC). `dsf`/`dff` are
    // DSD, which DsdExtractor plays.
    private val localMusicExtensions = setOf(
        "mp3", "m4a", "mp4", "flac", "ogg", "opus", "aac", "adts", "alac", "webm", "dsf", "dff",
    )

    private data class AdvisoryKey(val uri: String, val modified: Long?)
    private val advisoryCache = object : LinkedHashMap<AdvisoryKey, ExplicitAudioTags.FileTags>(512, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<AdvisoryKey, ExplicitAudioTags.FileTags>?) = size > 16_384
    }

    fun withExplicitRating(context: Context, song: Song): Song =
        applyDeclaredAndCatalogue(context, song, localTags(context, song))

    private fun applyDeclaredAndCatalogue(context: Context, song: Song, tags: ExplicitAudioTags.FileTags?): Song {
        // Preserve release type from previously resolved metadata, not advisory
        // ratings. Artist credit matching is a separate operation.
        val tagged = withDeclaredTags(context, song, tags)
        val kind = tagged.localReleaseType ?: LocalCatalogueAdvisory.cached(context, tagged, tags?.catalogueTrackId)?.releaseKind
        val projected = if (tagged.isExplicit == null && tagged.localReleaseExplicit == null && tagged.localReleaseType == kind) tagged
            else tagged.copy(isExplicit = null, localReleaseExplicit = null, localReleaseType = kind)
        return LocalTrackCreditRepository.applyCachedWithDeclared(context, projected, tags?.duplicateArtistByline, tags?.structuredArtistNames.orEmpty())
    }

    private val _declaredAdvisoryUpdates = MutableStateFlow(0)
    internal val declaredAdvisoryUpdates = _declaredAdvisoryUpdates.asStateFlow()

    // Reproject only the rows whose tags or confirmed credits changed. The
    // drain is bounded; an exceptional backlog requests one full pass instead.
    private val changedMetadata = LinkedHashSet<String>()
    private var allMetadataChanged = false

    internal fun noteChangedMetadata(songs: List<Song>): Unit = synchronized(changedMetadata) {
        if (!allMetadataChanged) {
            songs.forEach { it.localUri?.let(changedMetadata::add) }
            if (changedMetadata.size > 50_000) {
                changedMetadata.clear()
                allMetadataChanged = true
            }
        }
        Unit
    }

    internal fun takeChangedMetadata(): Set<String>? = synchronized(changedMetadata) {
        val result = if (allMetadataChanged) null else changedMetadata.toSet()
        allMetadataChanged = false
        changedMetadata.clear()
        result
    }

    /** Preserve object identity for unchanged rows; read persistent metadata in
     * bounded groups. No file opens, network requests or advisory inference. */
    internal suspend fun projectCachedMetadata(context: Context, songs: List<Song>, onlyUris: Set<String>? = null): List<Song> =
        withContext(Dispatchers.IO) {
            if (onlyUris?.isEmpty() == true) return@withContext songs
            var replacement: ArrayList<Song>? = null
            val batchPositions = ArrayList<Int>(256)
            fun applyBatch() {
                if (batchPositions.isEmpty()) return
                val rows = batchPositions.map(songs::get)
                val tags = cachedTagBatch(context, rows)
                val tagged = rows.mapIndexed { index, song -> withDeclaredTags(context, song, tags[index]) }
                val kinds = LocalCatalogueAdvisory.cachedReleaseKinds(context, tagged, tags)
                LocalTrackCreditRepository.prefetch(context, tagged)
                for (i in tagged.indices) {
                    val song = tagged[i]
                    val kind = song.localReleaseType ?: kinds[i]
                    val clean = if (song.isExplicit == null && song.localReleaseExplicit == null && song.localReleaseType == kind) song
                        else song.copy(isExplicit = null, localReleaseExplicit = null, localReleaseType = kind)
                    val projected = LocalTrackCreditRepository.applyCachedWithDeclared(context, clean, tags[i]?.duplicateArtistByline, tags[i]?.structuredArtistNames.orEmpty())
                    val position = batchPositions[i]
                    if (projected != songs[position]) {
                        val target = replacement ?: ArrayList(songs).also { replacement = it }
                        target[position] = projected
                    }
                }
                batchPositions.clear()
            }
            val coroutine = currentCoroutineContext()
            for (index in songs.indices) {
                if ((index and 255) == 0) coroutine.ensureActive()
                val uri = songs[index].localUri ?: continue
                if (onlyUris != null && uri !in onlyUris) continue
                batchPositions.add(index)
                if (batchPositions.size >= 256) applyBatch()
            }
            applyBatch()
            coroutine.ensureActive()
            replacement ?: songs
        }

    private fun cachedTagBatch(context: Context, songs: List<Song>): List<ExplicitAudioTags.FileTags?> {
        val result = MutableList<ExplicitAudioTags.FileTags?>(songs.size) { null }
        val missing = ArrayList<Int>()
        synchronized(advisoryCache) {
            songs.forEachIndexed { i, song ->
                song.localUri?.let { uri ->
                    val hit = advisoryCache[AdvisoryKey(uri, song.localDateModifiedSeconds)]
                    if (hit == null) missing.add(i) else result[i] = hit
                }
            }
        }
        val persisted = LocalTagDiskCache.readMany(context, missing.map(songs::get))
        synchronized(advisoryCache) {
            missing.forEachIndexed { j, i ->
                val song = songs[i]
                val key = AdvisoryKey(song.localUri!!, song.localDateModifiedSeconds)
                val hit = advisoryCache[key] ?: persisted[j]
                if (hit != null) advisoryCache[key] = hit
                result[i] = hit
            }
        }
        return result
    }

    /** The initial MediaStore query never opens thousands of audio files. */
    internal fun cachedExplicitRating(context: Context, song: Song): Song {
        if (song.localUri == null) return song
        val tags = cachedTags(context,song)
        return applyDeclaredAndCatalogue(context,song,tags)
    }

    /** Reuse the cache even after killing/reopening the app. */
    private fun cachedTags(context: Context, song: Song): ExplicitAudioTags.FileTags? {
        val uri = song.localUri ?: return null
        val key = AdvisoryKey(uri,song.localDateModifiedSeconds)
        synchronized(advisoryCache) { advisoryCache[key]?.let { return it } }
        val tags = LocalTagDiskCache.read(context,song) ?: return null
        synchronized(advisoryCache) { advisoryCache[key] = tags }
        return tags
    }

    /** Only a few metadata streams at once. Save completed batches so a
     * cancelled/new-folder import never starts unchanged files over again. */
    internal suspend fun scanDeclaredAdvisories(context: Context, songs: List<Song>) {
        val parallel = app.wavefold.player.deviceResourceBudget(context).tagWorkers
        val pending = ArrayList<Pair<Song, ExplicitAudioTags.FileTags>>(192)
        try {
            for (chunk in songs.asSequence().filter { it.localUri != null }.chunked(48)) {
                currentCoroutineContext().ensureActive()
                val cached = cachedTagBatch(context, chunk)
                val fresh = chunk.filterIndexed { index, _ -> cached[index] == null }
                if (fresh.isEmpty()) continue
                val results = coroutineScope {
                    fresh.chunked((fresh.size + parallel - 1) / parallel).map { part ->
                        async(Dispatchers.IO) {
                            part.map { song ->
                                currentCoroutineContext().ensureActive()
                                localTags(context,song,persist=false)?.let { song to it }
                            }.filterNotNull()
                        }
                    }.awaitAll().flatten()
                }
                pending.addAll(results)
                if (pending.size >= 192) {
                    LocalTagDiskCache.write(context,pending)
                    pending.clear()
                }
                val changed = results.filter { (song,tags) -> withDeclaredTags(context,song,tags) != song || tags.duplicateArtistByline!=null || tags.structuredArtistNames.isNotEmpty() }
                if (changed.isNotEmpty()) {
                    noteChangedMetadata(changed.map { it.first })
                    _declaredAdvisoryUpdates.value++
                }
                delay(5)
            }
        } finally {
            LocalTagDiskCache.write(context,pending)
        }
    }

    private fun withDeclaredTags(context: Context, song: Song, tags: ExplicitAudioTags.FileTags?): Song {
        val releaseDate = tags?.releaseDate ?: song.localReleaseDate
        val albumArtist = tags?.albumArtist ?: song.localAlbumArtist
        val declared = if (tags != null) tags.releaseType else song.localDeclaredReleaseType
        val totalTracks = if (tags != null) tags.totalTracks else song.localReleaseTotalTracks
        val totalDiscs = if (tags != null) tags.totalDiscs else song.localReleaseTotalDiscs
        val releaseType = LocalReleaseKind.resolve(song.title, song.albumName, declared, song.localReleaseType,
            totalTracks, song.trackNumber, song.discNumber, totalDiscs, song.durationText)?.name
        return if (releaseDate == song.localReleaseDate && albumArtist == song.localAlbumArtist &&
            releaseType == song.localReleaseType && declared == song.localDeclaredReleaseType &&
            totalTracks == song.localReleaseTotalTracks && totalDiscs == song.localReleaseTotalDiscs) song
        else song.copy(localReleaseDate = releaseDate, localAlbumArtist = albumArtist, localReleaseType = releaseType,
            localDeclaredReleaseType = declared, localReleaseTotalTracks = totalTracks, localReleaseTotalDiscs = totalDiscs)
    }

    internal fun cachedStructuredArtistNames(context:Context,song:Song):List<String> =
        cachedTags(context,song)?.structuredArtistNames.orEmpty()

    internal fun cachedCatalogueTrackId(context: Context, song: Song): Long? =
        cachedTags(context,song)?.catalogueTrackId
    internal fun cachedDeclaredRating(context: Context, song: Song): Boolean? =
        Downloads.savedExplicitRatingOf(song.videoId) ?: cachedTags(context,song)?.explicit

    // Read artist duplicates along with the existing bounded tag pass. Older
    // cache rows get one lazy upgrade only when automatic writing is enabled.
    internal fun duplicateArtistTag(context: Context, song: Song, inspect:Boolean=false):String? {
        val cached=cachedTags(context,song)
        if(!inspect || cached?.artistCreditsScanned==true)return cached?.duplicateArtistByline
        val fresh=localTags(context,song,force=true)
        if(fresh?.duplicateArtistByline!=null && fresh.duplicateArtistByline!=cached?.duplicateArtistByline) {
            noteChangedMetadata(listOf(song))
            _declaredAdvisoryUpdates.value++
        }
        return fresh?.duplicateArtistByline
    }
    // Only previously unresolved tracks get a one-time identity-tag upgrade.
    internal fun exactCatalogueTrackId(context: Context, song: Song): Long? {
        val cached=cachedTags(context,song)
        if (cached?.identityScanned==true) return cached.catalogueTrackId
        return localTags(context,song,force=true)?.catalogueTrackId
    }

    /** Manual writes can happen within one MediaStore timestamp tick. Refresh
     * the exact old cache key and notify the projection, independent of whether
     * the scanner has already incremented the modified time. */
    internal fun refreshEditedTags(context:Context,song:Song) {
        synchronized(aliasCache) { aliasCache.keys.removeAll { it.uri == song.localUri } }
        runCatching { localTags(context,song,force=true) }
        noteChangedMetadata(listOf(song))
        _declaredAdvisoryUpdates.value++
        invalidateMedia()
    }

    /** Reindex a completed batch without publishing an intermediate list per track. */
    internal fun refreshEditedTagsBatch(context:Context,songs:List<Song>) {
        if(songs.isEmpty())return
        val editedUris = songs.mapNotNull { it.localUri }.toHashSet()
        synchronized(aliasCache) { aliasCache.keys.removeAll { it.uri in editedUris } }
        songs.forEach{song->
            runCatching{localTags(context,song,force=true)}
        }
        noteChangedMetadata(songs)
        _declaredAdvisoryUpdates.value++
        invalidateMedia()
    }

    private fun localTags(context: Context, song: Song, persist: Boolean = true, force: Boolean = false): ExplicitAudioTags.FileTags? {
        val uri = song.localUri ?: return ExplicitAudioTags.FileTags()
        val key = AdvisoryKey(uri, song.localDateModifiedSeconds)
        if (!force) cachedTags(context,song)?.let { return it }
        // Sniff the container, not the extension: SAF paths and some MediaStore
        // entries have no meaningful suffix, and WAV may carry an ID3 chunk.
        val format = song.localPath?.substringAfterLast('.', "")?.lowercase(Locale.ROOT)
        if (!format.isNullOrBlank() && format !in setOf("mp3", "m4a", "mp4", "aac", "adts", "alac", "flac", "wav", "aif", "aiff", "ogg", "opus", "oga")) {
            val empty = ExplicitAudioTags.FileTags()
            synchronized(advisoryCache) { advisoryCache[key] = empty }
            if (persist) LocalTagDiskCache.write(context,listOf(song to empty))
            return empty
        }
        val rated = runCatching {
            val target = Uri.parse(uri)
            if (target.scheme == "file") {
                target.path?.let { path -> File(path).inputStream().use { ExplicitAudioTags.readFileTags(it.channel) } }
            } else context.contentResolver.openFileDescriptor(target, "r")?.let { descriptor ->
                android.os.ParcelFileDescriptor.AutoCloseInputStream(descriptor).use { ExplicitAudioTags.readFileTags(it.channel) }
            }
        }.getOrNull() ?: return null
        synchronized(advisoryCache) { advisoryCache[key] = rated }
        if (persist) LocalTagDiskCache.write(context,listOf(song to rated))
        return rated
    }

    private val nonMusicPathSegments = listOf(
        "/alarms/",
        "/notifications/",
        "/ringtones/",
        "/podcasts/",
        "/audiobooks/",
        "/recordings/",
        "/voice recorder/",
        "/sound_recorder/",
        "/call_rec/",
        "/whatsapp voice notes/",
    )

    /** Check if storage/audio permission is granted to query device local music. */
    fun hasStoragePermission(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.READ_MEDIA_AUDIO,
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.READ_EXTERNAL_STORAGE,
            ) == PackageManager.PERMISSION_GRANTED
        }
    }

    /**
     * Retrieves songs from Music/Wavefold and the legacy download directory, combining app downloads
     * with any local audio files present in that folder.
     *
     * The download record is the better source for a title and a credit — it
     * holds what the catalogue row said, not what a scanner guessed off a
     * filename — but it only started carrying the album at all recently, and
     * an album page's rows never name their own release. So whatever the media
     * scanner read off each file is collected alongside and used to fill the
     * gaps, which is what keeps the Albums tab from being empty for everything
     * downloaded before that field existed.
     */
    suspend fun getDownloadedSongs(context: Context): List<Song> = withContext(Dispatchers.IO) {
        val appDownloads = Downloads.getDownloadedSongs(context)
        val knownUris = appDownloads.mapNotNull { it.localUri }.toSet()
        val extraSongs = mutableListOf<Song>()

        /** uri to what the media scanner read off that file. */
        val scanned = mutableMapOf<String, ScannedTags>()

        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val projection = arrayOf(
                    MediaStore.Audio.Media._ID,
                    MediaStore.Audio.Media.DISPLAY_NAME,
                    MediaStore.Audio.Media.RELATIVE_PATH,
                    MediaStore.Audio.Media.ALBUM,
                    MediaStore.Audio.Media.YEAR,
                    MediaStore.Audio.Media.TRACK,
                    MediaStore.Audio.Media.DATE_ADDED,
                    MediaStore.Audio.Media.DATE_MODIFIED,
                )
                val path = MediaStore.MediaColumns.RELATIVE_PATH
                val selection = "($path LIKE ? OR $path LIKE ?)"
                val selectionArgs = arrayOf("Music/${DownloadStore.FOLDER}/%", "Music/${DownloadStore.LEGACY_FOLDER}/%")

                context.contentResolver.query(
                    MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                    projection,
                    selection,
                    selectionArgs,
                    null,
                )?.use { cursor ->
                    val idCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
                    val nameCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DISPLAY_NAME)
                    val albumCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM)
                    val yearCol = cursor.getColumnIndex(MediaStore.Audio.Media.YEAR)
                    val trackCol = cursor.getColumnIndex(MediaStore.Audio.Media.TRACK)
                    val dateAddedCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DATE_ADDED)
                    val dateModifiedCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DATE_MODIFIED)

                    while (cursor.moveToNext()) {
                        val id = cursor.getLong(idCol)
                        val name = cursor.getString(nameCol) ?: continue
                        val contentUri = ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, id).toString()
                        val tags = ScannedTags(
                            albumName = cursor.getString(albumCol).cleanTag(),
                            artworkUrl = trackArtworkUrl(contentUri),
                            dateAddedSeconds = cursor.getLong(dateAddedCol),
                            dateModifiedSeconds = cursor.getLong(dateModifiedCol),
                            releaseDate = if (yearCol >= 0 && !cursor.isNull(yearCol)) LocalReleaseDates.normalize(cursor.getInt(yearCol).toString()) else null,
                            packedTrack = if (trackCol >= 0 && !cursor.isNull(trackCol)) cursor.getInt(trackCol) else null,
                        )
                        scanned[contentUri] = tags
                        if (contentUri !in knownUris && isAudioFileName(name)) {
                            extraSongs.add(buildSongFromUri(context, contentUri, name, tags))
                        }
                    }
                }
            } else {
                val music = android.os.Environment.getExternalStoragePublicDirectory(
                    android.os.Environment.DIRECTORY_MUSIC,
                )
                listOf(DownloadStore.FOLDER, DownloadStore.LEGACY_FOLDER).forEach { name ->
                    val folder = File(music, name)
                    folder.listFiles()?.forEach { file ->
                        if (file.isFile && isAudioFileName(file.name)) {
                            val uriStr = Uri.fromFile(file).toString()
                            if (uriStr !in knownUris) {
                                val modified = file.lastModified().takeIf { it > 0 }?.div(1_000)
                                extraSongs.add(
                                    buildSongFromUri(
                                        context,
                                        uriStr,
                                        file.name,
                                        ScannedTags(null, null, modified, modified),
                                    ),
                                )
                            }
                        }
                    }
                }
            }
        }.onFailure { Log.w(TAG, "Failed scanning Wavefold download directories: ${it.message}") }

        val filled = appDownloads.map { song ->
            val uri = song.localUri ?: return@map song
            val tags = scanned[uri] ?: return@map song
            song.copy(
                albumName = song.albumName ?: tags.albumName,
                localDateAddedSeconds = tags.dateAddedSeconds,
                localDateModifiedSeconds = tags.dateModifiedSeconds,
                localReleaseDate = song.localReleaseDate ?: tags.releaseDate,
                trackNumber = song.trackNumber ?: trackNumberFromMediaStore(tags.packedTrack),
                discNumber = song.discNumber ?: discNumberFromMediaStore(tags.packedTrack),
            )
        }

        (filled + extraSongs).distinctBy { it.localUri ?: it.videoId }.map { song ->
            withExplicitRating(context, song)
        }
    }

    /**
     * The parts of a scanner row worth reading back — everything else about a
     * download is better known from the record that made it.
     */
    private class ScannedTags(
        val albumName: String?,
        val artworkUrl: String?,
        val dateAddedSeconds: Long?,
        val dateModifiedSeconds: Long?,
        val releaseDate: String? = null,
        val packedTrack: Int? = null,
    )

    /** The selected SAF grant is the only extra scope. Never enumerate other
     * providers, other folders or network storage just to find an alias.
     * MediaStore paths deduplicate rows before any file/metadata open. */
    private data class AliasFingerprint(val uri: String, val modifiedMs: Long, val size: Long)
    private val aliasCache = object : LinkedHashMap<AliasFingerprint, Song>(128, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<AliasFingerprint, Song>?) = size > 2048
    }

    private fun scanUnindexedAacAlac(
        context:Context, treeUri:String, filter:Boolean, indexed:List<Song>,
        signal:CancellationSignal, accept:(Song)->Unit,
    ) {
        if(treeUri.isBlank())return
        val tree=Uri.parse(treeUri)
        if(tree.authority!="com.android.externalstorage.documents")return
        val folder=selectedFolder(treeUri) ?: return
        val root=runCatching { DocumentsContract.getTreeDocumentId(tree) }.getOrNull() ?: return
        val candidates=setOf("aac","adts","alac","m4a","mp4")
        val known=indexed.asSequence().mapNotNull { song ->
            song.localPath?.takeIf { it.substringAfterLast('.', "").lowercase(Locale.ROOT) in candidates }?.normalizedPath()
        }.toHashSet()
        val seenDirs=HashSet<String>()
        val pending=ArrayDeque<String>().apply { add(root) }
        val columns=arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_MIME_TYPE,
            DocumentsContract.Document.COLUMN_LAST_MODIFIED,
            DocumentsContract.Document.COLUMN_SIZE,
        )
        val resolver=context.contentResolver
        while(pending.isNotEmpty()) {
            signal.throwIfCanceled()
            val parent=pending.removeLast()
            if(!seenDirs.add(parent))continue
            val children=DocumentsContract.buildChildDocumentsUriUsingTree(tree,parent)
            try {
                resolver.query(children,columns,null,null,null,signal)?.use { rows ->
                    while(rows.moveToNext()) {
                        signal.throwIfCanceled()
                        val id=rows.getString(0) ?: continue
                        val name=rows.getString(1) ?: continue
                        val type=rows.getString(2)
                        if(type==DocumentsContract.Document.MIME_TYPE_DIR) {
                            if(!name.startsWith("."))pending.add(id)
                            continue
                        }
                        if(name.substringAfterLast('.', "").lowercase(Locale.ROOT) !in candidates)continue
                        // ExternalStorageProvider document IDs retain exact
                        // case. Reconstruct only under the chosen local volume.
                        val volume=id.substringBefore(':')
                        val relative=id.substringAfter(':',"").trim('/')
                        val path=if(volume.equals("primary",true))"/storage/emulated/0/$relative" else "/storage/$volume/$relative"
                        val normalized=path.normalizedPath()
                        if(!isInFolder(path,folder) || normalized in known || isWhatsAppDirectory(path,null))continue
                        if(filter && !isEligibleLocalMusic(0,name,path))continue
                        val uri=DocumentsContract.buildDocumentUriUsingTree(tree,id)
                        val modifiedMs = rows.getLong(3)
                        val size = rows.getLong(4)
                        val fingerprint = AliasFingerprint(uri.toString(), modifiedMs, size)
                        val cached = if (modifiedMs > 0 && size > 0) synchronized(aliasCache) { aliasCache[fingerprint] } else null
                        if (cached != null) {
                            val duration = LocalAdvisoryMatch.seconds(cached.durationText)?.toLong()?.times(1000L) ?: 0L
                            if (!filter || isEligibleLocalMusic(duration,name,path)) {
                                known.add(normalized)
                                accept(cached)
                            }
                            continue
                        }
                        // File aliases can be arbitrary bytes, so identify
                        // actual AAC/ALAC before adopting an unscanned row.
                        val codec=runCatching {
                            resolver.openFileDescriptor(uri,"r",signal)?.let { descriptor ->
                                android.os.ParcelFileDescriptor.AutoCloseInputStream(descriptor).use { LocalAacAlacMetadata.codec(it.channel) }
                            }
                        }.getOrNull() ?: continue
                        if(codec!=LocalAacAlacMetadata.AAC && codec!=LocalAacAlacMetadata.ALAC)continue
                        val modified=modifiedMs.takeIf { it>0 }?.div(1000L)
                        val song=buildSongFromUri(context,uri.toString(),name,localPath=path,modifiedSeconds=modified)
                        val duration=LocalAdvisoryMatch.seconds(song.durationText)?.toLong()?.times(1000L) ?: 0L
                        if(filter && !isEligibleLocalMusic(duration,name,path))continue
                        if (modifiedMs > 0 && size > 0 && song.durationText != null) synchronized(aliasCache) { aliasCache[fingerprint] = song }
                        known.add(normalized)
                        accept(song)
                    }
                }
            } catch(cancelled:android.os.OperationCanceledException) {
                throw cancelled
            } catch(failure:Exception) {
                // A missing/revoked child grant does not discard MediaStore.
                Log.w(TAG,"Local alias folder read failed: ${failure.message}")
            }
        }
    }

    /** What MediaStore writes into a column it has nothing for. */
    private fun String?.cleanTag(): String? =
        takeUnless { it.isNullOrBlank() || it == "<unknown>" }

    // StateFlow coalesces bursts of scanner notifications; the ViewModel
    // observes it only while the application is visible.
    private val mediaRevision = MutableStateFlow(0L)
    internal val mediaChanges = mediaRevision.asStateFlow()
    private fun invalidateMedia() { mediaRevision.update { it + 1L } }

    private data class RawSnapshot(val scope: ScanKey, val token: String?, val generation: String?, val rows: List<Song>)
    // All reads run within localSongsCache's single-flight mutex.
    @Volatile private var rawSnapshot: RawSnapshot? = null

    /** A cheap foreground check catches missed MediaStore notifications. On
     * older Android the ordinary time-limited snapshot is the fallback. */
    internal suspend fun checkForMediaChanges(context: Context): Boolean = withContext(Dispatchers.IO) {
        if (!hasStoragePermission(context)) return@withContext false
        val key = scanKey(context)
        val prior = rawSnapshot ?: return@withContext true
        val token = LocalMediaDiskIndex.scope(context, key.treeUri, key.filterNonMusic, key.downloads)
        if (token == null) return@withContext true
        val changed = prior.scope != key.copy(revision = 0L) || prior.token != token
        if (changed) invalidateMedia()
        changed
    }
    private val localSongsCache =
        LocalLibrarySnapshotCache<ScanKey, List<Song>>(120_000L, SystemClock::elapsedRealtime)
    private var observer: ContentObserver? = null
    private data class ProjectedSnapshot(val raw: List<Song>, val tagRevision: Int, val creditRevision: Int, val rows: List<Song>)
    private val projectionGate = Mutex()
    @Volatile private var projectedSnapshot: ProjectedSnapshot? = null

    private suspend fun sharedProjection(context: Context, raw: List<Song>): List<Song> = projectionGate.withLock {
        val tags = declaredAdvisoryUpdates.value
        val credits = LocalTrackCreditRepository.updates.value
        val existing = projectedSnapshot
        if (existing != null && existing.raw === raw && existing.tagRevision == tags && existing.creditRevision == credits)
            return@withLock existing.rows
        if (existing?.raw !== raw) projectedSnapshot = null
        val result = projectCachedMetadata(context, raw)
        if (declaredAdvisoryUpdates.value == tags && LocalTrackCreditRepository.updates.value == credits)
            projectedSnapshot = ProjectedSnapshot(raw, tags, credits, result)
        result
    }

    @Synchronized
    private fun observeMediaChanges(context: Context) {
        if (observer != null) return
        runCatching {
            val listener = object : ContentObserver(null) {
                override fun onChange(selfChange: Boolean) {
                    invalidateMedia()
                }
            }
            context.applicationContext.contentResolver.registerContentObserver(
                MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, true, listener,
            )
            observer = listener
        }.onFailure { Log.w(TAG, "Local media change observer unavailable: ${it.message}") }
    }

    private data class ScanKey(
        val revision: Long,
        val granted: Boolean,
        val filterNonMusic: Boolean,
        val treeUri: String,
        val downloads: Map<String, String>,
    )

    private fun scanKey(context: Context) = ScanKey(
        mediaRevision.value, hasStoragePermission(context), AppSettings.filterNonMusicAudio.value,
        AppSettings.localMusicFolderUri.value, Downloads.saved.value,
    )

    /** Home, Library, Search and playback share this index, not separate device-wide queries. */
    suspend fun getLocalMusic(context: Context): List<Song> = localMusic(context).orEmpty()

    /** A successful empty index is distinct from a failed scan. Reuses the same cache. */
    suspend fun getIndexedLocalMusicOrNull(context: Context, onProgress: ((List<Song>) -> Unit)? = null): List<Song>? =
        localMusic(context, keepOnFailure = true, onProgress = onProgress)


    /** User-initiated refresh skips a still-fresh snapshot, without clearing the last UI result. */
    suspend fun refreshLocalMusic(context: Context, onProgress: ((List<Song>) -> Unit)? = null): List<Song>? {
        invalidateMedia()
        return localMusic(context, keepOnFailure = true, onProgress = onProgress, forceScan = true)
    }

    private suspend fun localMusic(context: Context, keepOnFailure: Boolean = false,
                                   onProgress: ((List<Song>) -> Unit)? = null, forceScan:Boolean=false): List<Song>? = withContext(Dispatchers.IO) {
        if (!hasStoragePermission(context)) {
            localSongsCache.clear()
            projectedSnapshot = null
            rawSnapshot = null
            synchronized(aliasCache) { aliasCache.clear() }
            return@withContext emptyList()
        }
        observeMediaChanges(context)
        val requestedFolder = AppSettings.localMusicFolderUri.value
        val requestedFilter = AppSettings.filterNonMusicAudio.value
        val tracks = localSongsCache.get({ scanKey(context) }) { key ->
            val scopedProgress = onProgress?.let { notify ->
                { prefix: List<Song> -> if (scanKey(context) == key) notify(prefix) }
            }
            if (key.granted) readMediaStore(context, key, scopedProgress, forceScan) else null
        }
        if (requestedFolder != AppSettings.localMusicFolderUri.value ||
            requestedFilter != AppSettings.filterNonMusicAudio.value) return@withContext null
        if (tracks == null && keepOnFailure) return@withContext null
        // Do not expose cached paths after the OS permission has been withdrawn.
        val raw = if (hasStoragePermission(context)) tracks.orEmpty() else emptyList()
        // Even on a warm raw snapshot, let the initial UI show it before
        // decoding the separate persistent tag and artist-credit caches.
        if (onProgress != null && raw.isNotEmpty()) onProgress(raw)
        val projected = sharedProjection(context, raw)
        if (requestedFolder != AppSettings.localMusicFolderUri.value ||
            requestedFilter != AppSettings.filterNonMusicAudio.value ||
            !hasStoragePermission(context)) null else projected
    }

    private suspend fun readMediaStore(context: Context, key: ScanKey, onProgress: ((List<Song>) -> Unit)?, forceScan:Boolean=false): List<Song>? {
        val token = LocalMediaDiskIndex.scope(context,key.treeUri,key.filterNonMusic,key.downloads)
        val scope = key.copy(revision = 0L)
        val previous = rawSnapshot?.takeIf { it.scope == scope }
        // Provider generation is unchanged: keep the exact same RAM snapshot
        // rather than decoding every SQLite row again after an observer burst.
        val stored = runCatching { LocalMediaDiskIndex.generation(context,token) }.getOrNull()
        if (!forceScan && token != null && previous != null && previous.token == token && previous.generation == stored && stored != null) {
            return previous.rows
        }
        if (!forceScan && stored != null) {
            val rows = readDiskRows(context,stored,onProgress=onProgress)
            if (rows != null && LocalMediaDiskIndex.scope(context,key.treeUri,key.filterNonMusic,key.downloads)==token &&
                runCatching { LocalMediaDiskIndex.generation(context,token) }.getOrNull()==stored) {
                val stable = if (previous != null && previous.rows == rows) previous.rows else rows
                rawSnapshot = RawSnapshot(scope, token, stored, stable)
                return stable
            }
        }
        // A disk-space/database problem never prevents ordinary music access.
        val rows = readMediaStoreRows(context,key,token,useDisk=true,onProgress=onProgress,previous=previous)
            ?: readMediaStoreRows(context,key,null,useDisk=false,onProgress=onProgress,previous=previous)
            ?: return null
        val latest = LocalMediaDiskIndex.scope(context,key.treeUri,key.filterNonMusic,key.downloads)
        val stableToken = token?.takeIf { it == latest }
        val generation = runCatching { LocalMediaDiskIndex.generation(context,stableToken) }.getOrNull()
        val stableRows = if (previous != null && (previous.rows === rows || previous.rows == rows)) previous.rows else rows
        rawSnapshot = RawSnapshot(scope, stableToken, generation, stableRows)
        return stableRows
    }

    private suspend fun readDiskRows(context: Context, generation: String, term: String = "",
                                     onProgress: ((List<Song>) -> Unit)? = null): List<Song>? =
        suspendCancellableCoroutine { continuation ->
            val signal = CancellationSignal()
            continuation.invokeOnCancellation { signal.cancel() }
            if (!continuation.isActive) return@suspendCancellableCoroutine
            val result = runCatching { LocalMediaDiskIndex.all(context,generation,term,signal,onProgress) }.getOrNull()
            if (continuation.isActive) continuation.resume(result)
        }

    /** Search the completed scoped index; legacy/USB devices retain the
     * existing exact local search fallback. */
    suspend fun searchLocalIndex(context: Context, query: String): List<Song>? = withContext(Dispatchers.IO) {
        if (!hasStoragePermission(context) || query.isBlank()) return@withContext null
        val key = scanKey(context)
        val token = LocalMediaDiskIndex.scope(context,key.treeUri,key.filterNonMusic,key.downloads) ?: return@withContext null
        val generation = runCatching { LocalMediaDiskIndex.generation(context,token) }.getOrNull() ?: return@withContext null
        val rows = readDiskRows(context,generation,query) ?: return@withContext null
        if (!hasStoragePermission(context) || scanKey(context)!=key ||
            runCatching { LocalMediaDiskIndex.generation(context,token) }.getOrNull()!=generation ||
            LocalMediaDiskIndex.scope(context,key.treeUri,key.filterNonMusic,key.downloads)!=token) return@withContext null
        rows.filter { it.matchesSearch(query) }.map { cachedExplicitRating(context,it) }
    }

    private suspend fun readMediaStoreRows(context: Context, key: ScanKey, token: String?, useDisk: Boolean,
                                           onProgress: ((List<Song>) -> Unit)? = null, previous: RawSnapshot? = null): List<Song>? {
        val songs = ArrayList<Song>()
        val milestones = LocalProgressMilestones()
        val videoIdByUri = key.downloads.entries.associate { (id, uri) -> uri to id }
        val filterNonMusic = key.filterNonMusic
        val musicSelection = "(${MediaStore.Audio.Media.IS_MUSIC} != 0 OR " +
            listOf("aac","adts","alac","m4a").joinToString(" OR ") { ext ->
                "${MediaStore.Audio.Media.DISPLAY_NAME} LIKE '%.$ext'"
            } + ")"
        val selection = if (filterNonMusic) {
            buildString {
                append(musicSelection)
                // A duration of 0 or NULL is the scanner failing to read one,
                // not a short clip — fragmented MP4 (how ALAC downloads often
                // come) reads as 0, high-rate DSD as NULL — so it is let
                // through to the extension and path checks rather than
                // dropped as too short.
                append(
                    " AND (${MediaStore.Audio.Media.DURATION} >= ?" +
                        " OR ${MediaStore.Audio.Media.DURATION} <= 0" +
                        " OR ${MediaStore.Audio.Media.DURATION} IS NULL)",
                )
                append(" AND ${MediaStore.Audio.Media.IS_ALARM} = 0")
                append(" AND ${MediaStore.Audio.Media.IS_NOTIFICATION} = 0")
                append(" AND ${MediaStore.Audio.Media.IS_RINGTONE} = 0")
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    append(" AND ${MediaStore.Audio.Media.IS_PODCAST} = 0")
                }
            }
        } else {
            musicSelection
        }
        val selectionArgs = if (filterNonMusic) {
            arrayOf(MIN_LOCAL_MUSIC_DURATION_MS.toString())
        } else {
            null
        }
        val sortOrder = "${MediaStore.Audio.Media.TITLE} ASC"

        return suspendCancellableCoroutine { continuation ->
            val signal = CancellationSignal()
            continuation.invokeOnCancellation { signal.cancel() }
            if (!continuation.isActive) return@suspendCancellableCoroutine
            var writer: LocalMediaDiskIndex.Writer? = null
            val result = try {
                // On refresh defer writes until we know the snapshot changed.
                // Cold imports retain the original bounded streaming writer.
                if (useDisk && previous == null) writer=LocalMediaDiskIndex.writer(context)
                val finished = context.contentResolver.query(
                    MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                    AUDIO_PROJECTION,
                    selection,
                    selectionArgs,
                    sortOrder,
                    signal,
                )?.use { cursor ->
                    val columns = AudioColumns(cursor)
                    // Parsed once for the scan rather than once per row.
                    val treeUri = key.treeUri
                    val chosen = if (treeUri.isBlank()) null else selectedFolder(treeUri)
                    val restrictFolder = treeUri.isNotBlank()
                    while (cursor.moveToNext()) {
                        if ((cursor.position and 127) == 0) signal.throwIfCanceled()
                        val displayName = cursor.getString(columns.displayName).orEmpty()
                        val durationMs = cursor.getLong(columns.duration)
                        val path = cursor.getString(columns.data)

                        val relativePath = columns.relativePath.takeIf { it >= 0 }?.let(cursor::getString)
                        if (isWhatsAppDirectory(path, relativePath)) continue
                        if (filterNonMusic && !isEligibleLocalMusic(durationMs, displayName, path)) continue
                        if (restrictFolder && !isInFolder(path, chosen)) continue

                        val song = columns.song(cursor, videoIdByUri, displayName, durationMs, path)
                        writer?.add(song)
                        songs.add(song)
                        // Publish immutable, geometrically-spaced prefixes only
                        // while this scope is still the current selection.
                        if (onProgress != null && milestones.reached(songs.size)) {
                            signal.throwIfCanceled()
                            onProgress(songs.toList())
                        }
                    }
                    true
                } ?: false
                signal.throwIfCanceled()
                if (finished) {
                    // Some external-storage providers (notably OEM scanners)
                    // omit otherwise valid ADTS/ALAC aliases entirely. Probe
                    // only missing files under the user's granted local tree.
                    scanUnindexedAacAlac(context,key.treeUri,filterNonMusic,songs,signal) { song ->
                        writer?.add(song)
                        songs.add(song)
                        if(onProgress!=null && milestones.reached(songs.size))onProgress(songs.toList())
                    }
                    signal.throwIfCanceled()
                    if (useDisk && previous != null) {
                        val latest = LocalMediaDiskIndex.scope(context,key.treeUri,key.filterNonMusic,key.downloads)
                        val stableToken = token?.takeIf { it == latest }
                        if (stableToken != null && previous.generation != null && previous.rows == songs &&
                            LocalMediaDiskIndex.rebindUnchanged(context, previous.token, previous.generation, stableToken)) {
                            if (continuation.isActive) continuation.resume(previous.rows)
                            return@suspendCancellableCoroutine
                        }
                        // Only changed catalogs need a new atomic generation.
                        writer = LocalMediaDiskIndex.writer(context)
                        songs.forEachIndexed { index, song ->
                            if ((index and 255) == 0) signal.throwIfCanceled()
                            writer?.add(song)
                        }
                    }
                    val index=writer
                    if (index != null) {
                        val latest=LocalMediaDiskIndex.scope(context,key.treeUri,key.filterNonMusic,key.downloads)
                        index.commit(token?.takeIf { it == latest })
                        writer=null
                        // The rows already came from this exact cursor in
                        // display order. No second database decode pass.
                        songs
                    } else songs
                } else null
            } catch (cancelled: CancellationException) {
                continuation.cancel(cancelled)
                return@suspendCancellableCoroutine
            } catch (failure: Exception) {
                if (continuation.isActive) Log.w(TAG, "Failed scanning device local music: ${failure.message}")
                null
            } finally {
                writer?.let { runCatching { it.abort() } }
            }
            if (continuation.isActive) continuation.resume(result)
        }
    }

    private val AUDIO_PROJECTION = (listOf(
        MediaStore.Audio.Media._ID,
        MediaStore.Audio.Media.DISPLAY_NAME,
        MediaStore.Audio.Media.TITLE,
        MediaStore.Audio.Media.ARTIST,
        MediaStore.Audio.Media.ALBUM,
        MediaStore.Audio.Media.ALBUM_ID,
        MediaStore.Audio.Media.DURATION,
        MediaStore.Audio.Media.DATA,
        MediaStore.Audio.Media.DATE_ADDED,
        MediaStore.Audio.Media.DATE_MODIFIED,
        MediaStore.Audio.Media.TRACK,
        MediaStore.Audio.Media.YEAR,
    ) + if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        listOf(MediaStore.MediaColumns.RELATIVE_PATH)
    } else {
        emptyList()
    }).toTypedArray()

    /**
     * Where [AUDIO_PROJECTION]'s columns landed in one cursor, looked up once
     * rather than per row — and the one reading of a row into a [Song], so a
     * file opened from a file manager comes out exactly as the same file does
     * in Local Music. That sameness is what lets a like or a playlist entry
     * made from either be found from the other.
     */
    private class AudioColumns(cursor: Cursor) {
        val id = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
        val displayName = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DISPLAY_NAME)
        val title = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)
        val artist = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST)
        val album = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM)
        val albumId = cursor.getColumnIndex(MediaStore.Audio.Media.ALBUM_ID)
        val duration = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DURATION)
        val data = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DATA)
        val relativePath = cursor.getColumnIndex(MediaStore.MediaColumns.RELATIVE_PATH)
        val dateAdded = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DATE_ADDED)
        val dateModified = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DATE_MODIFIED)
        val track = cursor.getColumnIndex(MediaStore.Audio.Media.TRACK)
        val year = cursor.getColumnIndex(MediaStore.Audio.Media.YEAR)

        fun song(
            cursor: Cursor,
            videoIdByUri: Map<String, String>,
            name: String = cursor.getString(displayName).orEmpty(),
            durationMs: Long = cursor.getLong(duration),
            path: String? = cursor.getString(data),
        ): Song {
            val rowId = cursor.getLong(id)
            val contentUri = ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, rowId).toString()
            val songTitle = cursor.getString(title).cleanTag()?.removeAudioExtension()
                ?: name.substringBeforeLast('.').takeIf { it.isNotBlank() }
                ?: "Track $rowId"
            val packedTrack = if (track >= 0 && !cursor.isNull(track)) cursor.getInt(track) else null
            val albumName = cursor.getString(album).cleanTag()
            val release = if (albumName != null && albumId >= 0 && !cursor.isNull(albumId)) {
                cursor.getLong(albumId).takeUnless { it == 0L || it == -1L }?.let(LocalGroups::mediaStoreAlbumPageId)
            } else null
            return Song(
                videoId = videoIdByUri[contentUri] ?: contentUri,
                title = songTitle,
                artist = cursor.getString(artist).cleanTag() ?: "Unknown Artist",
                thumbnailUrl = trackArtworkUrl(contentUri),
                durationText = durationMs.takeIf { it > 0 }?.let { formatDuration(it) },
                albumName = albumName,
                localAlbumPageId = release,
                localUri = contentUri,
                localPath = path,
                localDateAddedSeconds = cursor.getLong(dateAdded),
                localDateModifiedSeconds = cursor.getLong(dateModified),
                trackNumber = trackNumberFromMediaStore(packedTrack),
                discNumber = discNumberFromMediaStore(packedTrack),
                localReleaseDate = if (year >= 0 && !cursor.isNull(year)) LocalReleaseDates.normalize(cursor.getInt(year).toString()) else null,
                localReleaseType = LocalReleaseKind.fromTitle(albumName)?.name,
            )
        }
    }

    /**
     * The cover for one track, not its album. MediaStore files every untagged
     * song under an album named after its folder ("Music", "Download"), so
     * `audio/albumart/<albumId>` handed every one of them the first file's
     * picture. `audio/media/<id>/albumart` reads the art embedded in that very
     * file, falling back to a cover image in its folder as the album URI did.
     * Plain string work, so the unit tests' stub Uri never gets in the way.
     */
    internal fun trackArtworkUrl(contentUri: String): String = "$contentUri/albumart"

    /**
     * Which of [songs] still have a file behind them, in their order — for an
     * offline playlist, whose record outlives a file deleted from under it.
     *
     * One MediaStore query for every row it indexes, by id, rather than a
     * listing of the whole device; a `file://` row is asked of the disk. Rows
     * this can't check — another provider's, or every row while the storage
     * permission is missing — are kept: hiding a track because it couldn't be
     * looked at would empty a playlist over a permission prompt.
     */
    suspend fun present(context: Context, songs: List<Song>): List<Song> = withContext(Dispatchers.IO) {
        val mediaIds = songs.mapNotNull { it.localUri?.mediaStoreAudioId() }
        val existing = HashSet<Long>()
        val canAsk = mediaIds.isNotEmpty() && runCatching {
            mediaIds.distinct().chunked(500).forEach { chunk ->
                context.contentResolver.query(
                    MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                    arrayOf(MediaStore.Audio.Media._ID),
                    "${MediaStore.Audio.Media._ID} IN (${chunk.joinToString(",")})",
                    null,
                    null,
                )?.use { cursor ->
                    while (cursor.moveToNext()) existing += cursor.getLong(0)
                }
            }
        }.isSuccess
        // MediaStore only answers for files this app may see. Without the
        // permission its silence is not an answer, except for this app's own
        // downloads, which it always sees.
        val trustMissing = canAsk && hasStoragePermission(context)
        val available = songs.filter { song ->
            val uri = song.localUri ?: return@filter false
            // Backup keeps unresolved references in its own playlist store,
            // but never hands their placeholder URI to the player.
            if (uri.startsWith("content://app.wavefold.player.backup.unavailable/") || uri.startsWith("content://com.music.bitchord.backup.unavailable/")) return@filter false
            val id = uri.mediaStoreAudioId()
            when {
                id != null -> id in existing || !trustMissing
                uri.startsWith("file://") -> Uri.parse(uri).path?.let { File(it).exists() } != false
                else -> true
            }
        }
        projectCachedMetadata(context, available)
    }

    /** The row id of a `content://media/…/audio/media/<id>` uri, else null. */
    private fun String.mediaStoreAudioId(): Long? {
        if (!startsWith("content://media/")) return null
        val uri = Uri.parse(this)
        val segments = uri.pathSegments
        if (segments.size < 2 || segments[segments.size - 2] != "media" || "audio" !in segments) return null
        return segments.last().toLongOrNull()
    }

    /**
     * A file another app handed over to be played — "Open with" from a file
     * manager, a tap on an attachment.
     *
     * Read as Local Music would read it whenever MediaStore indexes it, so a
     * heart or a playlist entry made from here is the same entry the Local
     * Music folder shows; otherwise off the file's own tags, under the name
     * the sending app gave it.
     */
    suspend fun songFromUri(context: Context, uri: Uri): Song = withContext(Dispatchers.IO) {
        mediaStoreRow(context, uri)?.let { return@withContext withExplicitRating(context,it) }
        val name = runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) cursor.getString(0) else null
            }
        }.getOrNull() ?: uri.lastPathSegment?.substringAfterLast('/') ?: "Audio"
        buildSongFromUri(context, uri.toString(), name)
    }

    /** The MediaStore row behind [uri], when there is one this app may read. */
    private fun mediaStoreRow(context: Context, uri: Uri): Song? = runCatching {
        val resolver = context.contentResolver
        val (target, selection, args) = when {
            uri.scheme == "file" -> {
                val path = uri.path ?: return@runCatching null
                Triple(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, "${MediaStore.Audio.Media.DATA} = ?", arrayOf(path))
            }
            uri.authority == MediaStore.AUTHORITY -> Triple(uri, null, null)
            // A documents-provider uri (most file managers) names the same
            // file MediaStore does under another id; API 29 can translate.
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && DocumentsContract.isDocumentUri(context, uri) ->
                Triple(MediaStore.getMediaUri(context, uri) ?: return@runCatching null, null, null)
            else -> return@runCatching null
        }
        resolver.query(target, AUDIO_PROJECTION, selection, args, null)?.use { cursor ->
            if (!cursor.moveToFirst()) return@use null
            val videoIdByUri = Downloads.saved.value.entries.associate { (id, saved) -> saved to id }
            AudioColumns(cursor).song(cursor, videoIdByUri)
        }
    }.getOrNull()

    /** Human-readable path for the folder setting without exposing provider internals. */
    fun selectedFolderLabel(treeUri: String): String? = selectedFolder(treeUri)?.label

    internal fun isInSelectedFolder(path: String?, treeUri: String): Boolean {
        if (treeUri.isBlank()) return true
        return isInFolder(path, selectedFolder(treeUri))
    }

    private fun isInFolder(path: String?, folder: SelectedFolder?): Boolean {
        if (folder == null) return false
        val candidate = path?.normalizedPath() ?: return false
        return candidate == folder.absolutePath || candidate.startsWith("${folder.absolutePath}/")
    }

    private data class SelectedFolder(val absolutePath: String, val label: String)

    private fun selectedFolder(treeUri: String): SelectedFolder? = runCatching {
        val documentId = DocumentsContract.getTreeDocumentId(Uri.parse(treeUri))
        if (documentId.startsWith("raw:")) {
            val path = documentId.removePrefix("raw:").normalizedPath()
            return@runCatching SelectedFolder(path, path.substringAfterLast('/'))
        }
        val volume = documentId.substringBefore(':')
        val relative = documentId.substringAfter(':', "").trim('/')
        val volumeRoot = if (volume.equals("primary", ignoreCase = true)) {
            "/storage/emulated/0"
        } else {
            "/storage/$volume"
        }
        SelectedFolder(
            absolutePath = listOf(volumeRoot, relative).filter { it.isNotBlank() }.joinToString("/").normalizedPath(),
            label = relative.ifBlank { volume },
        )
    }.getOrNull()

    private fun String.normalizedPath(): String =
        replace('\\', '/').trimEnd('/').lowercase(Locale.ROOT)

    /**
     * MediaStore's `IS_MUSIC` flag is advisory and often includes notification
     * sounds, voice notes and recorder output. Keep this second gate independent
     * of scanner metadata so the same bad rows stay out across Android vendors.
     */
    internal fun isEligibleLocalMusic(durationMs: Long, displayName: String, path: String?): Boolean {
        if (durationMs in 1 until MIN_LOCAL_MUSIC_DURATION_MS) return false

        val fileName = path?.substringAfterLast('/')?.takeIf { it.isNotBlank() }
            ?: displayName
        val extension = fileName.substringAfterLast('.', "").lowercase(Locale.ROOT)
        if (extension !in localMusicExtensions) return false

        val normalizedPath = path
            ?.replace('\\', '/')
            ?.lowercase(Locale.ROOT)
            ?: return true
        return nonMusicPathSegments.none(normalizedPath::contains)
    }

    private fun String.removeAudioExtension(): String {
        val extension = substringAfterLast('.', "").lowercase(Locale.ROOT)
        return if (extension in localMusicExtensions || extension == "wav") {
            substringBeforeLast('.').ifBlank { this }
        } else {
            this
        }
    }

    private fun isAudioFileName(name: String): Boolean {
        val lower = name.lowercase(Locale.ROOT)
        return lower.endsWith(".mp3") || lower.endsWith(".m4a") ||
            lower.endsWith(".flac") || lower.endsWith(".wav") ||
            lower.endsWith(".ogg") || lower.endsWith(".opus") ||
            lower.endsWith(".aac") || lower.endsWith(".adts") || lower.endsWith(".alac") || lower.endsWith(".webm") ||
            lower.endsWith(".3gp")
    }

    /**
     * A song built from a file in the downloads folder the app has no record of
     * — one copied in by hand, or left behind by an install whose record is
     * gone. The file's own tags are the only thing there is to go on; [scanned]
     * fills in what the retriever couldn't read, since the media scanner and
     * `MediaMetadataRetriever` do not agree on every container.
     */
    private fun buildSongFromUri(
        context: Context,
        uriStr: String,
        fileName: String,
        scanned: ScannedTags? = null,
        localPath: String? = null,
        modifiedSeconds: Long? = null,
    ): Song {
        var title = fileName.substringBeforeLast(".")
        var artist = "Unknown Artist"
        var albumName: String? = null
        var durationText: String? = null
        var trackNumber: Int? = null
        var discNumber: Int? = null
        var embeddedArt: String? = null
        var releaseDate: String? = null
        var albumArtist: String? = null

        runCatching {
            val retriever = MediaMetadataRetriever()
            try {
                retriever.setDataSource(context, Uri.parse(uriStr))
                val metaTitle = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE)
                val metaArtist = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST)
                val metaAlbum = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUM)
                val metaDur = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull()
                val metaTrack = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_CD_TRACK_NUMBER)

                if (!metaTitle.isNullOrBlank()) title = metaTitle
                if (!metaArtist.isNullOrBlank()) artist = metaArtist
                albumName = metaAlbum.cleanTag()
                if (metaDur != null && metaDur > 0) durationText = formatDuration(metaDur)
                trackNumber = trackNumberFromTag(metaTrack)
                discNumber = trackNumberFromTag(retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DISC_NUMBER))
                releaseDate = LocalReleaseDates.normalize(retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_YEAR))
                albumArtist = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUMARTIST).cleanTag()
                // The cover is in the file; nothing else will say so for a file
                // MediaStore doesn't index. Media3 reads it for the notification,
                // and only this makes the player show it too (#1352).
                if (scanned?.artworkUrl == null) {
                    embeddedArt = cachedEmbeddedArt(File(context.cacheDir, EMBEDDED_ART_DIR), uriStr, retriever.embeddedPicture)
                }
            } finally {
                retriever.release()
            }
        }

        val song = Song(
            videoId = uriStr,
            title = title,
            artist = artist,
            thumbnailUrl = scanned?.artworkUrl ?: embeddedArt,
            durationText = durationText,
            albumName = albumName ?: scanned?.albumName,
            localUri = uriStr,
            localPath = localPath,
            localDateAddedSeconds = scanned?.dateAddedSeconds,
            localDateModifiedSeconds = scanned?.dateModifiedSeconds ?: modifiedSeconds,
            trackNumber = trackNumber,
            discNumber = discNumber,
            localReleaseDate = releaseDate ?: scanned?.releaseDate,
            localAlbumArtist = albumArtist,
        )
        return withExplicitRating(context, song)
    }

    /**
     * MediaStore packs the disc into the same int (`disc * 1000 + track`), so
     * 1003 is disc 1 track 3 rather than track 1003. Unpacks it; null when the
     * scanner wrote nothing usable.
     */
    internal fun discNumberFromMediaStore(raw: Int?): Int? =
        raw?.takeIf { it >= 1000 }?.div(1000)

    internal fun trackNumberFromMediaStore(raw: Int?): Int? {
        if (raw == null || raw <= 0) return null
        val track = if (raw >= 1000) raw % 1000 else raw
        return track.takeIf { it in 1..999 }
    }

    /**
     * [picture] kept as a file under [dir], deduplicated by content, for Coil to
     * load like any other cover. Null when there is no picture, or it can't be
     * written. Content-based keys share album artwork and invalidate equal-sized edits.
     *
     * ponytail: lives in the cache, so Android may clear it; a like or playlist
     * entry saved from here then shows no cover until the file is opened again.
     */
    @Suppress("UNUSED_PARAMETER") // stable helper signature retained for legacy call sites/tests
    internal fun cachedEmbeddedArt(dir: File, key: String, picture: ByteArray?): String? {
        return EmbeddedCoverCache.store(dir, picture)?.let { "file://${it.absolutePath}" }
    }

    private const val EMBEDDED_ART_DIR = "embedded_art"

    /**
     * `CD_TRACK_NUMBER` arrives as `"3"` or `"3/12"`. Takes the head; null when
     * it isn't a number.
     */
    internal fun trackNumberFromTag(raw: String?): Int? {
        val head = raw?.substringBefore('/')?.trim() ?: return null
        return head.toIntOrNull()?.takeIf { it in 1..999 }
    }

    private fun formatDuration(ms: Long): String = localDurationText(ms)
}
