package app.wavefold.player.data

import app.wavefold.player.data.model.Song
import app.wavefold.player.data.model.ArtistRef

fun main() {
    val album=(1..14).map { LocalAdvisoryMatch.identity("Track $it","Artist A","Album 1","3:12")!! }
    val query=LocalAdvisoryMatch.fastQuery("Artist A","Album 1",album)
    check(query.term=="Artist A Album 1" && query.limit==100 && query.attribute==null)
    val catalog=album+(1..14).map { LocalAdvisoryMatch.identity("Track $it","Artist A","Album 2","3:12")!! }
    val artist=LocalAdvisoryMatch.fastQuery("Artist A","Album 1",catalog)
    check(artist.term=="Artist A" && artist.limit==200 && artist.attribute=="artistTerm")
    val candidates=album.mapIndexed { i,id -> LocalAdvisoryMatch.Candidate(id,i%2==0,true) }
    check(album.count { LocalAdvisoryMatch.match(it,candidates)?.track!=null }==14)
    check(LocalAdvisoryMatch.match(album.first(),candidates+LocalAdvisoryMatch.Candidate(album.first(),false,true))?.track==null)
    val rows=(0 until 10000).map { Song("id$it","Track $it","Artist A",null,localUri="content://media/audio/$it") }
    val rated=rows.mapIndexed { i,s -> if (i % 2 == 0) s.copy(isExplicit=true) else s }
    val keys=stableLocalTrackKeys(rows)
    check(stableLocalTrackKeys(rated)==keys)
    val subset=rated.filterNot { it.isExplicit==true }
    check(stableLocalTrackKeys(subset)==keys.filterIndexed { i,_ -> i%2==1 })
    check(stableLocalTrackKeys(listOf(rows[0],rows[0])) .distinct().size==2)
    val joined=releaseArtistSpans("Artist A, Artist B",listOf(ArtistRef("Artist A","local:artist:a"),ArtistRef("Artist B","local:artist:b")),false)
    check(joined.map { it.browseId }==listOf("local:artist:a","local:artist:b"))
    check(releaseArtistSpans("Artist A",listOf(ArtistRef("Artist","wrong")),false).isEmpty())
    check(releaseArtistSpans("Artist Xavier",listOf(ArtistRef("Artist","wrong")),false).isEmpty())
    check(releaseArtistSpans("Artist A",emptyList(),true).single().browseId==null)
    check(releaseArtistSpans("Artist A",listOf(ArtistRef("Artist A","a"),ArtistRef("Artist A","b")),false).isEmpty())
    check(LocalReleaseKind.fromTitle("Abc - Single")==LocalReleaseKind.SINGLE)
    check(LocalReleaseKind.fromTag("ep; soundtrack")==LocalReleaseKind.EP)
    check(LocalReleaseKind.fromTitle("Abc")==null)
    check(LocalReleaseKind.fromCardSubtitle("EP · 2020")==LocalReleaseKind.EP)
    val single=candidates.first().copy(releaseKind="SINGLE")
    check(LocalAdvisoryMatch.match(album.first(),listOf(single))?.releaseKind=="SINGLE")
    println("PASS: one request for 14 tracks, multi-release query, ambiguity guard, stable keys for 10,000 tracks, exact local and online artist links.")
}
