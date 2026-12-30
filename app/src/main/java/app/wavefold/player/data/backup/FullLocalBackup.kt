package app.wavefold.player.data.backup

import app.wavefold.player.data.profile.MembershipAnniversaryStore
import app.wavefold.player.data.stats.DayStats
import android.content.Context
import android.graphics.BitmapFactory
import android.net.Uri
import app.wavefold.player.BuildConfig
import app.wavefold.player.data.LibraryOrganizationState
import app.wavefold.player.data.LibraryOrganizationStore
import app.wavefold.player.data.LocalArtistArtwork
import app.wavefold.player.data.LocalMediaRepository
import app.wavefold.player.data.OfflinePlaylist
import app.wavefold.player.data.OfflinePlaylists
import app.wavefold.player.data.SmartPlaylists
import app.wavefold.player.data.model.Song
import app.wavefold.player.data.settings.AppSettings
import app.wavefold.player.data.settings.SearchHistory
import app.wavefold.player.data.spotify.LocalPlaylist
import app.wavefold.player.data.spotify.LocalPlaylistStore
import app.wavefold.player.data.stats.Backup
import app.wavefold.player.data.stats.ListeningStats
import app.wavefold.player.data.stats.StoredBucket
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.decodeFromStream
import kotlinx.serialization.json.encodeToStream
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.intOrNull
import java.io.File
import java.io.Closeable
import java.security.MessageDigest
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.util.UUID
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import org.json.JSONArray

/**
 * Full device backup, independent of the cloud backup protocol. Audio files,
 * account credentials, remote stream locations and Android folder grants are
 * deliberately excluded. Restore first prepares and validates a private
 * staging copy; only the explicit confirmation applies it.
 */
internal object FullLocalBackup {
    private const val TAG = "wavefold-local-backup"
    private const val VERSION = 1
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val operation = Mutex()
    private const val PROFILE = "local_user_profile"
    private val membership = MembershipAnniversaryStore
    private val mediaProfileKeys = setOf("name", "bio", "photo", "banner", "member_since_month")
    private val profileKeys = mediaProfileKeys + membership.backupKeys

    @Serializable
    internal data class Document(
        val app: String,
        val version: Int,
        val appVersion: String,
        val exportedAt: String,
        val settings: Map<String, Backup.PrefValue>,
        val listening: List<StoredBucket>,
        val playlists: String,
        val importedPlaylists: String,
        val organization: String,
        val smartPlaylists: String,
        val profile: Map<String,String>,
        val artistPortraits: Map<String,String>,
        val artwork: Map<String,String> = emptyMap(), // archive path -> SHA-256
    )

    internal data class Summary(val playlists: Int, val months: Int, val missing: Int = 0)

    internal class Prepared internal constructor(
        val stage: File,
        internal val doc: Document?,
        internal val legacy: Backup.BackupFile?,
        internal val offline: List<OfflinePlaylist>,
        internal val imported: List<LocalPlaylist>,
        internal val organization: LibraryOrganizationState?,
        internal val files: Map<String,File>,
        val summary: Summary,
    ) : Closeable {
        val isLegacy get() = legacy != null
        override fun close() { stage.deleteRecursively() }
    }

    fun suggestedName() = "wavefold-backup-${LocalDate.now()}.zip"

    private fun profile(context:Context): Map<String,String> =
        context.getSharedPreferences(PROFILE, Context.MODE_PRIVATE).all
            .mapNotNull { (key,value) -> (value as? String)?.takeIf { key in mediaProfileKeys }?.let { key to it } }.toMap() + membership.snapshot(context)

    private fun portraits(context:Context): Map<String,String> =
        LocalArtistArtwork.preferences(context).all.mapNotNull { (key,value) ->
            (value as? String)?.takeIf { coverName(it) }?.let { key to it }
        }.toMap()

