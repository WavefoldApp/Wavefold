package app.wavefold.player.data.listentogether

import java.io.Closeable
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.security.GeneralSecurityException
import java.security.SecureRandom
import java.util.Base64
import java.util.concurrent.locks.ReentrantLock
import java.util.concurrent.TimeUnit
import kotlin.concurrent.withLock
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * Optional audio lane for an admitted Tor session. A separate random 256-bit
 * key per participant travels only in the PQ-authenticated admission envelope.
 * The bearer credential is not the encryption key. The host is a participant,
 * not an untrusted forwarding relay. No filename/path/library is transmitted.
 */
internal object HostedAudioWire {
    const val MAX_BYTES = 256 * 1024 * 1024
    const val MAX_QUEUE = 20
    const val MAX_ROOM_BYTES = 512L * 1024 * 1024
    const val CHUNK = 512 * 1024
    const val RANGE_MAX = 1024 * 1024
    const val COVER_MAX = 192 * 1024
    const val LYRICS_MAX = 48 * 1024
    const val METADATA_MAX = 1100
    const val MAX_FRAME = RANGE_MAX + 512
    const val ID_LENGTH = 64
    const val FIRST_RANGE=128*1024
    const val HOST_READY_WAIT_MS=12_000L
    const val MANIFEST_BUDGET_MS=45_000L
    const val DECODER_STALL_MS=30_000L
    fun canReconcile(playing:Boolean,initialAligned:Boolean,now:Long,readySince:Long,lastSeek:Long):Boolean =
        !playing || !initialAligned || (readySince>0 && now-readySince>=1_500L && now-lastSeek>=4_000L)
    fun hostCanStart(ready:Int,guests:Int,now:Long,deadline:Long):Boolean =
        ready==guests || (deadline>0 && now>=deadline)
    fun preparationExpired(now:Long,since:Long,budget:Long):Boolean =
        since>=0 && now>=since && now-since>=budget
    fun nextRangeSize(bytes:Int,elapsedMillis:Long):Int =
        ((bytes.coerceIn(1,RANGE_MAX).toLong()*1500L/elapsedMillis.coerceAtLeast(1L))
            .coerceIn(FIRST_RANGE.toLong(),RANGE_MAX.toLong())/65536L*65536L).toInt()
    private val random = SecureRandom()
    private val idPattern = Regex("[0-9a-f]{64}")
    private val roomPattern = Regex("[A-Za-z0-9_-]{22}")
    private val enc = Base64.getUrlEncoder().withoutPadding()
    private val dec = Base64.getUrlDecoder()
    val actions = setOf("begin", "append", "finish", "cancel", "meta", "chunk", "ready", "leave", "queue", "status", "manifest", "range", "permissions", "control", "roomState", "rtcAvailable", "rtcOffer", "rtcAnswer")

    fun newKey() = ByteArray(32).also(random::nextBytes)
    fun encodeKey(key: ByteArray) = enc.encodeToString(key)
    fun decodeKey(encoded: String): ByteArray = try {
        dec.decode(encoded).also { if (it.size != 32 || enc.encodeToString(it) != encoded) invalid() }
    } catch (_: IllegalArgumentException) { invalid() }
    fun id() = newKey().joinToString("") { "%02x".format(it.toInt() and 255) }
    fun validId(value: String) = idPattern.matches(value)
    fun bytesId(value: String): ByteArray {
        if (!validId(value)) invalid()
        return value.encodeToByteArray()
    }
    fun readId(bytes: ByteArray): String = bytes.decodeToString().also { if (!validId(it)) invalid() }

