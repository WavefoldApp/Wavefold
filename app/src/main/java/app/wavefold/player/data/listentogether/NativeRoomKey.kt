package app.wavefold.player.data.listentogether

import java.io.Closeable
import java.security.GeneralSecurityException

/**
 * Owns one process-local native Tink key. Only the public encoding is exported.
 * No platform provider fallback. The room/guest owners close it on cancellation.
 */
internal class NativeRoomKey private constructor(private var handle: Long) : Closeable {
    @Synchronized
    private fun <T> useHandle(operation: (Long) -> T): T {
        if (handle == 0L) throw GeneralSecurityException("Private room key closed")
        return operation(handle)
    }

    fun publicKey(): ByteArray = useHandle(NativeRoomCrypto::publicKey)
    fun decrypt(frame: ByteArray, binding: ByteArray): ByteArray =
        useHandle { NativeRoomCrypto.open(it, frame, binding) }
    fun sign(data: ByteArray): ByteArray = useHandle { NativeRoomCrypto.sign(it, data) }

    @Synchronized
    override fun close() {
        if (handle != 0L) {
            NativeRoomCrypto.release(handle)
            handle = 0L
        }
    }

    companion object {
        fun recipient() = NativeRoomKey(NativeRoomCrypto.generate(NativeRoomCrypto.RECIPIENT))
        fun host() = NativeRoomKey(NativeRoomCrypto.generate(NativeRoomCrypto.HOST))
    }
}
