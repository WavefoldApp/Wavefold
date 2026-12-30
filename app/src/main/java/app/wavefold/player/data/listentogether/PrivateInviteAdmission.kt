package app.wavefold.player.data.listentogether

import java.io.Closeable
import java.security.GeneralSecurityException
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import java.util.UUID

/**
 * Explicit admission over an authenticated out-of-band exchange (e.g. scanning the actual
 * guest's screen or an already verified encrypted conversation). No public directory, no
 * server lookups and no trust in a key received solely from a mailbox. In-memory only.
 *
 * The compact invitation text fits a QR. The larger admission envelope must be transported
 * separately. The transport/UI that exchanges these messages is NOT yet enabled in the app.
 */
internal object PrivateInviteAdmission {
    private val encoder = Base64.getUrlEncoder().withoutPadding()
    private val decoder = Base64.getUrlDecoder()
    private val random = SecureRandom()
    private val noncePattern = Regex("[A-Za-z0-9_-]{22}")
    private val fingerprintPattern = Regex("[A-Za-z0-9_-]{43}")
    private val capabilityPattern = fingerprintPattern
    private const val expiresMs = 5 * 60 * 1000L

    internal class Invite private constructor(internal val nonce: String, internal val hostFingerprint: String) {
        fun shareText(): String = "wavefold-private.v1.$nonce.$hostFingerprint"
        override fun toString() = "PrivateInvite"
        companion object {
            fun parse(text: String): Invite {
                if (text.length != 20 + 22 + 1 + 43) invalid()
                val parts = text.split('.')
                if (parts.size != 4 || parts[0] != "wavefold-private" || parts[1] != "v1") invalid()
                if (!noncePattern.matches(parts[2]) || !fingerprintPattern.matches(parts[3])) invalid()
                return Invite(parts[2], parts[3])
            }
            fun create(hostKey: ByteArray) = Invite(nonce(), fingerprint(hostKey))
        }
    }

    internal class GuestRequest private constructor(
        internal val invite: Invite,
        internal val requestNonce: String,
        key: ByteArray,
    ) {
        private val public = key.copyOf()
        fun publicKey() = public.copyOf()
        fun fingerprintForApproval() = fingerprint(public)
        fun shareText() = "wavefold-request.v1.${invite.nonce}.${invite.hostFingerprint}.$requestNonce.${encode(public)}"
        override fun toString() = "PrivateGuestRequest"
        companion object {
            fun create(invite: Invite, key: ByteArray) = GuestRequest(invite, nonce(), key)
            fun parse(text: String): GuestRequest {
                if (text.length !in 100..5800) invalid()
                val p = text.split('.')
                if (p.size != 6 || p[0] != "wavefold-request" || p[1] != "v1" || !noncePattern.matches(p[4])) invalid()
                val invite = Invite.parse("wavefold-private.v1.${p[2]}.${p[3]}")
                val key = decode(p[5], 4096)
                PrivateRoomCrypto.validateRecipientKey(key)
                return GuestRequest(invite, p[4], key)
            }
        }
    }

    internal class Approval internal constructor(
        val participant: UUID,
        internal val room: String,
        hostKey: ByteArray,
        frame: ByteArray,
    ) {
        private val host = hostKey.copyOf()
        private val sealed = frame.copyOf()
        fun shareText() = "wavefold-admit.v1.$room.${encode(host)}.${encode(sealed)}"
        override fun toString() = "PrivateApproval"
    }

    internal class Host(private val group: PrivatePlaybackGroup, private val now: () -> Long) : Closeable {
        private val active = mutableMapOf<String, Long>()
        private var closed = false

        @Synchronized fun invite(): Invite {
            check(!closed)
            prune()
            val invite = Invite.create(group.publicHostKey())
            active[invite.nonce] = now() + expiresMs
            return invite
        }

        @Synchronized fun cancel(invite: Invite) { active.remove(invite.nonce) }

