package app.wavefold.player

import app.wavefold.player.data.discord.WavefoldDiscordPayload
import org.junit.Assert.*
import org.junit.Test

class WavefoldDiscordPayloadTest {
    private fun payload(title: String = "Test track", artist: String = "Test artist", quality: String? = "FLAC",
        speed: Float = 1f, position: Long = 30_000, duration: Long = 180_000, now: Long = 1_800_000_000_000) =
        WavefoldDiscordPayload.from(title, artist, quality, position, duration, speed, now, true, true)

    @Test fun timestampsRespectPlaybackSpeed() {
        val p = payload(speed = 2f)
        assertEquals(1_799_999_985_000L, p.startMillis)
        assertEquals(1_800_000_075_000L, p.endMillis)
        assertEquals("Test track", p.title)
        assertEquals("Test artist", p.artist)
        assertEquals("FLAC", p.quality)
    }

    @Test fun invalidDurationOrSpeedDoesNotInventProgress() {
        for (p in listOf(payload(duration = -1), payload(speed = Float.NaN), payload(speed = 0f), payload(duration = Long.MAX_VALUE))) {
            assertEquals(0L, p.startMillis)
            assertEquals(0L, p.endMillis)
        }
    }

    @Test fun localUrisAndPathsNeverBecomePresenceText() {
        for (s in listOf("content://media/1", "file:///private/track.flac", "/private/track.flac", "C:\\Users\\private.wav")) {
            val p = payload(title = s, artist = s, quality = s)
            assertEquals("Wavefold", p.title)
            assertEquals("Wavefold", p.artist)
            assertEquals("", p.quality)
        }
    }

    @Test fun emojiAndControlCharactersAreHandledWithoutBreakingUnicode() {
        val p = payload(title = "🎶".repeat(200) + "\n")
        assertEquals(120, p.title.codePointCount(0, p.title.length))
        assertTrue(p.title.endsWith("…"))
        assertTrue(p.title.none { it == '\n' })
        assertFalse(Character.isHighSurrogate(p.title[p.title.length - 2]))
        assertTrue(payload(quality = null).quality.isEmpty())
    }
}
