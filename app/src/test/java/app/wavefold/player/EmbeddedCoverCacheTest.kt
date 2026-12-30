package app.wavefold.player

import app.wavefold.player.data.LocalMediaRepository
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files

/** The cover inside a file opened from a file manager, kept where the player can load it (#1352). */
class EmbeddedCoverCacheTest {

    private val dir = Files.createTempDirectory("embedded_art").toFile()
    private val jpeg = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xE0.toByte(), 1, 2, 3)

    @Test
    fun `a picture is written once regardless of source`() {
        val first = LocalMediaRepository.cachedEmbeddedArt(dir, "content://fm/song.mp3", jpeg)!!
        assertTrue(first.startsWith("file://"))
        val file = File(first.removePrefix("file://"))
        assertArrayEquals(jpeg, file.readBytes())
        assertEquals(first, LocalMediaRepository.cachedEmbeddedArt(dir, "content://fm/song.mp3", jpeg))
        assertEquals(first, LocalMediaRepository.cachedEmbeddedArt(dir, "content://fm/other.mp3", jpeg))
        val edited = jpeg.clone().apply { this[5] = 42 }
        val second = LocalMediaRepository.cachedEmbeddedArt(dir, "content://fm/song.mp3", edited)!!
        assertTrue(first != second)
        assertArrayEquals(edited, File(second.removePrefix("file://")).readBytes())
        assertEquals(2, dir.listFiles()!!.size)
    }

    @Test
    fun `a file with no picture has no cover`() {
        assertNull(LocalMediaRepository.cachedEmbeddedArt(dir, "content://fm/song.mp3", null))
        assertNull(LocalMediaRepository.cachedEmbeddedArt(dir, "content://fm/song.mp3", ByteArray(0)))
    }
}