    private fun coverName(name:String) = PortableArchive.validImagePath("art/offline/$name")
    private fun assetTarget(context:Context, name:String): File {
        require(PortableArchive.validImagePath(name))
        val parts=name.split('/')
        val base=if(parts[1]=="profile") context.noBackupFilesDir
            else File(context.noBackupFilesDir,"playlist-covers-v1/${parts[1]}")
        val file=File(base,parts[2])
        require(file.canonicalFile.parentFile == base.canonicalFile && base.canonicalFile.toPath().startsWith(context.noBackupFilesDir.canonicalFile.toPath()))
        return file
    }

    private fun artworkPaths(doc:Document, offline:List<OfflinePlaylist>, imported:List<LocalPlaylist>): Set<String> = buildSet {
        offline.mapNotNullTo(this) { it.coverFileName?.let { name -> "art/offline/$name" } }
        imported.mapNotNullTo(this) { it.coverFileName?.let { name -> "art/imported/$name" } }
        doc.artistPortraits.values.forEach { add("art/local-artists/$it") }
        for(key in listOf("photo","banner")) doc.profile[key]?.let { add("art/profile/$it") }
    }

    private fun sha256(file:File):String = file.inputStream().use { input ->
        val digest=MessageDigest.getInstance("SHA-256")
        val buf=ByteArray(32*1024)
        while(true){val n=input.read(buf);if(n<0)break;digest.update(buf,0,n)}
        digest.digest().joinToString("") { "%02x".format(it.toInt() and 255) }
    }
    private fun validateImage(file:File) {
        require(file.length() in 1..PortableArchive.MAX_IMAGE)
        val bounds=BitmapFactory.Options().apply { inJustDecodeBounds=true }
        BitmapFactory.decodeFile(file.path,bounds)
        require(bounds.outWidth>0 && bounds.outHeight>0 && bounds.outWidth.toLong()*bounds.outHeight<=64_000_000)
    }

    private fun identifier(value:String):String {
        // Server-backed IDs can themselves carry a sensitive URL. Keep a
        // stable opaque reference rather than transferring server details.
        if(value.startsWith("smb:",true) || value.startsWith("webdav:",true) ||
            (value.contains("://") && !isDeviceUri(value))) {
            val hash=MessageDigest.getInstance("SHA-256").digest(value.toByteArray())
                .joinToString(""){"%02x".format(it.toInt() and 255)}
            return "backup-unavailable:$hash"
        }
        return value
    }
    private fun isDeviceUri(value:String):Boolean = runCatching {
        val uri=Uri.parse(value)
        uri.userInfo == null && uri.query == null &&
            (uri.scheme == "content" && (uri.authority == "media" || uri.authority == "com.android.externalstorage.documents" ||
                uri.authority == "com.android.providers.downloads.documents" || uri.authority in setOf("app.wavefold.player.backup.unavailable", "com.music.bitchord.backup.unavailable")) ||
              uri.scheme == "file" && (uri.path?.let { it.startsWith("/storage/") || it.startsWith("/sdcard/") } == true))
    }.getOrDefault(false)
    private fun unavailable(id:String):String =
        "content://app.wavefold.player.backup.unavailable/" + MessageDigest.getInstance("SHA-256")
            .digest(id.toByteArray()).joinToString(""){"%02x".format(it.toInt() and 255)}

    private fun art(value:String?):String? = value?.let { raw ->
        val uri=Uri.parse(raw)
        val host=uri.host.orEmpty()
        raw.takeIf { uri.scheme == "https" && uri.userInfo==null && uri.query==null && uri.fragment==null &&
            (host=="i.ytimg.com" || host.endsWith(".ytimg.com") || host.endsWith(".ggpht.com") ||
                host.endsWith(".googleusercontent.com") || host=="i.scdn.co") }
    }