    private fun aad(room: String, action: String, reply: Boolean, seq: Long): ByteArray {
        if (!roomPattern.matches(room) || action !in actions || seq <= 0) invalid()
        return "wavefold.audio.v1/$room/$action/${if (reply) "response" else "request"}/$seq".encodeToByteArray()
    }
    fun seal(key: ByteArray, room: String, action: String, reply: Boolean, seq: Long, bytes: ByteArray): ByteArray {
        if (key.size != 32 || bytes.size > MAX_FRAME - 36) invalid()
        val nonce = ByteArray(12).also(random::nextBytes)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(128, nonce))
        cipher.updateAAD(aad(room, action, reply, seq))
        // Write directly into the authenticated frame: no intermediate ciphertext copy.
        val frame=ByteArray(36+bytes.size)
        ByteBuffer.wrap(frame).putLong(seq).put(nonce)
        val written=cipher.doFinal(bytes,0,bytes.size,frame,20)
        if(written!=bytes.size+16)invalid()
        return frame
    }
    data class Opened(val seq: Long, val bytes: ByteArray)
    fun open(key: ByteArray, room: String, action: String, reply: Boolean, frame: ByteArray): Opened {
        if (frame.size !in 36..MAX_FRAME || key.size != 32) invalid()
        val buf = ByteBuffer.wrap(frame)
        val seq = buf.long
        val nonce = ByteArray(12).also(buf::get)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(128, nonce))
        cipher.updateAAD(aad(room, action, reply, seq))
        return Opened(seq,cipher.doFinal(frame,20,frame.size-20))
    }

    /** UTF-8 bounded public-in-room tags, never local URI or file path. */
    fun cleanTag(input:String?,max:Int=256,keepSlash:Boolean=false):String {
        val safe=input.orEmpty().filterNot{it.isISOControl() || (!keepSlash && (it=='/' || it==92.toChar()))}.trim()
        var end=minOf(safe.length,max)
        while(end>0 && safe.substring(0,end).encodeToByteArray().size>max)end--
        if(end>0 && safe[end-1].isHighSurrogate())end--
        return safe.substring(0,end)
    }
    data class Metadata(val size:Int,val title:String,val mime:String,val artist:String="",val album:String="") {
        init {
            require(size in 1..MAX_BYTES && title.isNotBlank() &&
                title.none{it=='/'||it==92.toChar()} && listOf(title,artist,album).all{it.encodeToByteArray().size<=256 && it.none{c->c.isISOControl()}} &&
                mime in setOf("audio/mpeg","audio/mp4","audio/aac","audio/flac","audio/ogg","audio/wav","audio/x-wav"))
        }
        fun encode():ByteArray {
            val a=title.encodeToByteArray();val b=mime.encodeToByteArray()
            val c=artist.encodeToByteArray();val d=album.encodeToByteArray()
            return ByteBuffer.allocate(20+a.size+b.size+c.size+d.size).putInt(size)
                .putInt(a.size).put(a).putInt(b.size).put(b).putInt(c.size).put(c).putInt(d.size).put(d).array()
        }
        companion object {
            fun decode(bytes:ByteArray):Metadata {
                if(bytes.size !in 14..METADATA_MAX)invalid()
                try {
                    val buf=ByteBuffer.wrap(bytes);val size=buf.int
                    fun tag(max:Int,min:Int=0):String {
                        val n=buf.int
                        if(n !in min..max || n>buf.remaining())invalid()
                        return ByteArray(n).also(buf::get).decodeToString(throwOnInvalidSequence=true)
                    }
                    val title=tag(256,1);val mime=tag(32,1)
                    // Accept previously encoded title-only records; never invent credits.
                    val artist=if(buf.hasRemaining())tag(256) else ""
                    val album=if(buf.hasRemaining())tag(256) else ""
                    if(buf.hasRemaining())invalid()
                    return Metadata(size,title,mime,artist,album)
                }catch(_:Exception){invalid()}
            }
        }
    }
    data class Manifest(val metadata:Metadata,val cover:ByteArray,val lyrics:String,val prefix:ByteArray=ByteArray(0)) {
        fun encode():ByteArray {
            val m=metadata.encode();val l=lyrics.encodeToByteArray()
            require(cover.size<=COVER_MAX && l.size<=LYRICS_MAX && prefix.size<=minOf(FIRST_RANGE,metadata.size))
            return ByteBuffer.allocate(12+m.size+cover.size+l.size+(if(prefix.isEmpty())0 else 4+prefix.size)).putInt(m.size).put(m)
                .putInt(cover.size).put(cover).putInt(l.size).put(l).apply{if(prefix.isNotEmpty())putInt(prefix.size).put(prefix)}.array()
        }
        companion object {
            fun decode(bytes:ByteArray):Manifest {
                if(bytes.size>METADATA_MAX+COVER_MAX+LYRICS_MAX+FIRST_RANGE+16)invalid()
                try {
                    val b=ByteBuffer.wrap(bytes)
                    fun part(max:Int):ByteArray {
                        val n=b.int
                        if(n !in 0..max || n>b.remaining())invalid()
                        return ByteArray(n).also(b::get)
                    }
                    val m=Metadata.decode(part(METADATA_MAX))
                    val cover=part(COVER_MAX);val lyrics=part(LYRICS_MAX).decodeToString(throwOnInvalidSequence=true)
                    val prefix=if(b.hasRemaining())part(minOf(FIRST_RANGE,m.size)) else ByteArray(0)
                    if(b.hasRemaining())invalid()
                    return Manifest(m,cover,lyrics,prefix)
                }catch(_:Exception){invalid()}
            }
        }
    }

    /** Room-scoped options. Host always controls the final timeline. */
    data class Permissions(val autoContributions:Boolean=false,val guestControls:Boolean=false) {
        fun encode()=byteArrayOf(((if(autoContributions)1 else 0) or (if(guestControls)2 else 0)).toByte())
        companion object {
            fun decode(bytes:ByteArray):Permissions {
                if(bytes.size!=1 || bytes[0].toInt() !in 0..3)invalid()
                val bits=bytes[0].toInt()
                return Permissions(bits and 1!=0,bits and 2!=0)
            }
        }
    }
    enum class ControlAction { PLAY,PAUSE,NEXT,SEEK,JUMP,REMOVE,REORDER }
    data class Control(val action:ControlAction,val expected:String,val target:String?=null,val to:String?=null,val position:Long=0) {
        fun encode():ByteArray {
            val targets=when(action) {
                ControlAction.JUMP,ControlAction.REMOVE->listOf(bytesId(requireNotNull(target)))
                ControlAction.REORDER->listOf(bytesId(requireNotNull(target)),bytesId(requireNotNull(to)))
                else->emptyList()
            }
            require(position in 0..604_800_000L && (action==ControlAction.SEEK || position==0L))
            return ByteBuffer.allocate(1+ID_LENGTH+targets.sumOf{it.size}+8).put(action.ordinal.toByte())
                .put(bytesId(expected)).apply{targets.forEach{put(it)}}.putLong(position).array()
        }
        companion object {
            fun decode(data:ByteArray):Control {
                if(data.size !in (1+ID_LENGTH+8)..(1+ID_LENGTH*3+8))invalid()
                try {
                    val b=ByteBuffer.wrap(data)
                    val action=ControlAction.entries.getOrNull(b.get().toInt())?:invalid()
                    fun id()=readId(ByteArray(ID_LENGTH).also(b::get))
                    val expected=id()
                    val one=if(action in setOf(ControlAction.JUMP,ControlAction.REMOVE,ControlAction.REORDER))id() else null
                    val two=if(action==ControlAction.REORDER)id() else null
                    val position=b.long
                    val c=Control(action,expected,one,two,position)
                    if(b.hasRemaining() || !c.encode().contentEquals(data))invalid()
                    return c
                }catch(_:Exception){invalid()}
            }
        }
    }

    data class QueueEntry(val id:String,val metadata:Metadata)
    /** The signed playback ID is authoritative, not the cached queue head. */
    fun upcomingFor(entries:List<QueueEntry>,activeId:String?):List<QueueEntry> {
        val index=entries.indexOfFirst{it.id==activeId}
        return if(index>=0)entries.drop(index+1) else emptyList()
    }
    /** Catch up after a decoder stall only if the target is already buffered.
     * This avoids sending a slow range transport into a seek/refill loop. */
    fun bufferedCatchup(actual:Long,target:Long,buffered:Long,now:Long,lastSeek:Long):Boolean =
        target-actual>=350L && buffered-target>=250L && now-lastSeek>=750L

    fun encodeQueue(entries:List<QueueEntry>):ByteArray {
        require(entries.size<=MAX_QUEUE+1)
        val items=entries.map { e ->
            val meta=e.metadata.encode()
            ByteBuffer.allocate(ID_LENGTH+4+meta.size).put(bytesId(e.id)).putInt(meta.size).put(meta).array()
        }
        return ByteBuffer.allocate(4+items.sumOf{it.size}).putInt(items.size).apply{items.forEach{put(it)}}.array()
    }
    fun decodeQueue(bytes:ByteArray):List<QueueEntry> {
        try {
            val b=ByteBuffer.wrap(bytes)
            val count=b.int
            if(count !in 0..MAX_QUEUE+1) invalid()
            val result=List(count) {
                val id=readId(ByteArray(ID_LENGTH).also(b::get))
                val length=b.int
                if(length !in 14..METADATA_MAX || length>b.remaining()) invalid()
                QueueEntry(id,Metadata.decode(ByteArray(length).also(b::get)))
            }
            if(b.hasRemaining() || result.map{it.id}.distinct().size!=result.size)invalid()
            return result
        } catch(_:Exception){invalid()}
    }

    /** One authenticated status request replaces separate queue and permission polls. */
    data class RoomState(val title:String,val permissions:Permissions,val ready:Int,val guests:Int,val entries:List<QueueEntry>) {
        fun encode():ByteArray {
            val t=title.encodeToByteArray()
            require(t.size<=256 && title.none{it.isISOControl()} && ready in 0..guests && guests in 0..128)
            val q=encodeQueue(entries)
            return ByteBuffer.allocate(13+t.size+q.size).putInt(t.size).put(t)
                .put(permissions.encode()).putInt(ready).putInt(guests).put(q).array()
        }
        companion object {
            fun decode(bytes:ByteArray):RoomState {
                try {
                    val b=ByteBuffer.wrap(bytes)
                    val n=b.int
                    if(n !in 0..256 || n>b.remaining()-9)invalid()
                    val t=ByteArray(n).also(b::get).decodeToString(throwOnInvalidSequence=true)
                    val options=Permissions.decode(byteArrayOf(b.get()))
                    val ready=b.int;val guests=b.int
                    val entries=decodeQueue(ByteArray(b.remaining()).also(b::get))
                    return RoomState(t,options,ready,guests,entries).also{it.encode()}
                }catch(_:Exception){invalid()}
            }
        }
    }

    /** Bounded selected-file copy, never trust a provider's claimed length. */
    fun copySelected(input: InputStream,target: File): Int {
        try {
            var total=0
            target.outputStream().use { output ->
                val buffer=ByteArray(CHUNK)
                while(true) {
                    val n=input.read(buffer)
                    if(n<0) break
                    if(n==0) continue
                    total+=n
                    if(total>MAX_BYTES) throw IOException("Audio exceeds room limit")
                    output.write(buffer,0,n)
                }
            }
            if(total==0) throw IOException("Empty audio")
            return total
        } catch (e: Exception) { target.delete(); throw e }
    }
    fun invalid(): Nothing = throw GeneralSecurityException("Private audio unavailable")
}

