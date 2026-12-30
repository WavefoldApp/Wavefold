package app.wavefold.player.data.listentogether

import java.io.IOException
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Proxy
import java.net.UnknownHostException
import java.util.concurrent.TimeUnit
import java.util.Base64
import kotlinx.serialization.json.*
import okhttp3.CookieJar
import okhttp3.Dns
import okhttp3.HttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Protocol

/**
 * Internal transport for the test mailbox. The endpoint comes from trusted configuration,
 * never from an invite or mailbox response. The caller must encrypt and authenticate frames
 * separately. A trusted local Tor SOCKS listener is required; there is no direct fallback.
 */
/** Redacted transport-only failure. Authentication/protocol failures are not retryable. */
internal class OnionTransportUnavailable : IOException("Private room unavailable")
private class OnionProtocolFailure : IOException("Private room unavailable")

internal class OnionMailbox private constructor(
    private val base: HttpUrl,
    private val client: OkHttpClient,
) : RoomMailbox {
    internal data class Reply(val code: Int, val body: ByteArray) {
        override fun toString() = "OnionMailbox.Reply(code=$code)"
    }

    override fun create(): Reply = execute("POST", room = null, events = false, capability = null, after = null, body = EMPTY)

    override fun read(room: String, reader: String, after: Long): Reply =
        execute("GET", room, true, reader, after, null)

    override fun publish(room: String, writer: String, sealedFrame: ByteArray): Reply {
        require(sealedFrame.size in 40..MAX_FRAME) { "Invalid private room frame" }
        return execute("POST", room, true, writer, null, sealedFrame)
    }

    override fun delete(room: String, writer: String): Reply =
        execute("DELETE", room, false, writer, null, null)

    /** Probe only through this onion-authenticated SOCKS endpoint. */
    fun hostedReady(): Boolean {
        val url=base.newBuilder().addPathSegment("v2").addPathSegment("ready").build()
        val reply=send(Request.Builder().url(url).header("Accept","application/json")
            .header("Accept-Encoding","identity").header("Cache-Control","no-store")
            .header("Connection","close").get().build(), 1024)
        return reply.code==200 && reply.body.decodeToString()=="{}"
    }

    /** Only fixed hosted-admission paths on this authenticated onion service. */
    fun submitHostedRequest(request: ByteArray): Reply {
        require(request.size in 100..5800)
        return hostedAdmission("request", request)
    }

    fun pollHostedApproval(ticket: String): Reply {
        require(CAPABILITY.matches(ticket))
        return hostedAdmission("status", ticket.encodeToByteArray())
    }

    private fun hostedAdmission(action: String, body: ByteArray): Reply {
        require(action == "request" || action == "status")
        val url=base.newBuilder().addPathSegment("v2").addPathSegment("admission").addPathSegment(action).build()
        return send(
            Request.Builder().url(url)
                .header("Accept","application/json").header("Accept-Encoding","identity")
                .header("User-Agent","Wavefold private").header("Cache-Control","no-store")
                .header("Connection","close")
                .post(body.toRequestBody(binary)).build(),
            maxResponse = 52_000,
        )
    }

    fun audioExchange(room:String,reader:String,action:String,frame:ByteArray):ByteArray {
        require(ROOM.matches(room) && CAPABILITY.matches(reader) && action in HostedAudioWire.actions)
        require(frame.size in 36..HostedAudioWire.MAX_FRAME)
        val url=base.newBuilder().addPathSegments("v2/audio").addPathSegment(room).addPathSegment(action).build()
        val rawAudio=action in setOf("range","manifest")
        val reply=send(Request.Builder().url(url)
            .header("Accept",if(rawAudio)"application/octet-stream" else "application/json").header("Accept-Encoding","identity")
            .header("Cache-Control","no-store")
            .header("Authorization","Bearer $reader").post(frame.toRequestBody(binary)).build(),
            maxResponse=if(rawAudio)HostedAudioWire.MAX_FRAME.toLong() else (HostedAudioWire.MAX_FRAME*4/3+256).toLong(),binaryResponse=rawAudio)
        if(reply.code==429) throw OnionTransportUnavailable()
        if(rawAudio) {
            if(reply.code!=200 || reply.body.size !in 36..HostedAudioWire.MAX_FRAME) throw IOException("Private audio unavailable")
            return reply.body
        }
        try {
            if(reply.code!=200) throw IOException()
            val obj=Json.parseToJsonElement(reply.body.decodeToString()) as? JsonObject ?: throw IOException()
            val payload=obj["frame"] as? JsonPrimitive ?: throw IOException()
            if(obj.size!=1 || !payload.isString) throw IOException()
            return Base64.getUrlDecoder().decode(payload.content).also {
                if(it.size !in 36..HostedAudioWire.MAX_FRAME) throw IOException()
            }
        } catch (_:Exception) { throw IOException("Private audio unavailable") }
    }

    private fun execute(
        method: String,
        room: String?,
        events: Boolean,
        capability: String?,
        after: Long?,
        body: ByteArray?,
    ): Reply {
        require(room == null || ROOM.matches(room)) { "Invalid private room ID" }
        require(capability == null || CAPABILITY.matches(capability)) { "Invalid private room capability" }
        require(after == null || after in 0L..999_999_999_999L) { "Invalid private room cursor" }
        val url = base.newBuilder().addPathSegment("v1").addPathSegment("rooms").apply {
            if (room != null) addPathSegment(room)
            if (events) addPathSegment("events")
            if (after != null) addQueryParameter("after", after.toString())
        }.build()
        val request = Request.Builder().url(url)
            .header("Accept", "application/json")
            .header("Accept-Encoding", "identity")
            .header("User-Agent", "Wavefold private")
            .header("Cache-Control", "no-store")
            .apply { if(!events || method!="GET")header("Connection","close") }
            .apply { if (capability != null) header("Authorization", "Bearer $capability") }
            .method(method, body?.toRequestBody(if (body.isEmpty()) null else binary))
            .build()
        return send(request, MAX_RESPONSE)
    }

    private fun send(request: Request, maxResponse: Long,binaryResponse:Boolean=false): Reply {
        try {
            return client.newCall(request).execute().use { response ->
                // Redirects, captive portals and unexpected formats are failures, not retries.
                if (response.code in 300..399) throw OnionProtocolFailure()
                if (response.header("Content-Encoding")?.equals("identity", ignoreCase = true) == false) {
                    throw OnionProtocolFailure()
                }
                if (response.code == 204) return@use Reply(response.code, EMPTY)
                val incoming = response.body
                if (incoming.contentType()?.let { it.type == "application" && it.subtype == if(binaryResponse && response.code==200)"octet-stream" else "json" } != true ||
                    incoming.contentLength() > maxResponse
                ) throw OnionProtocolFailure()
                val source = incoming.source()
                if (source.request(maxResponse + 1)) throw OnionProtocolFailure()
                Reply(response.code, source.readByteArray())
            }
        } catch (failure: OnionProtocolFailure) {
            throw failure
        } catch (_: IOException) {
            // Some network exceptions include URLs; do not retain the source exception.
            throw OnionTransportUnavailable()
        }
    }

    companion object {
        private const val MAX_FRAME = 32 * 1024
        private const val MAX_RESPONSE = 1_420_000L // At most 32 base64 frames and their envelopes.
        private val ONION = Regex("[a-z2-7]{56}\\.onion")
        private val ROOM = Regex("[a-zA-Z0-9_-]{22}")
        private val CAPABILITY = Regex("[a-zA-Z0-9_-]{43}")
        private val binary = "application/octet-stream".toMediaType()
        private val EMPTY = ByteArray(0)

        fun atTrustedEndpoint(hostname: String, torSocksPort: Int): OnionMailbox {
            require(ONION.matches(hostname)) { "A v3 onion hostname is required" }
            require(torSocksPort in 1..65535) { "A local Tor SOCKS port is required" }
            val proxy = Proxy(Proxy.Type.SOCKS, InetSocketAddress(
                InetAddress.getByAddress(byteArrayOf(127, 0, 0, 1)), torSocksPort,
            ))
            val client = OkHttpClient.Builder()
                .proxy(proxy)
                // SOCKS passes the unresolved name to Tor. Any attempt at local DNS fails.
                .dns(Dns { throw UnknownHostException("Direct DNS is disabled for private rooms") })
                .cookieJar(CookieJar.NO_COOKIES)
                .cache(null)
                .protocols(listOf(Protocol.HTTP_1_1))
                .followRedirects(false)
                .followSslRedirects(false)
                .retryOnConnectionFailure(false)
                .connectTimeout(10, TimeUnit.SECONDS)
                .readTimeout(15, TimeUnit.SECONDS)
                .writeTimeout(15, TimeUnit.SECONDS)
                .callTimeout(20, TimeUnit.SECONDS)
                .build()
            // Onion services authenticate the hostname and protect the Tor path; the app
            // still encrypts its messages independently so the mailbox cannot read them.
            return OnionMailbox(HttpUrl.Builder().scheme("http").host(hostname).build(), client)
        }
    }
}
