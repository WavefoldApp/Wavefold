package app.wavefold.player

import app.wavefold.player.data.LocalReleaseKind
import app.wavefold.player.data.LocalReleaseKind.*
import app.wavefold.player.data.model.Song
import org.junit.Assert.*
import org.junit.Test

class LocalReleaseClassificationTest {
    private fun edition(total: Int?, durations: List<String>, declared: String? = null,
                        previous: String? = null, title: String = "Release", catalogue: String? = null) =
        durations.mapIndexed { index, duration ->
            Song(videoId = "$index", title = "Track $index", artist = "Artist", thumbnailUrl = null,
                albumName = title, localUri = "content://media/$index",
                localDeclaredReleaseType = declared, localCatalogueReleaseType = catalogue,
                localReleaseTotalTracks = total, localReleaseType = previous, trackNumber = index+1,
                durationText = duration)
        }

    @Test fun tagsAndTitleWinOverGuesses() {
        assertEquals(EP, LocalReleaseKind.classifyRelease(edition(1, listOf("3:00"), declared = "EP", previous = "ALBUM")))
        assertEquals(ALBUM, LocalReleaseKind.classifyRelease(edition(1, listOf("3:00"), declared = "ALBUM", previous = "SINGLE")))
        assertEquals(SINGLE, LocalReleaseKind.classifyRelease(edition(4, List(4){"3:00"}, declared = "SINGLE")))
        assertEquals(EP, LocalReleaseKind.classifyRelease(edition(null, listOf("3:00"), title = "Sampler – EP")))
        assertEquals(SINGLE, LocalReleaseKind.fromTitle("Track (Single)"))
        assertEquals(EP, LocalReleaseKind.fromTag("EP; Soundtrack"))
        assertEquals(EP, LocalReleaseKind.fromTag("EP; Compilation"))
        assertNull(LocalReleaseKind.fromTag("Album; Single"))
    }

    @Test fun completeEditionUsesTotalAndDurationNotImportedCount() {
        assertEquals(SINGLE, LocalReleaseKind.classifyRelease(edition(2, listOf("3:05","4:01"), previous = "ALBUM")))
        assertEquals(EP, LocalReleaseKind.classifyRelease(edition(4, List(4){"4:00"}, previous = "SINGLE")))
        assertEquals(EP, LocalReleaseKind.classifyRelease(edition(1, listOf("15:00"), previous = "SINGLE")))
        assertEquals(ALBUM, LocalReleaseKind.classifyRelease(edition(4, List(4){"9:00"}, previous = "EP")))
        assertEquals(ALBUM, LocalReleaseKind.classifyRelease(edition(1, listOf("45:00"), previous = "SINGLE")))
        assertEquals(ALBUM, LocalReleaseKind.classifyRelease(edition(12, listOf("3:00","4:00"), previous = "SINGLE")))
        assertEquals(ALBUM, LocalReleaseKind.classifyRelease(edition(null, listOf("3:00"))))
        assertEquals(ALBUM, LocalReleaseKind.classifyRelease(edition(4, listOf("3:00"))))
    }

    @Test fun exactCatalogueWinsOverFallbackButNotDeclaredTag() {
        assertEquals(EP, LocalReleaseKind.classifyRelease(edition(2,listOf("3:00","4:00"), catalogue="EP")))
        assertEquals(ALBUM, LocalReleaseKind.classifyRelease(edition(1,listOf("3:00"), catalogue="ALBUM")))
        assertEquals(SINGLE, LocalReleaseKind.classifyRelease(edition(4,List(4){"4:00"}, catalogue="ALBUM", declared="SINGLE")))
    }

    @Test fun sevenTrackShortEpUsesEditionEvidenceNotConventionalCount() {
        val tracks = edition(7, List(7) { "2:45" }, catalogue = "EP", previous = "ALBUM")
        assertEquals(EP, LocalReleaseKind.classifyRelease(tracks))
        assertEquals(EP, LocalReleaseKind.classifyRelease(tracks.reversed()))
        assertEquals(EP, LocalReleaseKind.classifyRelease(tracks.map { it.copy(localDeclaredReleaseType = "EP") }))
    }

    @Test fun multidiscAndInvalidPositionsAreHandled() {
        assertEquals(ALBUM, LocalReleaseKind.classifyRelease(edition(1,listOf("2:00")).map{it.copy(localReleaseTotalDiscs=2)}))
        assertEquals(ALBUM, LocalReleaseKind.classifyRelease(edition(3,List(3){"2:00"}).map{it.copy(trackNumber=1)}))
        assertNull(LocalReleaseKind.durationSeconds("3:60"))
        assertEquals(3605, LocalReleaseKind.durationSeconds("1:00:05"))
        assertEquals(EP, LocalReleaseKind.fromTrackCount("Solo", "Other",1,1,1,1,"15:00"))
    }

    @Test fun duplicateRowsDoNotChangeEditionCategory() {
        val entries = edition(3, List(3){"2:00"})
        assertEquals(SINGLE, LocalReleaseKind.classifyRelease(entries + entries.map{it.copy(videoId="duplicate-${it.videoId}")}))
    }
}
