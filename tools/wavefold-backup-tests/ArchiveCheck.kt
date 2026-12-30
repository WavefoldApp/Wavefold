package app.wavefold.player.data.backup

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.nio.file.Files
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

fun main() {
    val image = "art/offline/cover-4d5f316a-ed42-40a8-8a69-8a85e21a5a22.img"
    val profile = "art/profile/profile-image-12.img"
    fun zip(vararg rows: Pair<String, ByteArray>): ByteArray {
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { stream ->
            for ((name, bytes) in rows) {
                stream.putNextEntry(ZipEntry(name))
                stream.write(bytes)
                stream.closeEntry()
            }
        }
        return out.toByteArray()
    }
    fun extract(bytes: ByteArray, succeed: Boolean) {
        val dir = Files.createTempDirectory("wavefold-test-").toFile()
        try {
            check(runCatching { PortableArchive.extract(bytes.inputStream(), dir) }.isSuccess == succeed)
        } finally { dir.deleteRecursively() }
    }
    val valid = "{}".encodeToByteArray()
    extract(zip(PortableArchive.DATA to valid, image to byteArrayOf(1), profile to byteArrayOf(2)), true)
    extract(zip(image to valid), false)
    extract(zip(PortableArchive.DATA to valid, "../private.xml" to valid), false)
    extract(zip(PortableArchive.DATA to valid, "auth.json" to valid), false)
    extract(zip(PortableArchive.DATA to valid, "art/offline/../../x.img" to valid), false)
    extract(zip(PortableArchive.DATA to valid, image to ByteArray(PortableArchive.MAX_IMAGE.toInt()+1)), false)
    extract(zip(PortableArchive.DATA to byteArrayOf()), false)
    val duplicate = zip(PortableArchive.DATA to valid, "wavefold.jsox" to valid)
    // Rewrite the same-length duplicate name in local and central directory headers.
    val badName = "wavefold.jsox".encodeToByteArray()
    for(i in 0..duplicate.size-badName.size) if (badName.indices.all { duplicate[i+it]==badName[it] }) duplicate[i+badName.size-1]='n'.code.toByte()
    extract(duplicate, false)
    check(PortableArchive.copyLimited(ByteArrayInputStream(byteArrayOf(1,2)),ByteArrayOutputStream(),2)==2L)
    check(runCatching { PortableArchive.copyLimited(ByteArrayInputStream(byteArrayOf(1,2,3)),ByteArrayOutputStream(),2) }.isFailure)
    println("Archive validation: 10 cases passed")
}