    /** Strip network locations and signed artwork URLs from portable rows.
     * Real local URIs aren't authoritative on another device; restore relinks
     * against that device's selected catalogue and never trusts a foreign ID.
     */
    private fun sanitizePlaylists(raw:String):String {
        val arr=JSONArray(raw)
        for(i in 0 until arr.length()) {
            val tracks=arr.getJSONObject(i).getJSONArray("songs")
            for(j in 0 until tracks.length()) {
                val track=tracks.getJSONObject(j)
                val id=track.optString("videoId")
                val uri=track.optString("localUri").takeIf { it.isNotBlank() && it!="null" }
                if(uri!=null && !isDeviceUri(uri)) {
                    track.put("localUri", unavailable(id))
                    track.remove("localPath")
                }
                track.put("videoId",identifier(id))
                for(key in listOf("artistId","albumId","localAlbumPageId"))
                    if(!track.isNull(key)) track.put(key,identifier(track.optString(key)))
                if(!track.isNull("thumbnailUrl")) {
                    val clean=art(track.optString("thumbnailUrl"))
                    if(clean==null) track.remove("thumbnailUrl") else track.put("thumbnailUrl",clean)
                }
                track.remove("isExplicit")
            }
        }
        return arr.toString()
    }

    private fun portableListening(buckets:List<StoredBucket>):List<StoredBucket> = buckets.map { bucket ->
        bucket.copy(
            tracks=bucket.tracks.map { it.copy(id=identifier(it.id),artistId=it.artistId?.let(::identifier),
                albumId=it.albumId?.let(::identifier),art=art(it.art)) },
            artists=bucket.artists.map { it.copy(id=it.id?.let(::identifier),art=art(it.art),key=it.key?.let(::identifier)) },
            albums=bucket.albums.map { it.copy(id=it.id?.let(::identifier),art=art(it.art),key=it.key?.let(::identifier)) },
            trackDays=bucket.trackDays?.mapKeys { identifier(it.key) },
            artistDays=bucket.artistDays?.mapKeys { identifier(it.key) },
            albumDays=bucket.albumDays?.mapKeys { identifier(it.key) },
        )
    }

    private suspend fun capture(context: Context, portable: Boolean): Document {
        SmartPlaylists.init(context)
        LibraryOrganizationStore.init(context)
        val offline=OfflinePlaylists.exportBackupJson()
        val imported=LocalPlaylistStore.exportBackupJson()
        val listening=ListeningStats.exportAll()
        return Document(TAG,VERSION,BuildConfig.VERSION_NAME,Instant.now().toString(),
            PortableSettings.export(AppSettings.exportPrefs()),
            if(portable) portableListening(listening) else listening,
            if(portable) sanitizePlaylists(offline) else offline,
            if(portable) sanitizePlaylists(imported) else imported,
            LibraryOrganizationStore.exportBackupJson(),
            SmartPlaylists.exportBackupJson(),
            profile(context),portraits(context))
    }

    @OptIn(ExperimentalSerializationApi::class)
    suspend fun exportTo(context:Context,target:Uri):Result<Summary> = withContext(Dispatchers.IO) {
        operation.withLock {
            runCatching {
                val original=capture(context,true)
                val offline=OfflinePlaylists.validateBackupJson(original.playlists)
                val imported=LocalPlaylistStore.validateBackupJson(original.importedPlaylists)
                val stage=java.nio.file.Files.createTempDirectory(context.cacheDir.toPath(),"wavefold-export-").toFile()
                try {
                    val assets=linkedMapOf<String,File>()
                    var total=0L
                    for(name in artworkPaths(original,offline,imported)) {
                        if(!PortableArchive.validImagePath(name)) continue
                        val source=assetTarget(context,name)
                        if(!source.isFile) continue
                        val copy=File(stage,"asset-${assets.size}")
                        source.inputStream().use { input -> copy.outputStream().use {
                            total += PortableArchive.copyLimited(input,it,minOf(PortableArchive.MAX_IMAGE,PortableArchive.MAX_TOTAL-total))
                        } }
                        validateImage(copy)
                        assets[name]=copy
                    }
                    val doc=original.copy(artwork=assets.mapValues { sha256(it.value) })
                    val manifest=File(stage,"manifest.json")
                    manifest.outputStream().use { json.encodeToStream(Document.serializer(),doc,it) }
                    require(manifest.length()<=PortableArchive.MAX_DATA && total+manifest.length()<=PortableArchive.MAX_TOTAL)
                    // Build a complete local ZIP before opening the selected output.
                    val archive=File(stage,"backup.zip")
                    ZipOutputStream(archive.outputStream().buffered()).use { zip ->
                        for((name,file) in linkedMapOf(PortableArchive.DATA to manifest)+assets) {
                            zip.putNextEntry(ZipEntry(name))
                            file.inputStream().use { it.copyTo(zip) }
                            zip.closeEntry()
                        }
                    }
                    context.contentResolver.openOutputStream(target,"wt")?.use { out ->
                        archive.inputStream().use { it.copyTo(out) }
                    } ?: error("Could not open backup destination")
                    Summary(offline.size+imported.size+JSONArray(doc.smartPlaylists).length(),doc.listening.size)
                } finally { stage.deleteRecursively() }
            }
        }
    }

