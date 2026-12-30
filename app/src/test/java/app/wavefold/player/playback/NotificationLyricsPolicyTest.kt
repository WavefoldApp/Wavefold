package app.wavefold.player.playback

import org.junit.Assert.assertEquals
import org.junit.Test

class NotificationLyricsPolicyTest {
    @Test fun tickerOnlyRunsWhenItCanActuallyUpdateTimedLyrics() {
        for (enabled in listOf(false,true))
            for (playing in listOf(false,true))
                for (car in listOf(false,true))
                    for (timed in listOf(false,true))
                        assertEquals(enabled && playing && !car && timed,
                            notificationLyricsTickNeeded(enabled,playing,car,timed))
    }
}
