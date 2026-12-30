package app.wavefold.player

import app.wavefold.player.data.sources.SourceConfig
import app.wavefold.player.data.sources.SourceKind
import app.wavefold.player.data.sources.SourceRegistry
import org.junit.Assert.assertFalse
import org.junit.Test

class OfflineDownloadModeTest {
    private val youtube = SourceConfig(kind = SourceKind.YOUTUBE, enabled = true)
    private val anotherSource = SourceConfig(kind = SourceKind.JIOSAAVN, enabled = true)

    @Test
    fun retiredYoutubeCannotEnableDownloadsEvenWithLegacyConfiguration() {
        assertFalse(SourceRegistry.youtubeEnabled(emptyList()))
        assertFalse(SourceRegistry.youtubeEnabled(listOf(anotherSource, youtube.copy(enabled = false))))
        assertFalse(SourceRegistry.youtubeEnabled(listOf(anotherSource, youtube)))
        assertFalse(SourceRegistry.youtubeEnabled(listOf(anotherSource)))
    }
}
