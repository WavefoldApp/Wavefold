package app.wavefold.player.data

import android.content.Context
import android.net.Uri
import android.os.Environment
import android.os.ParcelFileDescriptor
import android.provider.DocumentsContract
import android.system.Os
import app.wavefold.player.data.model.Song
import app.wavefold.player.data.settings.AppSettings
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest

/**
 * Opt-in background tag correction, only for already-writable files.
 * In-place patches are fixed-length and limited to existing metadata/padding.
 * Persist a rollback journal before writing, verify exact bytes, and restore
 * on failure. Never replace the file, shift audio, or bypass Android grants.
 */
internal object LocalArtistTagWriter {
    private const val MAX=8*1024*1024+32
    private val completed=object:LinkedHashMap<String,Boolean>(32,0.75f,true){
        override fun removeEldestEntry(e:MutableMap.MutableEntry<String,Boolean>?)=size>256
    }
    private fun treeDocument(context:Context,song:Song,write:Boolean=true):Uri? = runCatching {
        val tree=Uri.parse(AppSettings.localMusicFolderUri.value)
        if(tree.authority!="com.android.externalstorage.documents" ||
            context.contentResolver.persistedUriPermissions.none { it.uri==tree && (if(write)it.isWritePermission else it.isReadPermission) })return@runCatching null
        val path=song.localPath?.let { File(it).canonicalPath }?:return@runCatching null
        val treeId=DocumentsContract.getTreeDocumentId(tree)
        val vol=treeId.substringBefore(':')
        val root=if(vol.equals("primary",true))Environment.getExternalStorageDirectory().canonicalPath
            else "/storage/$vol"
        if(!path.startsWith("$root/"))return@runCatching null
        val relative=path.removePrefix("$root/")
        val folder=treeId.substringAfter(':',"").trimEnd('/')
        if(folder.isNotEmpty() && !relative.startsWith("$folder/"))return@runCatching null
        DocumentsContract.buildDocumentUriUsingTree(tree,"$vol:$relative")
    }.getOrNull()
    private fun open(context:Context,song:Song):ParcelFileDescriptor? {
        val uri=song.localUri?.let(Uri::parse)?:return null
        if(uri.scheme=="content") {
            runCatching{context.contentResolver.openFileDescriptor(uri,"rw")}.getOrNull()?.let{return it}
        }
        val doc=treeDocument(context,song)?:return null
        return runCatching{context.contentResolver.openFileDescriptor(doc,"rw")}.getOrNull()
    }
    private fun read(fd:java.io.FileDescriptor,at:Long,n:Int):ByteArray?=runCatching {
        if(n<0||n>MAX)return@runCatching null
        val bytes=ByteArray(n);var done=0
        while(done<n){val got=Os.pread(fd,bytes,done,n-done,at+done);if(got<=0)return@runCatching null;done+=got}
        bytes
    }.getOrNull()
    private fun write(fd:java.io.FileDescriptor,at:Long,bytes:ByteArray) {
        var done=0
        while(done<bytes.size){val length=Os.pwrite(fd,bytes,done,bytes.size-done,at+done);check(length>0);done+=length}
        Os.fsync(fd)
    }
    private fun journal(context:Context,song:Song):File {
        val id=MessageDigest.getInstance("SHA-256").digest(song.localUri.orEmpty().toByteArray())
            .joinToString(""){"%02x".format(it.toInt() and 255)}
        return File(File(context.noBackupFilesDir,"artist_tag_journal").apply{mkdirs()},id)
    }
    private fun saveJournal(file:File,size:Long,p:LocalArtistTagPatch.Patch) {
        val tmp=File(file.parentFile,file.name+".tmp")
        FileOutputStream(tmp).use{stream->
            DataOutputStream(stream).apply{writeLong(size);writeLong(p.offset);writeInt(p.before.size);write(p.before);write(p.after);flush()}
            stream.fd.sync()
        }
        check(tmp.renameTo(file)); // same private filesystem
    }
    private fun recover(fd:java.io.FileDescriptor,file:File,size:Long):Boolean {
        if(!file.exists())return true
        return runCatching {
            DataInputStream(file.inputStream().buffered()).use { input ->
                if(input.readLong()!=size)return@runCatching false
                val at=input.readLong();val n=input.readInt()
                if(at<0||n !in 1..MAX||at+n>size)return@runCatching false
                val before=ByteArray(n);val after=ByteArray(n);input.readFully(before);input.readFully(after)
                val current=read(fd,at,n)?:return@runCatching false
                if(current.contentEquals(before)||current.contentEquals(after)){file.delete();return@runCatching true}
                // Only restore a possible interrupted write, never overwrite a
                // third-party edit that differs from both versions.
                if(current.indices.any{current[it]!=before[it]&&current[it]!=after[it]})return@runCatching false
                write(fd,at,before)
                val ok=read(fd,at,n)?.contentEquals(before)==true
                if(ok)file.delete()
                ok
            }
        }.getOrDefault(false)
    }