/** Optional direct transport is negotiated inside the existing encrypted Tor lane. */
internal interface HostedDirectHost:Closeable {
    fun offer(room:String,sdp:ByteArray)
    fun answer(room:String):ByteArray
    fun forget(room:String)
}
internal interface HostedDirectRange:Closeable {
    fun exchange(frame:ByteArray):ByteArray
}
internal class HostedAudioStore(private val directory: File,private val title:String="",private val now: ()->Long): Closeable {
    data class Track(val id:String,val metadata:HostedAudioWire.Metadata,val file:File) {
        override fun toString()="Private shared audio"
    }
    private data class Peer(val key:ByteArray,var seq:Long=0,val readyIds:MutableSet<String> = mutableSetOf(), var lastId:String?=null, var lastStatus:Int=0, var lastControl:Long=Long.MIN_VALUE)
    private data class Upload(val owner:String,val track:Track,var offset:Int,var expiry:Long)
    private val peers=mutableMapOf<String,Peer>()
    private var upload:Upload?=null
    private var pending:Track?=null
    private var pendingOwner:String?=null
    private var current:Track?=null
    private val queued=ArrayDeque<Track>()
    private var closed=false
    private var permissions=HostedAudioWire.Permissions()
    private var direct:HostedDirectHost?=null
    @Synchronized fun enableDirect(value:HostedDirectHost){check(!closed && direct==null);direct=value}
    private data class RequestControl(val owner:String,val command:HostedAudioWire.Control,val receivedAt:Long)
    private val controls=ArrayDeque<RequestControl>()
    @Synchronized fun permissions():HostedAudioWire.Permissions=permissions
    @Synchronized fun setPermissions(value:HostedAudioWire.Permissions) {
        permissions=value
        if(!value.guestControls)controls.clear()
    }
    private fun validControl(command:HostedAudioWire.Control):Boolean {
        if(current?.id!=command.expected)return false
        return when(command.action) {
            HostedAudioWire.ControlAction.JUMP,HostedAudioWire.ControlAction.REMOVE->queued.any{it.id==command.target}
            HostedAudioWire.ControlAction.REORDER->command.target!=command.to && queued.any{it.id==command.target} && queued.any{it.id==command.to}
            HostedAudioWire.ControlAction.NEXT->queued.isNotEmpty()
            else->true
        }
    }
    @Synchronized fun pollControl():HostedAudioWire.Control? {
        if(!permissions.guestControls || closed){controls.clear();return null}
        while(controls.isNotEmpty()) {
            val request=controls.removeFirst()
            if(request.owner in peers && now()-request.receivedAt in 0..5000 && validControl(request.command))return request.command
        }
        return null
    }
    init { check(directory.mkdirs() || directory.isDirectory) }

