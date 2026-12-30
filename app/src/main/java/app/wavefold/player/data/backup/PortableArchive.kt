package app.wavefold.player.data.backup

import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.util.zip.ZipInputStream

/** Untrusted archive validation without Android dependencies. Exact path
 * allowlist, no extraction into app storage, bounded compressed payload. */
internal object PortableArchive {
    const val DATA = "wavefold.json"
    const val MAX_DATA = 64L * 1024 * 1024
    const val MAX_IMAGE = 16L * 1024 * 1024
    const val MAX_TOTAL = 256L * 1024 * 1024
    private const val MAX_ENTRIES = 2048
    private val cover = Regex("art/(offline|imported|local-artists)/cover-[a-f0-9-]{36}\\.img")
    private val profile = Regex("art/profile/profile-image-[a-zA-Z0-9_-]{1,100}\\.img")
    fun validImagePath(name: String): Boolean = cover.matches(name) || profile.matches(name)

    fun copyLimited(input: InputStream, output: OutputStream, limit: Long): Long {
        require(limit >= 0)
        val buffer = ByteArray(32 * 1024)
        var size = 0L
        while (true) {
            val received = input.read(buffer)
            if (received < 0) return size
            size += received
            require(size <= limit) { "Backup is too large" }
            output.write(buffer, 0, received)
        }
    }

    fun extract(input: InputStream, directory: File): Map<String, File> {
        val found = linkedMapOf<String, File>()
        var total = 0L
        ZipInputStream(input.buffered()).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                val name = entry.name
                require(!entry.isDirectory && (name == DATA || validImagePath(name))) { "Invalid backup entry" }
                require(name !in found && found.size < MAX_ENTRIES) { "Duplicate or excessive backup entries" }
                val file = File(directory, "entry-${found.size}")
                val limit = minOf(if (name == DATA) MAX_DATA else MAX_IMAGE, MAX_TOTAL - total)
                val size = file.outputStream().buffered().use { copyLimited(zip, it, limit) }
                total += size
                require(size > 0) { "Empty backup entry" }
                zip.closeEntry()
                found[name] = file
            }
        }
        require(DATA in found) { "Backup manifest not found" }
        return found
    }
}
