package app.wavefold.player.data.listentogether

import java.security.GeneralSecurityException

/**
 * Recipient encryption using bundled Tink X-Wing HPKE. The caller authenticates
 * recipient, sender, membership epoch and replay protection. No platform fallback
 * or trust in keys learned only from the relay.
 */
internal object PrivateRoomCrypto {
    private const val MAX_PUBKEY = 4096
    private const val MAX_PAYLOAD = 28 * 1024
    private const val MAX_FRAME = 32 * 1024

    fun newRecipient(): NativeRoomKey = NativeRoomKey.recipient()

    fun publicKey(recipient: NativeRoomKey): ByteArray =
        recipient.publicKey().also(::validateRecipientKey)

    fun seal(verifiedRecipientKey: ByteArray, plaintext: ByteArray, binding: ByteArray): ByteArray {
        require(verifiedRecipientKey.size in 1..MAX_PUBKEY)
        require(plaintext.size in 1..MAX_PAYLOAD && binding.size in 16..256)
        return NativeRoomCrypto.seal(verifiedRecipientKey, plaintext, binding)
            .also { check(it.size <= MAX_FRAME) }
    }

    fun open(recipient: NativeRoomKey, ciphertext: ByteArray, binding: ByteArray): ByteArray {
        require(ciphertext.size in 40..MAX_FRAME && binding.size in 16..256)
        return recipient.decrypt(ciphertext, binding)
            .also { if (it.size !in 1..MAX_PAYLOAD) throw GeneralSecurityException("Invalid room message") }
    }

    fun validateRecipientKey(verifiedRecipientKey: ByteArray) {
        require(verifiedRecipientKey.size in 1..MAX_PUBKEY)
        NativeRoomCrypto.validate(NativeRoomCrypto.RECIPIENT, verifiedRecipientKey)
    }
}