    @Synchronized fun register(room:String):ByteArray {
        check(!closed && room !in peers)
        val key=HostedAudioWire.newKey()
        peers[room]=Peer(key)
        return key.copyOf()
    }
    @Synchronized fun key(room:String):ByteArray?=peers[room]?.key?.copyOf()
    @Synchronized fun unregister(room:String) {
        peers.remove(room)?.key?.fill(0)
        direct?.forget(room)
        controls.removeAll{it.owner==room}
        if(upload?.owner==room) clearUpload()
        if(pendingOwner==room)reject()
    }
    private fun clearUpload() { upload?.track?.file?.delete(); upload=null }
    private fun deleteTrack(track:Track) {
        track.file.delete()
        File(track.file.parentFile,track.file.name+".cover.jpg").delete()
        File(track.file.parentFile,track.file.name+".lyrics.txt").delete()
    }
    private fun prune() { if(upload?.let { now()>=it.expiry }==true) clearUpload() }
    @Synchronized fun pending():Track? { prune(); return pending }
    @Synchronized fun current():Track?=current
    @Synchronized fun lineup():List<Track> = listOfNotNull(current)+queued.toList()
    private fun canAdd(size:Int):Boolean {
        val used=lineup().sumOf{it.metadata.size.toLong()}+(pending?.metadata?.size?:0)+(upload?.track?.metadata?.size?:0)
        return queued.size+(if(pending!=null)1 else 0)+(if(upload!=null)1 else 0)<HostedAudioWire.MAX_QUEUE &&
            used+size<=HostedAudioWire.MAX_ROOM_BYTES
    }
    private fun enqueue(track:Track):Track {
        if(current==null)current=track else queued.addLast(track)
        return track
    }
    /** Advance only from the expected current ID; a duplicate end event cannot skip a song. */
    @Synchronized fun advance(expected:String):Track? {
        if(current?.id!=expected || queued.isEmpty())return null
        val next=queued.removeFirst()
        current?.let { old ->
            deleteTrack(old)
            peers.values.forEach{it.readyIds.remove(old.id)}
        }
        current=next
        return next
    }
    /** Jump by stable identifier; keep other upcoming tracks in their order. */
    @Synchronized fun jump(expected:String,target:String):Track? {
        if(current?.id!=expected)return null
        val next=queued.firstOrNull{it.id==target} ?: return null
        queued.remove(next)
        current?.let{old->deleteTrack(old);peers.values.forEach{it.readyIds.remove(old.id)}}
        current=next
        return next
    }
    @Synchronized fun reorder(fromId:String,toId:String):Boolean {
        val from=queued.indexOfFirst{it.id==fromId};val to=queued.indexOfFirst{it.id==toId}
        if(from<0 || to<0 || from==to)return false
        val item=queued.removeAt(from); queued.add(to,item);return true
    }
    @Synchronized fun removeQueued(id:String):Boolean {
        val item=queued.firstOrNull{it.id==id} ?: return false
        queued.remove(item)
        peers.values.forEach{it.readyIds.remove(id)}
        deleteTrack(item)
        return true
    }
    @Synchronized fun readiness():Pair<Int,Int> = peers.values.count { current?.id in it.readyIds } to peers.size
    @Synchronized fun approve():Track? {
        val candidate=pending ?: return null
        pendingOwner?.let { peers[it]?.lastStatus=2 }
        pending=null;pendingOwner=null
        return enqueue(candidate)
    }
    @Synchronized fun reject() { pendingOwner?.let { peers[it]?.lastStatus=3 }; pending?.let(::deleteTrack); pending=null;pendingOwner=null }
    @Synchronized fun setLocal(meta:HostedAudioWire.Metadata,source:File):Track {
        check(!closed && source.parentFile==directory && source.length()==meta.size.toLong())
        check(canAdd(meta.size))
        return enqueue(Track(HostedAudioWire.id(),meta,source))
    }
    fun tempFile()=File.createTempFile("track-",".audio",directory)
    @Synchronized fun transact(room:String, action:String, frame:ByteArray):ByteArray {
        prune()
        if(closed) HostedAudioWire.invalid()
        val peer=peers[room] ?: HostedAudioWire.invalid()
        val request=HostedAudioWire.open(peer.key,room,action,false,frame)
        if(request.seq<=peer.seq) HostedAudioWire.invalid()
        peer.seq=request.seq
        val bytes=request.bytes
        val response=when(action) {
            "rtcAvailable" -> { if(bytes.isNotEmpty())HostedAudioWire.invalid();byteArrayOf(if(direct!=null)1 else 0) }
            "rtcOffer" -> { if(bytes.size !in 1..32_768)HostedAudioWire.invalid();(direct?:HostedAudioWire.invalid()).offer(room,bytes);ByteArray(0) }
            "rtcAnswer" -> { if(bytes.isNotEmpty())HostedAudioWire.invalid();(direct?:HostedAudioWire.invalid()).answer(room) }

            "begin" -> {
                if(pending!=null || upload!=null) HostedAudioWire.invalid()
                val meta=HostedAudioWire.Metadata.decode(bytes)
                if(!canAdd(meta.size)) HostedAudioWire.invalid()
                val track=Track(HostedAudioWire.id(),meta,tempFile())
                upload=Upload(room,track,0,now()+300_000L)
                ByteArray(0)
            }
            "append" -> {
                val u=upload?.takeIf { it.owner==room } ?: HostedAudioWire.invalid()
                if(bytes.size !in 1..HostedAudioWire.CHUNK || u.offset+bytes.size>u.track.metadata.size) HostedAudioWire.invalid()
                try {
                    u.track.file.appendBytes(bytes)
                    u.offset+=bytes.size
                    u.expiry=now()+300_000L
                } catch(e:IOException){ clearUpload(); throw e }
                ByteArray(0)
            }
            "finish" -> {
                val u=upload?.takeIf { it.owner==room } ?: HostedAudioWire.invalid()
                if(bytes.isNotEmpty() || u.offset!=u.track.metadata.size) HostedAudioWire.invalid()
                pending=u.track
                pendingOwner=room
                peer.lastId=u.track.id; peer.lastStatus=1
                upload=null
                HostedAudioWire.bytesId(u.track.id)
            }
            "cancel" -> {
                if(bytes.isNotEmpty()) HostedAudioWire.invalid()
                if(upload?.owner==room) clearUpload()
                ByteArray(0)
            }
            "roomState" -> {
                if(bytes.isNotEmpty())HostedAudioWire.invalid()
                val ready=readiness()
                HostedAudioWire.RoomState(HostedAudioWire.cleanTag(title,keepSlash=true),permissions,ready.first,ready.second,
                    lineup().map{HostedAudioWire.QueueEntry(it.id,it.metadata)}).encode()
            }
            "permissions" -> {
                if(bytes.isNotEmpty())HostedAudioWire.invalid()
                permissions.encode()
            }
            "control" -> {
                val command=HostedAudioWire.Control.decode(bytes)
                val time=now()
                val allowed=permissions.guestControls && validControl(command) && controls.size<16 &&
                    (peer.lastControl==Long.MIN_VALUE || time-peer.lastControl>=300L)
                if(allowed) {
                    peer.lastControl=time;controls.addLast(RequestControl(room,command,time))
                }
                byteArrayOf(if(allowed)1 else 0)
            }
            "status" -> {
                val id=HostedAudioWire.readId(bytes)
                if(peer.lastId!=id) HostedAudioWire.invalid()
                byteArrayOf(peer.lastStatus.toByte())
            }
            "queue" -> {
                if(bytes.isNotEmpty()) HostedAudioWire.invalid()
                HostedAudioWire.encodeQueue(lineup().map{HostedAudioWire.QueueEntry(it.id,it.metadata)})
            }
            "manifest" -> {
                val id=HostedAudioWire.readId(bytes)
                val t=lineup().firstOrNull{it.id==id} ?: HostedAudioWire.invalid()
                fun sidecar(suffix:String,max:Int):ByteArray {
                    val f=File(t.file.parentFile,t.file.name+suffix)
                    if(f.length() !in 1..max.toLong())return ByteArray(0)
                    return f.readBytes().takeIf{it.size<=max}?:ByteArray(0)
                }
                HostedAudioWire.Manifest(t.metadata,sidecar(".cover.jpg",HostedAudioWire.COVER_MAX),
                    sidecar(".lyrics.txt",HostedAudioWire.LYRICS_MAX).decodeToString(),
                    RandomAccessFile(t.file,"r").use{f->ByteArray(minOf(HostedAudioWire.FIRST_RANGE,t.metadata.size)).also(f::readFully)}).encode()
            }
            "range" -> {
                if(bytes.size!=HostedAudioWire.ID_LENGTH+8)HostedAudioWire.invalid()
                val id=HostedAudioWire.readId(bytes.copyOfRange(0,HostedAudioWire.ID_LENGTH))
                val t=lineup().firstOrNull{it.id==id} ?: HostedAudioWire.invalid()
                val b=ByteBuffer.wrap(bytes,HostedAudioWire.ID_LENGTH,8)
                val offset=b.int;val count=b.int
                if(offset<0 || offset>=t.metadata.size || count !in 1..HostedAudioWire.RANGE_MAX ||
                    count>t.metadata.size-offset)HostedAudioWire.invalid()
                RandomAccessFile(t.file,"r").use { f-> f.seek(offset.toLong());ByteArray(count).also(f::readFully) }
            }
            "meta" -> {
                val id=HostedAudioWire.readId(bytes)
                val t=lineup().firstOrNull{it.id==id} ?: HostedAudioWire.invalid()
                t.metadata.encode()
            }
            "leave" -> {
                if(bytes.isNotEmpty()) HostedAudioWire.invalid()
                ByteArray(0)
            }
            "ready" -> {
                val id=HostedAudioWire.readId(bytes)
                if(lineup().none{it.id==id}) HostedAudioWire.invalid()
                peer.readyIds.add(id)
                ByteArray(0)
            }
            "chunk" -> {
                if(bytes.size!=HostedAudioWire.ID_LENGTH+4) HostedAudioWire.invalid()
                val id=HostedAudioWire.readId(bytes.copyOfRange(0,HostedAudioWire.ID_LENGTH))
                val t=lineup().firstOrNull{it.id==id} ?: HostedAudioWire.invalid()
                val offset=ByteBuffer.wrap(bytes,HostedAudioWire.ID_LENGTH,4).int
                if(offset<0 || offset>=t.metadata.size || offset%HostedAudioWire.CHUNK!=0) HostedAudioWire.invalid()
                RandomAccessFile(t.file,"r").use { file ->
                    file.seek(offset.toLong())
                    ByteArray(minOf(HostedAudioWire.CHUNK,t.metadata.size-offset)).also(file::readFully)
                }
            }
            else -> HostedAudioWire.invalid()
        }
        val sealed=HostedAudioWire.seal(peer.key,room,action,true,request.seq,response)
        if(action=="leave")unregister(room)
        return sealed
    }
    @Synchronized override fun close() {
        closed=true;controls.clear();direct?.close();direct=null
        peers.values.forEach { it.key.fill(0) };peers.clear()
        clearUpload();reject();current?.let(::deleteTrack);current=null
        queued.forEach(::deleteTrack);queued.clear()
        directory.deleteRecursively()
    }
}

