package app.wavefold.player.data.listentogether

import java.nio.ByteBuffer
import java.security.GeneralSecurityException

/**
 * Internal one-way host snapshot primitive, not the join or membership protocol.
 * Callers must obtain keys via an authenticated invitation/admission flow, never from the
 * mailbox. Keep receiving keys and the replay tracker together for one epoch; after
 * a restart, use a new recipient key instead of resetting the counter for an old key.
 */
internal object AuthenticatedRoomSnapshots {
    internal enum class Purpose(val label: String) {
        PLAYBACK("wavefold.private.host-snapshot.v1"),
        ADMISSION("wavefold.private.host-admission.v1"),
    }
    private val roomPattern = Regex("[A-Za-z0-9_-]{22}")
    private const val maxFrame = 32 * 1024
    private const val maxSnapshot = 16 * 1024
    // Fixed ML-DSA-65 signature plus the five-byte Tink output prefix.
    private const val signatureSize = 3309 + 5

    fun newHost(): NativeRoomKey = NativeRoomKey.host()

    fun hostPublicKey(host: NativeRoomKey): ByteArray {
        return host.publicKey().also { NativeRoomCrypto.validate(NativeRoomCrypto.HOST, it) }
    }

    fun seal(
        host: NativeRoomKey,
        verifiedRecipientKey: ByteArray,
        room: String,
        epoch: Long,
        sequence: Long,
        snapshot: ByteArray,
        purpose: Purpose = Purpose.PLAYBACK,
    ): ByteArray {
        require(snapshot.size in 1..maxSnapshot) { "Invalid private room snapshot" }
        val binding = bind(room, epoch, sequence, purpose)
        val ciphertext = PrivateRoomCrypto.seal(verifiedRecipientKey, snapshot, binding)
        val signature = host.sign(binding + ciphertext)
        check(signature.size == signatureSize)
        return ByteBuffer.allocate(8 + signature.size + ciphertext.size).apply {
            putLong(sequence)
            put(signature)
            put(ciphertext)
        }.array().also { check(it.size <= maxFrame) }
    }

    internal class Receiver(
        authenticatedHostPublicKey: ByteArray,
        private val recipient: NativeRoomKey,
        private val room: String,
        private val epoch: Long,
        private val purpose: Purpose = Purpose.PLAYBACK,
    ) {
        private val hostKey: ByteArray
        private var lastSequence = 0L

        init {
            bind(room, epoch, 1L, purpose)
            require(authenticatedHostPublicKey.size in 1..4096) { "Invalid authenticated host key" }
            hostKey = authenticatedHostPublicKey.copyOf()
            NativeRoomCrypto.validate(NativeRoomCrypto.HOST, hostKey)
        }

        @Synchronized
        fun open(frame: ByteArray): ByteArray {
            if (frame.size !in (8 + signatureSize + 40)..maxFrame) invalid()
            val sequence = ByteBuffer.wrap(frame, 0, 8).long
            if (sequence <= lastSequence) invalid()
            val binding = bind(room, epoch, sequence, purpose)
            val signature = frame.copyOfRange(8, 8 + signatureSize)
            val ciphertext = frame.copyOfRange(8 + signatureSize, frame.size)
            NativeRoomCrypto.verify(hostKey, signature, binding + ciphertext)
            val snapshot = PrivateRoomCrypto.open(recipient, ciphertext, binding)
            if (snapshot.size !in 1..maxSnapshot) invalid()
            lastSequence = sequence
            return snapshot
        }
    }

    private fun bind(room: String, epoch: Long, sequence: Long, purpose: Purpose): ByteArray {
        val domain = purpose.label.encodeToByteArray()
        require(roomPattern.matches(room) && epoch > 0 && sequence > 0) { "Invalid private room context" }
        return ByteBuffer.allocate(domain.size + 22 + 16).apply {
            put(domain)
            put(room.encodeToByteArray())
            putLong(epoch)
            putLong(sequence)
        }.array()
    }

    private fun invalid(): Nothing = throw GeneralSecurityException("Invalid private room snapshot")
}