        @Synchronized fun approve(
            request: GuestRequest,
            verifiedGuestFingerprint: String, // independently verified with the actual invitee
            channel: PrivatePlaybackChannel,
        ): Approval {
            check(!closed)
            prune()
            if (!active.containsKey(request.invite.nonce)) invalid()
            if (!same(request.invite.hostFingerprint, fingerprint(group.publicHostKey())) ||
                !same(request.fingerprintForApproval(), verifiedGuestFingerprint)) invalid()
            // Consume before creating the mailbox. A failed network allocation requires
            // a fresh invitation, never silent reuse of a previous authorization.
            active.remove(request.invite.nonce)
            val member = group.admit(channel, request.publicKey())
            return try {
                Approval(member.participant, member.mailboxId, group.publicHostKey(),
                    group.sealAdmission(member.participant, request.invite.nonce, request.requestNonce))
            } catch (failure: Exception) {
                group.remove(member.participant)
                throw failure
            }
        }

        private fun prune() {
            val time = now()
            active.entries.removeAll { it.value <= time }
        }
        @Synchronized fun leaveMailbox(room:String)=group.removeMailbox(room)
        @Synchronized override fun close() {
            closed = true
            active.clear()
            group.close()
        }
    }

    internal class Guest(val invite: Invite) {
        private val recipient = PrivateRoomCrypto.newRecipient()
        val request = try { GuestRequest.create(invite, PrivateRoomCrypto.publicKey(recipient)) }
            catch (failure: Throwable) { recipient.close(); throw failure }
        private var used = false

        @Synchronized fun cancel() {
            if (!used) { used = true; recipient.close() }
        }

        @Synchronized fun accept(text: String, trustedMailbox: RoomMailbox): PrivatePlaybackChannel.Guest {
            if (used || text.length !in 100..50000) invalid()
            val p = text.split('.')
            if (p.size != 5 || p[0] != "wavefold-admit" || p[1] != "v1" || !noncePattern.matches(p[2])) invalid()
            val host = decode(p[3], 4096)
            if (!same(fingerprint(host), invite.hostFingerprint)) invalid()
            val frame = decode(p[4], 32 * 1024)
            val binding = AuthenticatedRoomSnapshots.Receiver(host, recipient, p[2], 1L,
                AuthenticatedRoomSnapshots.Purpose.ADMISSION)
            val data = binding.open(frame).decodeToString().split('.')
            if (data.size !in 3..4 || !same(data[0], invite.nonce) ||
                !same(data[1], request.requestNonce) || !capabilityPattern.matches(data[2])) invalid()
            val audioKey=data.getOrNull(3)?.let(HostedAudioWire::decodeKey)
            val admitted = PrivatePlaybackChannel.Guest(trustedMailbox, p[2], data[2], host, recipient, 1L,audioKey)
            used = true // transfer ownership to the admitted guest
            return admitted
        }
    }

    internal fun admissionPayload(invite: String, request: String, reader: String,audioKey:ByteArray?=null): ByteArray {
        require(noncePattern.matches(invite) && noncePattern.matches(request) && capabilityPattern.matches(reader))
        val value="$invite.$request.$reader"
        return (if(audioKey==null)value else "$value."+HostedAudioWire.encodeKey(audioKey)).encodeToByteArray()
    }
    private fun nonce() = encode(ByteArray(16).also(random::nextBytes))
    private fun fingerprint(bytes: ByteArray) = encode(MessageDigest.getInstance("SHA-256").digest(bytes))
    private fun encode(bytes: ByteArray) = encoder.encodeToString(bytes)
    private fun decode(value: String, max: Int): ByteArray = try {
        if (value.length > (max * 4 + 2) / 3) invalid()
        decoder.decode(value).also { if (it.size !in 1..max || encode(it) != value) invalid() }
    } catch (_: IllegalArgumentException) { invalid() }
    private fun same(a: String, b: String): Boolean =
        MessageDigest.isEqual(a.encodeToByteArray(), b.encodeToByteArray())
    private fun invalid(): Nothing = throw GeneralSecurityException("Invalid private invitation")
}