    private fun validateListening(buckets:List<StoredBucket>) {
        require(buckets.size<=1200)
        val months=HashSet<String>()
        for(bucket in buckets) {
            val month=YearMonth.parse(bucket.month)
            require(month.year in 1900..2200 && months.add(month.toString()) && bucket.version==1)
            require(bucket.hours.size==24 && bucket.hours.all { it in 0..1_000_000_000_000L })
            require(bucket.days.all { it.key in 1..31 && it.value in 0..1_000_000_000_000L })
            require(bucket.tracks.size<=1_000_000 && bucket.artists.size<=1_000_000 && bucket.albums.size<=1_000_000)
            require(bucket.tracks.all { it.id.isNotBlank() && it.plays>=0 && it.ms>=0 && it.last>=0 })
            require((bucket.artists+bucket.albums).all { it.ms>=0 && it.plays>=0 })
        }
    }

    private fun validateProfile(doc:Document) {
        require(doc.profile.keys.all { it in profileKeys })
        require(doc.profile["name"].orEmpty().length<=50 && doc.profile["bio"].orEmpty().length<=65536)
        doc.profile["member_since_month"]?.let { require(it.length == 7 && runCatching { YearMonth.parse(it) }.isSuccess) }
        membership.validate(doc.profile)
        for(key in listOf("photo","banner")) doc.profile[key]?.let { require(PortableArchive.validImagePath("art/profile/$it")) }
        require(doc.artistPortraits.size<=2048 && doc.artistPortraits.all { (key,name) -> key.length<=4096 && coverName(name) })
    }

    @OptIn(ExperimentalSerializationApi::class)
    suspend fun prepare(context:Context, source:Uri):Result<Prepared> = withContext(Dispatchers.IO) {
        operation.withLock {
            runCatching {
                val stage=java.nio.file.Files.createTempDirectory(context.cacheDir.toPath(),"wavefold-import-").toFile()
                try {
                    val stream=context.contentResolver.openInputStream(source)?.buffered() ?: error("Could not read backup")
                    stream.use { input ->
                        input.mark(4)
                        val isZip=input.read()==0x50 && input.read()==0x4b
                        input.reset()
                        if(!isZip) {
                            val data=File(stage,"legacy.json")
                            data.outputStream().use { PortableArchive.copyLimited(input,it,PortableArchive.MAX_DATA) }
                            val shape=json.parseToJsonElement(data.readText()).jsonObject
                            require(shape["app"]?.jsonPrimitive?.content in setOf("bitchord", "wavefold") && shape["version"]?.jsonPrimitive?.intOrNull==1)
                            require("settings" in shape && "listening" in shape)
                            val old=data.inputStream().use { json.decodeFromStream(Backup.BackupFile.serializer(),it) }
                            PortableSettings.validate(old.settings,legacy=true)
                            validateListening(old.listening)
                            Prepared(stage,null,old,emptyList(),emptyList(),null,emptyMap(),Summary(0,old.listening.size))
                        } else {
                            val files=PortableArchive.extract(input,stage)
                            val doc=files.getValue(PortableArchive.DATA).inputStream().use { json.decodeFromStream(Document.serializer(),it) }
                            require(doc.app==TAG && doc.version==VERSION)
                            PortableSettings.validate(doc.settings)
                            validateListening(doc.listening)
                            // Never allow a hand-edited file to introduce stream URLs.
                            val offline=OfflinePlaylists.validateBackupJson(sanitizePlaylists(doc.playlists))
                            val imported=LocalPlaylistStore.validateBackupJson(sanitizePlaylists(doc.importedPlaylists))
                            val organization=LibraryOrganizationStore.validateBackupJson(doc.organization)
                            require(SmartPlaylists.validateBackupJson(doc.smartPlaylists))
                            validateProfile(doc)
                            val allowed=artworkPaths(doc,offline,imported)
                            val actual=files.filterKeys{it!=PortableArchive.DATA}
                            require(actual.keys==doc.artwork.keys && actual.keys.all { it in allowed })
                            for((name,file) in actual) {
                                require(sha256(file)==doc.artwork[name])
                                validateImage(file)
                            }
                            Prepared(stage,doc,null,offline,imported,organization,actual,
                                Summary(offline.size+imported.size+JSONArray(doc.smartPlaylists).length(),doc.listening.size))
                        }
                    }
                } catch(e:Throwable) {
                    stage.deleteRecursively()
                    throw e
                }
            }
        }
    }

