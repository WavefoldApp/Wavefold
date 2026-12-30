package app.wavefold.player.data.listentogether

import java.io.Closeable
import java.io.IOException
import java.security.GeneralSecurityException
import kotlinx.serialization.json.*

/** Guest owns native recipient key until the host-authenticated admission
 * transfers it to a playback session. No direct/clearnet fallback. */
internal class HostedGuestClient(
    val invitation: HostedPartyInvite,
    torSocksPort: Int,
) : Closeable {
    private val mailbox=OnionMailbox.atTrustedEndpoint(invitation.onionHostname,torSocksPort)
    private val guest=PrivateInviteAdmission.Guest(invitation.invite)
    private var ticket: String?=null
    private var closed=false
    private var admitted=false

    /** A harmless preflight may retry a slow circuit; submission itself is
     * single-use because a lost receipt is ambiguous and must never duplicate admission. */
    fun reachable():Boolean=mailbox.hostedReady()

    /** Show to actual host separately, before it approves. */
    fun fingerprintForApproval(): String=guest.request.fingerprintForApproval()

    @Synchronized
    fun submit() {
        check(!closed && !admitted && ticket==null)
        val reply=mailbox.submitHostedRequest(guest.request.shareText().encodeToByteArray())
        if (reply.code!=201) unavailable()
        val obj=parse(reply.body)
        val value=obj["ticket"] as? JsonPrimitive ?: unavailable()
        if (obj.keys!=setOf("ticket") || !value.isString || !Regex("[A-Za-z0-9_-]{43}").matches(value.content)) unavailable()
        ticket=value.content
    }

    @Synchronized
    fun poll(): PrivatePlaybackChannel.Guest? {
        check(!closed && !admitted)
        val id=ticket ?: unavailable()
        val reply=mailbox.pollHostedApproval(id)
        if (reply.code==429) return null
        if (reply.code==202) {
            if (parse(reply.body).isNotEmpty()) unavailable()
            return null
        }
        if (reply.code!=200) unavailable()
        val obj=parse(reply.body)
        val value=obj["approval"] as? JsonPrimitive ?: unavailable()
        if (obj.keys!=setOf("approval") || !value.isString || value.content.length !in 100..50_000) unavailable()
        // Existing guest.accept verifies exact fingerprint from QR, encrypted
        // admission, both nonces and recipient key before accepting.
        return guest.accept(value.content,mailbox).also { admitted=true; ticket=null }
    }

    @Synchronized override fun close() {
        if (closed) return
        closed=true
        ticket=null
        guest.cancel()
    }
    private fun parse(bytes: ByteArray): JsonObject = try {
        Json.parseToJsonElement(bytes.decodeToString()) as? JsonObject ?: unavailable()
    } catch (_: IllegalArgumentException) { unavailable() }
    private fun unavailable(): Nothing = throw IOException("Private hosted invitation unavailable")
}
