package app.wavefold.player.data

import java.io.File
import java.security.MessageDigest

/** Content-addressed, atomic local artwork cache. Albums share one cover file;
 * an edit that keeps the same picture size still gets a different key. */
internal object EmbeddedCoverCache {
    private val hex = "0123456789abcdef"
    private fun key(bytes: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
        return buildString(digest.size * 2) {
            digest.forEach { b ->
                val n = b.toInt() and 0xff
                append(hex[n ushr 4]); append(hex[n and 0x0f])
            }
        }
    }
    fun store(dir: File, picture: ByteArray?): File? {
        if (picture == null || picture.isEmpty()) return null
        return runCatching {
            check(dir.isDirectory || dir.mkdirs() || dir.isDirectory)
            val file = File(dir, "${key(picture)}.img")
            if (file.isFile && file.length() == picture.size.toLong()) return@runCatching file
            val tmp = File.createTempFile("cover-", ".tmp", dir)
            try {
                tmp.writeBytes(picture)
                check(tmp.renameTo(file) || file.isFile && file.length() == picture.size.toLong())
                file
            } finally {
                tmp.delete()
            }
        }.getOrNull()
    }
}