/** Serial authenticated requests, independently encrypted from the Tor channel. */
internal class HostedAudioClient(private val room:String,private val key:ByteArray,
    private val exchange:(String,ByteArray)->ByteArray):Closeable {
    private var seq=0L
    private var closed=false
    @Volatile private var direct:HostedDirectRange?=null
    fun directAvailable():Boolean=request("rtcAvailable").contentEquals(byteArrayOf(1))
    fun directOffer(sdp:ByteArray){require(sdp.size in 1..32_768);request("rtcOffer",sdp)}
    fun directAnswer():ByteArray=request("rtcAnswer").also{require(it.size<=32_769)}
    fun installDirect(value:HostedDirectRange){lane.withLock{if(closed)value.close() else {direct?.close();direct=value}}}
    fun usingDirect():Boolean=direct!=null
    // The renderer and status/ready commands share one ordered sequence.
    // A fair lock stops a continuous range reader from starving the ready ACK
    // and status channel; timeout also bounds blocked callers.
    private val lane=ReentrantLock(true)
    private fun request(action:String,bytes:ByteArray=ByteArray(0)):ByteArray {
        val locked=try{lane.tryLock(20,TimeUnit.SECONDS)}catch(e:InterruptedException){
            Thread.currentThread().interrupt();throw OnionTransportUnavailable()
        }
        if(!locked)throw OnionTransportUnavailable()
        try {
            check(!closed)
            var n=++seq
            val fast=direct.takeIf{action=="range"}
            val response=if(fast!=null) {
                try { fast.exchange(HostedAudioWire.seal(key,room,action,false,n,bytes)) }
                catch(e:OnionTransportUnavailable) {
                    direct=null;fast.close()
                    // A read may have arrived before the channel failed. Never reuse its nonce/sequence.
                    n=++seq;exchange(action,HostedAudioWire.seal(key,room,action,false,n,bytes))
                }
            } else exchange(action,HostedAudioWire.seal(key,room,action,false,n,bytes))
            val opened=HostedAudioWire.open(key,room,action,true,response)
            if(opened.seq!=n) HostedAudioWire.invalid()
            return opened.bytes
        }finally{lane.unlock()}
    }
    fun upload(meta:HostedAudioWire.Metadata,source:File,onProgress:(Int)->Unit={}, checkActive:()->Unit={}):String? {
        require(source.length()==meta.size.toLong())
        request("begin",meta.encode())
        var finished=false
        try {
            source.inputStream().use { input ->
                var sent=0
                while(sent<meta.size) {
                    checkActive()
                    val bytes=ByteArray(minOf(HostedAudioWire.CHUNK,meta.size-sent))
                    java.io.DataInputStream(input).readFully(bytes)
                    request("append",bytes)
                    sent+=bytes.size
                    onProgress((sent.toLong()*100/meta.size).toInt())
                }
            }
            val reply=request("finish")
            finished=true
            return if(reply.isEmpty()) null else HostedAudioWire.readId(reply)
        } finally {
            if(!finished) runCatching { request("cancel") }
        }
    }
    private fun readWithRetry(action:String,bytes:ByteArray,checkActive:()->Unit):ByteArray {
        require(action in setOf("meta","chunk","manifest","range"))
        val attempts=if(action=="range" || action=="manifest")2 else 3
        for(attempt in 0 until attempts) {
            checkActive()
            try { return request(action,bytes) }
            catch(e:OnionTransportUnavailable) {
                if(attempt==attempts-1)throw e
                checkActive()
                Thread.sleep(500L*(attempt+1))
            }
        }
        error("unreachable")
    }
    fun download(id:String,target:File,checkActive:()->Unit={}):HostedAudioWire.Metadata {
        val raw=HostedAudioWire.bytesId(id)
        val meta=HostedAudioWire.Metadata.decode(readWithRetry("meta",raw,checkActive))
        try {
            target.outputStream().use { output ->
                var offset=0
                while(offset<meta.size) {
                    checkActive()
                    val bytes=readWithRetry("chunk",ByteBuffer.allocate(raw.size+4).put(raw).putInt(offset).array(),checkActive)
                    if(bytes.size!=minOf(HostedAudioWire.CHUNK,meta.size-offset)) HostedAudioWire.invalid()
                    output.write(bytes)
                    offset+=bytes.size
                }
            }
            return meta
        } catch(e:Exception){target.delete();throw e}
    }
    fun manifest(id:String,checkActive:()->Unit={}):HostedAudioWire.Manifest =
        HostedAudioWire.Manifest.decode(readWithRetry("manifest",HostedAudioWire.bytesId(id),checkActive))
    fun range(id:String,offset:Int,count:Int,checkActive:()->Unit={}):ByteArray {
        require(offset>=0 && count in 1..HostedAudioWire.RANGE_MAX)
        val raw=HostedAudioWire.bytesId(id)
        val bytes=readWithRetry("range",ByteBuffer.allocate(raw.size+8).put(raw).putInt(offset).putInt(count).array(),checkActive)
        if(bytes.size!=count)HostedAudioWire.invalid()
        return bytes
    }
    fun roomState():HostedAudioWire.RoomState=HostedAudioWire.RoomState.decode(request("roomState"))
    fun permissions():HostedAudioWire.Permissions=HostedAudioWire.Permissions.decode(request("permissions"))
    fun control(command:HostedAudioWire.Control):Boolean=request("control",command.encode()).let{if(it.size!=1 || it[0].toInt() !in 0..1)HostedAudioWire.invalid();it[0].toInt()==1}
    fun uploadStatus(id:String):Int = request("status",HostedAudioWire.bytesId(id)).single().toInt().also { if(it !in 1..3) HostedAudioWire.invalid() }
    fun lineup()=HostedAudioWire.decodeQueue(request("queue"))
    fun ready(id:String){request("ready",HostedAudioWire.bytesId(id))}
    fun leave(){request("leave")}
    override fun close(){lane.withLock{closed=true;direct?.close();direct=null;key.fill(0)}}
}