    private fun restoreProfile(context:Context, values:Map<String,String>, rollback:Boolean=false):Boolean =
        context.getSharedPreferences(PROFILE,Context.MODE_PRIVATE).edit().apply {
            mediaProfileKeys.forEach { remove(it) }
            values.filterKeys { it in mediaProfileKeys }.forEach { (key,value)->putString(key,value) }
        }.commit() && membership.restore(context, values, rollback)

    private fun restorePortraits(context:Context, values:Map<String,String>):Boolean =
        LocalArtistArtwork.preferences(context).edit().clear().apply {
            values.forEach { (key,value)->putString(key,value) }
        }.commit()

    private data class TrackKey(val title:String,val artist:String,val album:String?,val duration:String?)
    private fun Song.matchKey()=TrackKey(title.trim().lowercase(),artist.trim().lowercase(),
        albumName?.trim()?.lowercase(),durationText)

    private fun relink(offline:List<OfflinePlaylist>, catalog:List<Song>): Pair<List<OfflinePlaylist>,Map<String,String>> {
        val byUri=catalog.filter { it.localUri!=null }.associateBy{it.localUri}
        val byKey=catalog.groupBy{it.matchKey()}
        val idMap=HashMap<String,String>()
        return offline.map { playlist ->
            playlist.copy(songs=playlist.songs.map { track ->
                if(track.localUri==null) track else {
                    // URI alone is unsafe across devices because MediaStore IDs
                    // may have been assigned to a different song.
                    val exact=byUri[track.localUri]?.takeIf{it.matchKey()==track.matchKey()}
                    val match=exact ?: byKey[track.matchKey()]?.singleOrNull()
                    if(match!=null) {
                        idMap[track.videoId]=match.videoId
                        match
                    } else {
                        val missing=unavailable(track.videoId)
                        idMap[track.videoId]=missing
                        track.copy(videoId=missing,localUri=missing,thumbnailUrl=null)
                    }
                }
            })
        } to idMap
    }

    private fun relinkListening(buckets:List<StoredBucket>,ids:Map<String,String>,catalog:List<Song>):List<StoredBucket> {
        val keys=catalog.groupBy { Triple(it.title.trim().lowercase(),it.artist.trim().lowercase(),it.albumName?.trim()?.lowercase()) }
        return portableListening(buckets).map { bucket ->
            val remap=HashMap<String,String>()
            val tracks=bucket.tracks.map { track ->
                if(isDeviceUri(track.id)||track.id.startsWith("backup-unavailable:")) {
                    val mapped=ids[track.id] ?: keys[Triple(track.title.trim().lowercase(),track.artist.trim().lowercase(),
                        track.album?.trim()?.lowercase())]?.singleOrNull()?.videoId ?: unavailable(track.id)
                    remap[track.id]=mapped
                    track.copy(id=mapped)
                } else track
            }
            // Distinct prior IDs may resolve to one track. Keep totals intact.
            val merged=tracks.groupBy{it.id}.map { (_,rows)->
                rows.first().also{first->rows.drop(1).forEach{first.absorb(it)}}
            }
            bucket.copy(tracks=merged,trackDays=bucket.trackDays?.entries?.groupBy{remap[it.key]?:it.key}
                ?.mapValues{(_,rows)->DayStats(rows.sumOf{it.value.ms},rows.sumOf{it.value.plays})})
        }
    }