    private const val MANUAL_ARTIST_PREF = "wavefold_manual_artist_tags"
    private fun manualArtistKey(song:Song):String? = song.localUri?.let{"uri:"+it}
    // Explicit edits take precedence over autonomous contributor completion.
    // Keep the marker by URI: a later rescan or title edit must not erase the
    // user's explicit decision to manage the artist credit personally.
    fun manuallyEditedArtist(context:Context,song:Song):Boolean {
        val prefs=context.getSharedPreferences(MANUAL_ARTIST_PREF,Context.MODE_PRIVATE)
        if(!prefs.contains("has_manual"))return false
        val key=manualArtistKey(song)?:return false
        return prefs.contains(key)
    }
    private fun markManualArtist(context:Context,song:Song) {
        manualArtistKey(song)?.let{context.getSharedPreferences(MANUAL_ARTIST_PREF,Context.MODE_PRIVATE).edit().putBoolean("has_manual",true).putBoolean(it,true).apply()}
    }
    enum class ManualResult { SAVED, UNCHANGED, PERMISSION, CHANGED, UNSUPPORTED, NEED_COPY, FAILED }
    private fun manualRead(context: Context, song: Song): ParcelFileDescriptor? {
        val uri = song.localUri?.let(Uri::parse)
        if(uri?.scheme=="content") runCatching { context.contentResolver.openFileDescriptor(uri,"r") }.getOrNull()?.let{return it}
        val doc=treeDocument(context,song,write=false)
        if(doc!=null)runCatching{ context.contentResolver.openFileDescriptor(doc,"r") }.getOrNull()?.let{return it}
        val path=if(uri?.scheme=="file")uri.path else song.localPath
        return path?.let{runCatching { ParcelFileDescriptor.open(File(it), ParcelFileDescriptor.MODE_READ_ONLY) }.getOrNull()}
    }
    private fun manualWrite(context:Context,song:Song):ParcelFileDescriptor? {
        open(context,song)?.let{return it}
        val uri=song.localUri?.let(Uri::parse)?:return null
        return if(uri.scheme=="file")runCatching {
            ParcelFileDescriptor.open(File(requireNotNull(uri.path)),ParcelFileDescriptor.MODE_READ_WRITE)
        }.getOrNull() else null
    }
    enum class ReadStatus { READY, ACCESS, UNSUPPORTED, RECOVERY }
    data class MetadataRead(val status:ReadStatus,val snapshot:LocalMetadataEdit.Snapshot?=null,
        val display:Map<LocalMetadataEdit.Field,String> = emptyMap())
    private fun displayMetadata(context:Context,song:Song):Map<LocalMetadataEdit.Field,String> {
        val fallback=mutableMapOf(LocalMetadataEdit.Field.TITLE to song.title,LocalMetadataEdit.Field.ARTIST to song.artist)
        song.albumName?.let{fallback[LocalMetadataEdit.Field.ALBUM]=it}
        runCatching {
            val retriever=android.media.MediaMetadataRetriever()
            try {
                retriever.setDataSource(context,Uri.parse(song.localUri.orEmpty()))
                val keys=mapOf(LocalMetadataEdit.Field.TITLE to android.media.MediaMetadataRetriever.METADATA_KEY_TITLE,
                    LocalMetadataEdit.Field.ARTIST to android.media.MediaMetadataRetriever.METADATA_KEY_ARTIST,
                    LocalMetadataEdit.Field.ALBUM to android.media.MediaMetadataRetriever.METADATA_KEY_ALBUM,
                    LocalMetadataEdit.Field.ALBUM_ARTIST to android.media.MediaMetadataRetriever.METADATA_KEY_ALBUMARTIST,
                    LocalMetadataEdit.Field.GENRE to android.media.MediaMetadataRetriever.METADATA_KEY_GENRE,
                    LocalMetadataEdit.Field.DATE to android.media.MediaMetadataRetriever.METADATA_KEY_YEAR,
                    LocalMetadataEdit.Field.TRACK to android.media.MediaMetadataRetriever.METADATA_KEY_CD_TRACK_NUMBER,
                    LocalMetadataEdit.Field.DISC to android.media.MediaMetadataRetriever.METADATA_KEY_DISC_NUMBER)
                keys.forEach{(field,key)->retriever.extractMetadata(key)?.takeIf{it.isNotBlank()}?.let{fallback[field]=it}}
            } finally {retriever.release()}
        }
        return fallback
    }
    @Synchronized
    fun metadataRead(context:Context,song:Song):MetadataRead {
        fun failure(status:ReadStatus)=MetadataRead(status,display=displayMetadata(context,song))
        return runCatching {
            val pending=journal(context,song)
            if(pending.exists()) {
                val recovered=manualWrite(context,song)?.use{recover(it.fileDescriptor,pending,Os.fstat(it.fileDescriptor).st_size)}==true
                if(!recovered)return@runCatching failure(ReadStatus.RECOVERY)
            }
            manualRead(context,song)?.use {
                val fd=it.fileDescriptor;val size=Os.fstat(fd).st_size
                if(size<12||read(fd,0,12)==null)return@use failure(ReadStatus.ACCESS)
                val snapshot=LocalMetadataEdit.open(size){at,n->read(fd,at,n)}?.snapshot
                if(snapshot!=null)MetadataRead(ReadStatus.READY,snapshot) else failure(ReadStatus.UNSUPPORTED)
            }?:failure(ReadStatus.ACCESS)
        }.getOrElse{failure(ReadStatus.ACCESS)}
    }
    fun metadataSnapshot(context:Context,song:Song):LocalMetadataEdit.Snapshot?=metadataRead(context,song).snapshot
    enum class BatchStatus { READY, UNCHANGED, ACCESS, UNSUPPORTED, NEED_COPY, FAILED }
    data class BatchPreview(val song:Song,val status:BatchStatus,val snapshot:LocalMetadataEdit.Snapshot?=null,
        val confirmedFields:Map<LocalMetadataEdit.Field,String> = emptyMap())
    /** Read-only planning: never recover a journal or acquire write access while previewing. */
    @Synchronized
    fun previewBatchMetadata(context:Context,song:Song,values:Map<LocalMetadataEdit.Field,String>):BatchPreview {
        fun item(status:BatchStatus,snapshot:LocalMetadataEdit.Snapshot?=null)=BatchPreview(song,status,snapshot,if(snapshot!=null)values else emptyMap())
        if(song.localUri==null||values.isEmpty()||values.keys.any{it !in LocalMetadataEdit.batchFields})return item(BatchStatus.UNSUPPORTED)
        if(journal(context,song).exists())return item(BatchStatus.FAILED)
        return runCatching {
            manualRead(context,song)?.use {
                val fd=it.fileDescriptor;val size=Os.fstat(fd).st_size
                if(size<12||read(fd,0,12)==null)return@use item(BatchStatus.ACCESS)
                val doc=LocalMetadataEdit.open(size){at,n->read(fd,at,n)}?:return@use item(BatchStatus.UNSUPPORTED)
                val snapshot=doc.snapshot
                when(LocalMetadataEdit.batchDisposition(doc,values)){
                    LocalMetadataEdit.BatchDisposition.CHANGE->item(BatchStatus.READY,snapshot)
                    LocalMetadataEdit.BatchDisposition.UNCHANGED->item(BatchStatus.UNCHANGED)
                    LocalMetadataEdit.BatchDisposition.UNSUPPORTED->item(BatchStatus.UNSUPPORTED)
                    LocalMetadataEdit.BatchDisposition.COPY_REQUIRED->item(BatchStatus.NEED_COPY)
                }
            }?:item(BatchStatus.ACCESS)
        }.getOrElse{item(BatchStatus.FAILED)}
    }
    /** A fresh fingerprint is checked again immediately before any writes. */
    fun writeBatchMetadata(context:Context,item:BatchPreview,values:Map<LocalMetadataEdit.Field,String>):ManualResult {
        val snapshot=item.snapshot?:return ManualResult.UNSUPPORTED
        if(item.status!=BatchStatus.READY||item.confirmedFields!=values||values.keys.any{it !in LocalMetadataEdit.batchFields})return ManualResult.UNSUPPORTED
        return writeMetadata(context,item.song,snapshot,values,publish=false)
    }
    @Synchronized
    fun publishBatchMetadata(context:Context,songs:List<Song>) {
        if(songs.isEmpty())return
        LocalMediaRepository.refreshEditedTagsBatch(context,songs)
        // Coalesce MediaStore scans, without waiting per track.
        songs.mapNotNull{it.localPath}.distinct().chunked(32).forEach{paths->
            runCatching{android.media.MediaScannerConnection.scanFile(context.applicationContext,paths.toTypedArray(),null,null)}
        }
        songs.mapNotNull{it.localUri}.distinct().forEach{uri->
            runCatching{context.contentResolver.notifyChange(Uri.parse(uri),null)}
        }
    }
    @Synchronized
    fun writeMetadata(context:Context,song:Song,snapshot:LocalMetadataEdit.Snapshot,values:Map<LocalMetadataEdit.Field,String>,publish:Boolean=true):ManualResult {
        val handle=manualWrite(context,song)?:return ManualResult.PERMISSION
        val result=runCatching {handle.use {
            val fd=it.fileDescriptor;val size=Os.fstat(fd).st_size
            val pending=journal(context,song)
            if(!recover(fd,pending,size))return@use ManualResult.FAILED
            val doc=LocalMetadataEdit.open(size){at,n->read(fd,at,n)}?:return@use ManualResult.UNSUPPORTED
            if(doc.snapshot.fingerprint!=snapshot.fingerprint || doc.snapshot.format!=snapshot.format)return@use ManualResult.CHANGED
            if(values.all{(k,v)->v==snapshot.values[k].orEmpty()})return@use ManualResult.UNCHANGED
            val change=doc.plan(values)?:return@use ManualResult.UNSUPPORTED
            if(!change.inPlace)return@use ManualResult.NEED_COPY
            if(read(fd,change.offset,change.before.size)?.contentEquals(change.before)!=true)return@use ManualResult.CHANGED
            val patch=LocalArtistTagPatch.Patch(change.offset,change.before,change.after)
            saveJournal(pending,size,patch)
            try {
                write(fd,patch.offset,patch.after)
                if(Os.fstat(fd).st_size!=size||read(fd,patch.offset,patch.after.size)?.contentEquals(patch.after)!=true)error("tag verification")
                pending.delete()
                if(values.containsKey(LocalMetadataEdit.Field.ARTIST)&&values[LocalMetadataEdit.Field.ARTIST]!=snapshot.values[LocalMetadataEdit.Field.ARTIST].orEmpty())markManualArtist(context,song)
                ManualResult.SAVED
            }catch(e:Exception){
                recover(fd,pending,size)
                ManualResult.FAILED
            }
        }}.getOrDefault(ManualResult.FAILED)
        if(result==ManualResult.SAVED&&publish) {
            // MediaStore refreshes the same file identity; the editor never
            // replaces or deletes a track, so playlists/likes survive.
            LocalMediaRepository.refreshEditedTags(context,song)
            song.localPath?.let { path ->runCatching {
                val scanned=java.util.concurrent.CountDownLatch(1)
                android.media.MediaScannerConnection.scanFile(context.applicationContext,arrayOf(path),null){_,_->scanned.countDown()}
                scanned.await(2,java.util.concurrent.TimeUnit.SECONDS)
            } }
            song.localUri?.let { uri ->runCatching {context.contentResolver.notifyChange(Uri.parse(uri),null)} }
        }
        return result
    }
    /** Export is deliberately a distinct new SAF document. Audio bytes are
     * streamed untouched; source is read-only, never rewritten or truncated. */
    @Synchronized
    fun exportMetadataCopy(context:Context,song:Song,snapshot:LocalMetadataEdit.Snapshot,values:Map<LocalMetadataEdit.Field,String>,destination:Uri):ManualResult {
        if(!snapshot.canExport || destination.toString()==song.localUri || destination==treeDocument(context,song))return ManualResult.UNSUPPORTED
        val result=runCatching {
            manualRead(context,song)?.use { input ->
                val fd=input.fileDescriptor;val size=Os.fstat(fd).st_size
                val doc=LocalMetadataEdit.open(size){at,n->read(fd,at,n)}?:return@use ManualResult.UNSUPPORTED
                if(doc.snapshot.fingerprint!=snapshot.fingerprint)return@use ManualResult.CHANGED
                val change=doc.plan(values)?:return@use ManualResult.UNSUPPORTED
                if(change.offset!=0L)return@use ManualResult.UNSUPPORTED
                val target=context.contentResolver.openFileDescriptor(destination,"rw")?:return@use ManualResult.PERMISSION
                target.use{ out ->
                    // A provider/user must supply a genuinely new document.
                    if(Os.fstat(out.fileDescriptor).st_size!=0L)return@use ManualResult.FAILED
                    write(out.fileDescriptor,0,change.after)
                    val buffer=ByteArray(64*1024);var at=change.before.size.toLong();var to=change.after.size.toLong()
                    while(at<size){
                        val count=Os.pread(fd,buffer,0,minOf(buffer.size.toLong(),size-at).toInt(),at)
                        check(count>0)
                        var done=0
                        while(done<count){val n=Os.pwrite(out.fileDescriptor,buffer,done,count-done,to+done);check(n>0);done+=n}
                        at+=count;to+=count
                    }
                    Os.fsync(out.fileDescriptor)
                    check(Os.fstat(out.fileDescriptor).st_size==to)
                    check(read(out.fileDescriptor,0,change.after.size)?.contentEquals(change.after)==true)
                    ManualResult.SAVED
                }
            }?:ManualResult.PERMISSION
        }.getOrDefault(ManualResult.FAILED)
        return result
    }

