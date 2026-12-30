package app.wavefold.player

import app.wavefold.player.data.*
import app.wavefold.player.data.model.Song
import app.wavefold.player.data.model.ShelfItem
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class AuroraSearchCatalogTest {
    private fun song(id: String, title: String, album: String, kind: String? = null, rawId: String? = null, explicit: Boolean? = null) =
        Song(videoId = id, title = title, artist = "Nuvem", thumbnailUrl = null, albumName = album,
            localUri = "content://media/$id", localAlbumPageId = rawId, localDeclaredReleaseType = kind,
            isExplicit = explicit)

    @Test fun exactTitleIsPromotedWithoutReorderingQueue() = runBlocking {
        val songs = listOf(song("1","Another","Horizonte"),song("2","Horizonte","Another"))
        val found = auroraSearch(songs, emptyList(), "Horizonte", AuroraSearchKind.ALL)
        assertEquals(songs,found.tracks)
        assertEquals("2", found.tracks[checkNotNull(found.bestIndex)].videoId)
    }

    @Test fun completeReleaseAndSharedProviderIdentityMatchLibrary() = runBlocking {
        val raw = LocalGroups.mediaStoreAlbumPageId(123)
        val songs = listOf(
            song("1","First","Horizonte EP","EP",raw),
            song("2","Second","Horizonte EP","EP",raw),
            song("3","Other","Another Single","SINGLE",raw))
        val found = auroraSearch(songs,emptyList(),"Horizonte",AuroraSearchKind.EPS)
        val group = found.groups.single()
        assertEquals(AuroraSearchKind.EPS,group.kind)
        assertEquals(songs.take(2).toSet(),LocalGroups.songsOf(group.item.browseId,songs).toSet())
        assertTrue(auroraSearch(songs,emptyList(),"Horizonte",AuroraSearchKind.SINGLES).groups.isEmpty())
    }

    @Test fun explicitFilteringDoesNotReclassifyIncompleteRelease() = runBlocking {
        val songs = listOf(song("1","First","Horizonte","EP",explicit=true),song("2","Second","Horizonte","EP",explicit=false))
        val filtered = auroraSearch(songs,emptyList(),"Horizonte",AuroraSearchKind.ALL,hideExplicit=true)
        assertEquals(listOf(songs[1]),filtered.tracks)
        assertTrue(filtered.groups.isEmpty())
    }

    @Test fun playlistAndArtistAreSearchableOffline() = runBlocking {
        val songs = listOf(song("1","First","Horizonte"))
        val cards = listOf(ShelfItem("Nuvem Picks","",null,null,"local:offline:test"))
        val found = auroraSearch(songs,cards,"Nuvem",AuroraSearchKind.ALL)
        assertEquals(setOf(AuroraSearchKind.ARTISTS,AuroraSearchKind.PLAYLISTS),found.groups.map { it.kind }.toSet())
        assertEquals("local:offline:test",found.groups.single { it.kind == AuroraSearchKind.PLAYLISTS }.item.browseId)
    }
}