    /** Confirmation is the only call site. Snapshot old data first and use
     * synchronous writes + rollback, with cancellation disabled mid-commit. */
    suspend fun restore(context:Context,prepared:Prepared):Result<Summary> = withContext(Dispatchers.IO) {
        operation.withLock {
            runCatching {
                val old=capture(context,false)
                val oldOffline=OfflinePlaylists.validateBackupJson(old.playlists)
                val oldImported=LocalPlaylistStore.validateBackupJson(old.importedPlaylists)
                val oldOrg=LibraryOrganizationStore.validateBackupJson(old.organization)
                val added=mutableListOf<File>()
                val doc=prepared.doc
                val settings=PortableSettings.validate(doc?.settings ?: prepared.legacy!!.settings,legacy=doc==null)
                val catalog=runCatching{LocalMediaRepository.getIndexedLocalMusicOrNull(context).orEmpty()}.getOrDefault(emptyList())
                val (linked,ids)=relink(prepared.offline,catalog)
                val listening=relinkListening(doc?.listening ?: prepared.legacy!!.listening,ids,catalog)
                val missing=linked.sumOf{p->p.songs.count{it.localUri?.let { uri -> uri.startsWith("content://app.wavefold.player.backup.unavailable/") || uri.startsWith("content://com.music.bitchord.backup.unavailable/") } == true}}
                withContext(NonCancellable) {
                    try {
                        if(doc!=null) {
                            // Do not replace an existing image with different bytes.
                            for((name,staged) in prepared.files) {
                                val target=assetTarget(context,name)
                                if(target.exists()) require(sha256(target)==doc.artwork[name])
                                else {
                                    target.parentFile?.mkdirs()
                                    val temp=File(target.parentFile,"restore-${UUID.randomUUID()}.tmp")
                                    try {
                                        staged.copyTo(temp)
                                        check(temp.renameTo(target))
                                        added+=target
                                    } finally { temp.delete() }
                                }
                            }
                            check(OfflinePlaylists.restoreBackupPlaylists(linked))
                            check(LocalPlaylistStore.restoreBackupPlaylists(prepared.imported))
                            check(LibraryOrganizationStore.restoreBackupState(prepared.organization!!))
                            check(SmartPlaylists.restoreBackupJson(context,doc.smartPlaylists))
                            check(restoreProfile(context,doc.profile))
                            check(restorePortraits(context,doc.artistPortraits))
                        }
                        check(AppSettings.replacePortablePrefs(settings))
                        SearchHistory.reload()
                        ListeningStats.replaceFromLocalBackup(listening)
                        prepared.summary.copy(missing=missing)
                    } catch(e:Throwable) {
                        // Every old state was captured before any writes. No
                        // rollback touches audio or Android permissions.
                        if(doc!=null) {
                            runCatching { OfflinePlaylists.restoreBackupPlaylists(oldOffline) }
                            runCatching { LocalPlaylistStore.restoreBackupPlaylists(oldImported) }
                            runCatching { LibraryOrganizationStore.restoreBackupState(oldOrg) }
                            runCatching { SmartPlaylists.restoreBackupJson(context,old.smartPlaylists) }
                            runCatching { restoreProfile(context,old.profile, rollback=true) }
                            runCatching { restorePortraits(context,old.artistPortraits) }
                            added.forEach { it.delete() }
                        }
                        runCatching { AppSettings.replacePortablePrefs(PortableSettings.validate(old.settings)) }
                        runCatching { SearchHistory.reload() }
                        // Listening data is installed last with an atomic directory swap;
                        // a failure there retains its previous directory and counters.
                        throw e
                    }
                }
            }
        }
    }
}
