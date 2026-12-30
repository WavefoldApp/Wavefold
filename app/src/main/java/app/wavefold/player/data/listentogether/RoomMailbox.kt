package app.wavefold.player.data.listentogether

/** The host uses an in-process mailbox; guests use OnionMailbox. */
internal interface RoomMailbox {
    fun create(): OnionMailbox.Reply
    fun read(room: String, reader: String, after: Long): OnionMailbox.Reply
    fun publish(room: String, writer: String, sealedFrame: ByteArray): OnionMailbox.Reply
    fun delete(room: String, writer: String): OnionMailbox.Reply
    fun audioKey(room: String, writer: String): ByteArray? = null
}
