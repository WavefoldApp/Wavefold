package app.wavefold.player

import app.wavefold.player.data.sortedByDiscography
import app.wavefold.player.data.sortedForLibrary
import app.wavefold.player.data.settings.LocalMusicSort
import app.wavefold.player.data.LocalReleaseDates
import app.wavefold.player.data.model.Song
import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.Locale

class DiscographyOrderTest {
    private fun track(id: String, release: String, date: String?, artist: String = "Artist",
                      number: Int = 1, total: Int? = 1, kind: String? = "SINGLE",
                      cached: String? = null, identity: String = release) =
        Song(videoId = id, title = id, artist = artist, thumbnailUrl = null,
            albumName = release, localUri = "content://media/$id",
            localAlbumPageId = identity, localReleaseDate = date, localAlbumArtist = artist,
            localDeclaredReleaseType = kind, localReleaseType = cached, trackNumber = number,
            localReleaseTotalTracks = total, durationText = "3:00")
    private fun order(vararg tracks: Song) = tracks.toList().sortedByDiscography(Locale.US).map { it.videoId }

    @Test fun singlesAndAlbumsAreOrderedByDateEvenWithEquivalentArtistSpellings() {
        val earlier = track("early", "Early", "2025-01-02", "Ártist")
        val later = track("late", "Later", "2025-11-02", "Artist")
        val ep = track("ep", "Middle", "2025-05-01", kind = "EP")
        val differentArtist = track("other", "Other", "2024-01-01", "Zebra")
        assertEquals(listOf("early", "ep", "late", "other"), order(later, differentArtist, ep, earlier))
    }

    @Test fun knownDatesPrecedeUnknownDaysAndMonthsWithinYear() {
        val january = track("jan", "January", "2025-01-31")
        val monthOnly = track("month", "Month", "2025-01")
        val december = track("dec", "December", "2025-12-31")
        val year = track("year", "Year", "2025")
        val unknown = track("unknown", "Unknown", null)
        assertEquals(listOf("jan", "month", "dec", "year", "unknown"), order(year, december, unknown, monthOnly, january))
        assertEquals("2025-01-99", LocalReleaseDates.sortKey("2025-01"))
    }

    @Test fun sameTitleSingleAndAlbumRemainSeparateAndChronological() {
        val single = track("single", "Same", "2024-01-15", identity = "reused")
        val album2 = track("album2", "Same", "2025-01-15", number=2, total=2, kind="ALBUM", identity="reused")
        val album1 = album2.copy(videoId="album1", title="First", trackNumber=1, localUri="content://media/album1")
        val between = track("between", "Between", "2024-06-01")
        assertEquals(listOf("single","between","album1","album2"), order(album2, between, album1, single))
    }

    @Test fun stalePerTrackKindsCannotSplitAnEdition() {
        val first = track("first", "Album", "2025-04-01", number=1, total=4, kind=null, cached="SINGLE")
        val second = track("second", "Album", "2025-04-01", number=2, total=4, kind=null, cached="EP")
        val third = track("third", "Album", "2025-04-01", number=3, total=4, kind=null, cached="ALBUM")
        val fourth = track("fourth", "Album", "2025-04-01", number=4, total=4, kind=null)
        assertEquals(listOf("first","second","third","fourth"), order(third,fourth,second,first))
    }

    @Test fun completeMultiTrackSingleStaysInTrackOrderDespiteAdvanceTrackDate() {
        val second = track("second", "Maxi", "2024-01-01", number=2, total=2)
        val first = track("first", "Maxi", "2024-06-01", number=1, total=2)
        val other = track("other", "Other", "2024-03-01")
        assertEquals(listOf("first","second","other"), order(other,second,first))
    }

    @Test fun sameTitleReissuedSingleUsesEachIndividualDate() {
        val first = track("original", "Same", "2024-01-01")
        val second = track("reissue", "Same", "2025-01-01")
        val other = track("other", "Other", "2024-03-01")
        assertEquals(listOf("original","other","reissue"), order(second,first,other))
    }

    @Test fun artistAlwaysWinsOverTrackAndReleaseTitle() {
        val zebra = track("A title", "A title", "2020", "Zebra")
        val alpha = track("Z title", "Z title", "2025", "Alpha")
        val beta = track("B title", "B title", "2010", "Beta")
        assertEquals(listOf("Z title","B title","A title"), order(zebra,beta,alpha))
        assertEquals(listOf("Z title","B title","A title"),
            listOf(zebra,beta,alpha).sortedForLibrary(LocalMusicSort.DISCOGRAPHY).map { it.videoId })
        assertEquals(listOf("A title","B title","Z title"),
            listOf(zebra,beta,alpha).sortedForLibrary(LocalMusicSort.TITLE_ASC).map { it.videoId })
    }

    @Test fun reusedAlbumIdentityCannotMergeDifferentArtistsWithSameSingleTitle() {
        val zebra = track("zebra", "Same title", "2020", "Zebra", identity="shared")
        val alpha = track("alpha", "Same title", "2025", "Alpha", identity="shared")
        val beta = track("beta", "Other title", "2010", "Beta")
        assertEquals(listOf("alpha","beta","zebra"), order(zebra,beta,alpha))
        assertEquals(listOf("alpha","beta","zebra"), order(alpha,beta,zebra))
        // Missing album artist still uses actual track credit.
        assertEquals(listOf("alpha","beta","zebra"),
            order(zebra.copy(localAlbumArtist=null),beta,alpha.copy(localAlbumArtist=null)))
    }

    @Test fun collaborationUsesPrimaryArtistAndChronologicalReleaseOrder() {
        val early = track("early", "Z release", "2020", "Alpha, Zebra")
        val late = track("late", "A release", "2025", "Alpha")
        val another = track("another", "A", "2010", "Beta")
        assertEquals(listOf("early","late","another"), order(another,late,early))
    }

    @Test fun originalArtistCreditWinsOverEnrichedFeaturingByline() {
        val zebra = track("zebra", "A title", "2020", "Guest, Zebra")
            .copy(localAlbumArtist="<unknown>", localFileArtist="Zebra")
        val beta = track("beta", "Z title", "2020", "Beta")
        assertEquals(listOf("beta","zebra"), order(zebra,beta))
    }

    @Test fun unknownArtistNeverSortsAmongKnownArtistsByTitle() {
        val missing = track("missing", "A title", "1990", "Unknown Artist")
        val zebra = track("zebra", "Z title", "2020", "Zebra")
        assertEquals(listOf("zebra","missing"), order(missing,zebra))
    }

    @Test fun creditedAlbumKeepsGuestTracksTogether() {
        val first=track("first","Album","2020","Alpha",number=1,total=2,kind="ALBUM")
        val guest=first.copy(videoId="guest",title="Guest song",artist="Zebra",trackNumber=2,localAlbumArtist=null)
        val beta=track("beta","Other","2010","Beta")
        assertEquals(listOf("first","guest","beta"),order(guest,beta,first))
    }
}
