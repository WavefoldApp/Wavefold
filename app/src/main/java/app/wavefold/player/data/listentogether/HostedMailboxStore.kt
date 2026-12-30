package app.wavefold.player.data.listentogether

import java.security.SecureRandom
import java.security.MessageDigest
import java.util.Base64
import kotlinx.serialization.json.*

/**
 * Local host mailbox, only opaque encrypted playback frames. Actual host
 * create/write/delete stay local in-process, never HTTP routes. The onion
 * service exposes only authenticated reads and admission rendezvous.
 */
internal class HostedMailboxStore(
    private val now: () -> Long,
    private val capacity: Int = 64, // device resource limit, not protocol membership limit
    internal val audio: HostedAudioStore? = null,
) : RoomMailbox, AutoCloseable {
    private data class Entry(val writer: String, val reader: String, val expiry: Long,
        var idle: Long, var sequence: Long = 0, var last: Long = Long.MIN_VALUE, var frame: ByteArray? = null)
    private val rooms = linkedMapOf<String, Entry>()
    private val expiredGuests = linkedSetOf<String>()
    private val random = SecureRandom()
    private var closed = false
    init { require(capacity > 0) }

    private fun token(n: Int): String = Base64.getUrlEncoder().withoutPadding()
        .encodeToString(ByteArray(n).also(random::nextBytes))
    private fun same(a: String, b: String) = MessageDigest.isEqual(a.encodeToByteArray(), b.encodeToByteArray())
    private fun reply(status: Int, obj: JsonObject = buildJsonObject {}): OnionMailbox.Reply =
        OnionMailbox.Reply(status, if (status == 204) ByteArray(0) else obj.toString().encodeToByteArray())

    private fun prune(time: Long) {
        val expired=rooms.filterValues { time>=minOf(it.expiry,it.idle) }.keys
        expired.forEach {
            rooms.remove(it)
            audio?.unregister(it)
            expiredGuests.add(it)
        }
        // The host drains this frequently; bound it even if its UI is suspended.
        while (expiredGuests.size > capacity) expiredGuests.remove(expiredGuests.first())
    }
    /** Called by the host lifecycle outside the group lock. */
    @Synchronized fun expireGuests():List<String> {
        prune(now())
        return expiredGuests.toList().also { expiredGuests.clear() }
    }

    /** A successful authenticated guest audio operation refreshes its lease. */
    @Synchronized fun markGuestActivity(room:String,reader:String) {
        val time=now()
        prune(time)
        val entry=rooms[room] ?: return
        if(!closed && same(reader,entry.reader))entry.idle=time+GUEST_IDLE_MS
    }

    @Synchronized override fun audioKey(room:String,writer:String):ByteArray? {
        prune(now())
        val entry=rooms[room] ?: return null
        return if(!closed && same(writer,entry.writer)) audio?.key(room) else null
    }
    @Synchronized fun authorizeAudio(room:String,reader:String):Boolean {
        prune(now())
        val entry=rooms[room] ?: return false
        return !closed && same(reader,entry.reader) && audio!=null
    }

    @Synchronized override fun create(): OnionMailbox.Reply {
        val time = now()
        prune(time)
        if (closed || rooms.size >= capacity) return reply(503)
        var id: String
        do { id=token(16) } while (id in rooms)
        val writer=token(32); val reader=token(32)
        audio?.register(id)?.fill(0)
        rooms[id]=Entry(writer,reader,time+3*60*60*1000L,time+INITIAL_GUEST_IDLE_MS)
        return reply(201, buildJsonObject { put("room",id); put("writer",writer); put("reader",reader) })
    }

    @Synchronized override fun publish(room: String, writer: String, sealedFrame: ByteArray): OnionMailbox.Reply {
        val time=now()
        prune(time)
        val entry=rooms[room] ?: return reply(404)
        if (closed || !same(writer,entry.writer)) return reply(404)
        if (sealedFrame.size !in 40..32768 || entry.sequence >= 999_999_999_999L) return reply(400)
        if (entry.last != Long.MIN_VALUE && time-entry.last < 100) return reply(429)
        entry.frame=sealedFrame.copyOf()
        entry.last=time
        entry.sequence++
        return reply(201,buildJsonObject { put("sequence",entry.sequence) })
    }

    @Synchronized override fun read(room: String, reader: String, after: Long): OnionMailbox.Reply {
        val time=now()
        prune(time)
        val entry=rooms[room] ?: return reply(404)
        if (closed || !same(reader,entry.reader)) return reply(404)
        if (after < 0 || after > entry.sequence) return reply(409)
        entry.idle=time+GUEST_IDLE_MS
        val frame=entry.frame
        return reply(200, buildJsonObject {
            putJsonArray("events") {
                if (frame != null && after < entry.sequence) addJsonObject {
                    put("sequence",entry.sequence)
                    put("data",Base64.getUrlEncoder().encodeToString(frame))
                }
            }
        })
    }

    @Synchronized override fun delete(room: String, writer: String): OnionMailbox.Reply {
        prune(now())
        val entry=rooms[room] ?: return reply(404)
        if (closed || !same(writer,entry.writer)) return reply(404)
        rooms.remove(room)
        audio?.unregister(room)
        return reply(204)
    }

    @Synchronized override fun close() { closed=true; rooms.clear();expiredGuests.clear();audio?.close() }

    companion object {
        // A fresh approved recipient may still be receiving its encrypted admission.
        private const val INITIAL_GUEST_IDLE_MS = 240_000L
        // Once connected, only guest reads/accepted audio exchanges refresh the lease.
        // A host publishing indefinitely cannot keep a dead participant in readiness.
        private const val GUEST_IDLE_MS = 120_000L
    }
}