    @Synchronized
    fun recoverIfNeeded(context:Context,song:Song) {
        if(!AppSettings.autoWriteTrackCredits.value || song.localUri==null)return
        val dir=File(context.noBackupFilesDir,"artist_tag_journal")
        if(dir.list().isNullOrEmpty())return
        val file=journal(context,song)
        if(!file.exists())return
        runCatching { open(context,song)?.use { recover(it.fileDescriptor,file,Os.fstat(it.fileDescriptor).st_size) } }
    }

    @Synchronized
    fun tryWrite(context:Context,song:Song,updated:String):Boolean {
        if(!AppSettings.autoWriteTrackCredits.value||manuallyEditedArtist(context,song))return false
        val original=song.localFileArtist?:song.artist
        val uri=song.localUri?:return false
        if(!LocalTrackCredits.realCorrection(original,updated))return false
        val grant=AppSettings.localMusicFolderUri.value+context.contentResolver.persistedUriPermissions.count { it.isWritePermission }
        val key="$uri:${song.localDateModifiedSeconds}:$updated:$grant"
        completed[key]?.let{return it}
        val handle=open(context,song)?:run{completed[key]=false;return false}
        val success=runCatching { handle.use {
            val fd=it.fileDescriptor;val size=Os.fstat(fd).st_size
            if(size<=0)return@use false
            val journal=journal(context,song)
            if(!recover(fd,journal,size))return@use false
            val patch=LocalArtistTagPatch.plan(size,{at,n->read(fd,at,n)},original,updated)?:return@use false
            check(patch.before.size==patch.after.size)
            if(read(fd,patch.offset,patch.before.size)?.contentEquals(patch.before)!=true)return@use false
            saveJournal(journal,size,patch)
            try {
                write(fd,patch.offset,patch.after)
                if(read(fd,patch.offset,patch.after.size)?.contentEquals(patch.after)!=true)error("tag verification failed")
                journal.delete()
                true
            } catch(e:Exception) {
                recover(fd,journal,size)
                false
            }
        }}.getOrDefault(false)
        completed[key]=success
        if(success) song.localPath?.let { path ->
            runCatching { android.media.MediaScannerConnection.scanFile(context.applicationContext,arrayOf(path),null,null) }
        }
        return success
    }
}
