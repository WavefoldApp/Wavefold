package app.wavefold.player.data.listentogether

import java.io.Closeable
import java.security.GeneralSecurityException
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64

/**
 * Host-owned, bounded in-memory admission. No profile or listening data are
 * submitted before authenticated admission. Tickets are independent random
 * capabilities; only the host may approve using a separately verified guest
 * fingerprint. This is a prototype separate from Android/real Tor wiring.
 */
internal class HostedAdmissionQueue(
    private val host: PrivateInviteAdmission.Host,
    private val now: () -> Long,
) : Closeable {
    private data class Pending(val request: PrivateInviteAdmission.GuestRequest, val expiry: Long)
    private data class Approved(val envelope: String, val expiry: Long)
    internal data class Review(val ticket: String, val fingerprint: String) {
        override fun toString() = "Private guest review"
    }

    private val random = SecureRandom()
    private var current: PrivateInviteAdmission.Invite? = null
    private var expires = 0L
    private var closed = false
    private val pending = linkedMapOf<String, Pending>()
    private val approved = linkedMapOf<String, Approved>()
    private val ticketPattern = Regex("[A-Za-z0-9_-]{43}")

    @Synchronized
    fun createInvite(): PrivateInviteAdmission.Invite {
        check(!closed)
        prune()
        current?.let(host::cancel)
        pending.clear()
        return host.invite().also { current = it; expires = now() + INVITE_MS }
    }

    @Synchronized
    fun cancelInvite() {
        current?.let(host::cancel)
        current = null
        pending.clear()
    }

    @Synchronized
    fun submit(serializedRequest: String): String {
        if (closed) invalid()
        prune()
        val invite = current ?: invalid()
        if (pending.size >= MAX_PENDING) invalid()
        val request = PrivateInviteAdmission.GuestRequest.parse(serializedRequest)
        if (!same(invite.shareText(), request.invite.shareText())) invalid()
        // Replay same request returns no new ticket; a caller that cannot
        // receive its ticket must request another invitation.
        if (pending.values.any { same(it.request.requestNonce, request.requestNonce) }) invalid()
        var ticket: String
        do {
            ticket = Base64.getUrlEncoder().withoutPadding().encodeToString(ByteArray(32).also(random::nextBytes))
        } while (ticket in pending || ticket in approved)
        pending[ticket] = Pending(request, expires)
        return ticket
    }

    @Synchronized
    fun pendingReviews(): List<Review> {
        prune()
        return pending.map { (ticket, value) -> Review(ticket, value.request.fingerprintForApproval()) }
    }

    @Synchronized
    fun reject(ticket: String) { prune(); pending.remove(ticket) }

    @Synchronized
    fun approve(ticket: String, verifiedGuestFingerprint: String, channel: PrivatePlaybackChannel) {
        if (closed) invalid()
        prune()
        val candidate = pending[ticket] ?: invalid()
        if (!same(candidate.request.fingerprintForApproval(), verifiedGuestFingerprint)) invalid()
        if (approved.size >= MAX_PENDING) invalid()
        // Host approves exact key, authenticated admission consumes invitation;
        // do not permit another attempt even if network allocation fails.
        try {
            val approval = host.approve(candidate.request, verifiedGuestFingerprint, channel)
            approved[ticket] = Approved(approval.shareText(), now() + DELIVERY_MS)
        } finally {
            current?.let(host::cancel)
            current = null
            pending.clear()
        }
    }

    @Synchronized
    fun getApproval(ticket: String): String? {
        if (closed || !ticketPattern.matches(ticket)) invalid()
        prune()
        approved[ticket]?.let { return it.envelope }
        if (ticket in pending) return null
        invalid()
    }

    @Synchronized fun leaveMailbox(room:String) { if(!closed)host.leaveMailbox(room) }
    @Synchronized override fun close() {
        if (closed) return
        closed = true
        cancelInvite()
        approved.clear()
        host.close()
    }

    private fun prune() {
        val time = now()
        if (current != null && time >= expires) cancelInvite()
        pending.entries.removeAll { time >= it.value.expiry }
        approved.entries.removeAll { time >= it.value.expiry }
    }

    private fun same(a: String, b: String) = MessageDigest.isEqual(a.encodeToByteArray(), b.encodeToByteArray())
    private fun invalid(): Nothing = throw GeneralSecurityException("Private invitation unavailable")
    companion object {
        private const val INVITE_MS = 300_000L
        private const val DELIVERY_MS = 180_000L // encrypted approval delivery may cross a slow Tor circuit
        private const val MAX_PENDING = 16 // resource bound for unapproved requests, not room membership
    }
}
