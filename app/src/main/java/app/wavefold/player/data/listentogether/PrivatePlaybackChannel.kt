package app.wavefold.player.data.listentogether

import java.io.Closeable
import java.io.IOException
import java.util.Base64
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.longOrNull

/** Development channel for one admitted recipient. No invite, UI, or player wiring here. */
internal class PrivatePlaybackChannel(private val mailbox: RoomMailbox) {
    internal class HostRoom(val id: String, val reader: String, internal val writer: String, internal val audioKey:ByteArray?=null)

    fun create(): HostRoom {
        val reply = mailbox.create()
        if (reply.code != 201) unavailable()
        val obj = parse(reply.body)
        if (obj.keys != setOf("room", "reader", "writer")) unavailable()
        val id=string(obj,"room",ROOM)
        val writer=string(obj,"writer",CAPABILITY)
        return HostRoom(id,string(obj,"reader",CAPABILITY),writer,mailbox.audioKey(id,writer))
    }

    fun publish(
        room: HostRoom,
        host: NativeRoomKey,
        verifiedRecipientKey: ByteArray,
        epoch: Long,
        sequence: Long,
        playback: PrivatePlaybackSnapshot,
    ) {
        val frame = AuthenticatedRoomSnapshots.seal(
            host, verifiedRecipientKey, room.id, epoch, sequence, playback.encode(),
        )
        if (mailbox.publish(room.id, room.writer, frame).code != 201) unavailable()
    }

    fun close(room: HostRoom) {
        try { if (mailbox.delete(room.id, room.writer).code != 204) unavailable() }
        finally { room.audioKey?.fill(0) }
    }

    internal class Guest(
        private val mailbox: RoomMailbox,
        private val room: String,
        private val reader: String,
        verifiedHostPublicKey: ByteArray,
        private val recipient: NativeRoomKey,
        epoch: Long,
        audioKey:ByteArray?=null,
    ) : Closeable {
        internal val audio: HostedAudioClient? = if(audioKey!=null && mailbox is OnionMailbox)
            HostedAudioClient(room,audioKey){ action,frame -> mailbox.audioExchange(room,reader,action,frame) }
        else { audioKey?.fill(0);null }
        private val frames = AuthenticatedRoomSnapshots.Receiver(verifiedHostPublicKey, recipient, room, epoch)
        private var cursor = 0L
        private var closed = false

        @Synchronized override fun close() {
            if (!closed) {
                closed = true
                audio?.close()
                recipient.close()
            }
        }

        /** Sequential calls only, on an IO dispatcher. No app state changes on errors. */
        @Synchronized
        fun poll(): PrivatePlaybackSnapshot? {
            check(!closed) { "Private guest closed" }
            val reply = mailbox.read(room, reader, cursor)
            if (reply.code != 200) unavailable()
            val obj = parse(reply.body)
            val events = obj["events"] as? JsonArray ?: unavailable()
            if (obj.size != 1 || events.size > MAX_EVENTS) unavailable()
            if (events.isEmpty()) return null
            // A complete state snapshot: only the newest authenticated value is needed.
            // The mailbox cursor is separate from the signed snapshot's sequence.
            val latest = events.last() as? JsonObject ?: unavailable()
            if (latest.keys != setOf("sequence", "data")) unavailable()
            val event = latest["sequence"] as? JsonPrimitive ?: unavailable()
            val next = event.takeUnless { it.isString }?.longOrNull ?: unavailable()
            if (next <= cursor || next > 999_999_999_999L) unavailable()
            val opaque = string(latest, "data", BASE64)
            val frame = try {
                Base64.getUrlDecoder().decode(opaque)
            } catch (_: IllegalArgumentException) {
                unavailable()
            }
            val state = PrivatePlaybackSnapshot.decode(frames.open(frame))
            cursor = next
            return state
        }
    }

    companion object {
        private const val MAX_EVENTS = 32
        private val ROOM = Regex("[A-Za-z0-9_-]{22}")
        private val CAPABILITY = Regex("[A-Za-z0-9_-]{43}")
        private val BASE64 = Regex("[A-Za-z0-9_-]{54,43691}={0,2}")

        private fun parse(bytes: ByteArray): JsonObject = try {
            Json.parseToJsonElement(bytes.decodeToString()) as? JsonObject ?: unavailable()
        } catch (_: IllegalArgumentException) {
            unavailable() // Parse errors can include server-controlled content.
        }

        private fun string(obj: JsonObject, key: String, form: Regex): String {
            val item = obj[key] as? JsonPrimitive ?: unavailable()
            return item.content.takeIf { item.isString && form.matches(it) } ?: unavailable()
        }

        private fun unavailable(): Nothing = throw IOException("Private room unavailable")
    }
}
