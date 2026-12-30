package app.wavefold.player.data

import app.wavefold.player.data.model.Song
import app.wavefold.player.data.model.ArtistRef

fun main(){
    fun song(id:String,artist:String,albumArtist:String?=artist,structured:List<String> = emptyList())=
        Song(id,id,artist,null,artists=structured.map{ArtistRef(it)},albumName=id,
            localUri="content://audio/$id",localAlbumArtist=albumArtist,localReleaseType="SINGLE")

    val joint=song("Lullaby","R3hab, Mike Williams")
    val amp=song("Duet","Artist K & Artist L",structured=listOf("Artist K","Artist L"))
    val proper=song("Band song","Florence & The Machine",structured=listOf("Florence & The Machine"))
    val punctuation=song("Punctuation","Tyler, The Creator")
    val actualComma=song("Comma Name","Alpha, Beta",structured=listOf("Alpha, Beta"))
    val guest=song("Guest","R3hab feat. Guest","R3hab")
    val ambiguous=song("Collab","A & B")
    val a=song("Song A","A")
    val b=song("Song B","B")
    val rows=listOf(joint,amp,proper,punctuation,actualComma,guest,ambiguous,a,b)
    val groups=LocalGroups.artistsOf("local:all",rows)
    check(groups.map{it.title}.toSet()==setOf("R3hab","Mike Williams","Artist K","Artist L","Florence & The Machine",
        "Tyler, The Creator","Alpha, Beta","Guest","A","B")){groups.map{it.title}}
    for(name in listOf("R3hab","Mike Williams")) {
        val id=LocalGroups.artistPageId("local:all",name)
        val songs=LocalGroups.songsOf(id,rows)
        val cards=LocalGroups.artistReleaseCards(id,songs,rows)
        check(cards.first{it.item.title=="Lullaby"}.owned)
    }
    check(!LocalGroups.artistReleaseCards(LocalGroups.artistPageId("local:all","Guest"),listOf(guest),rows).single().owned)
    check(LocalGroups.artistDestinations(joint).map{it.name}==listOf("R3hab","Mike Williams"))
    check(LocalGroups.artistDestinations(amp).map{it.name}==listOf("Artist K","Artist L"))
    check(LocalGroups.artistDestinations(proper).single().name=="Florence & The Machine")
    check(LocalGroups.artistDestinations(ambiguous,setOf("a","b")).map{it.name}==listOf("A","B"))
    val band=LocalAlbumCredit.resolve(listOf(proper))!!
    check(band.owns("Florence & The Machine")&&!band.owns("Florence"))
    val owner=LocalAlbumCredit.resolve(listOf(amp))!!
    check(owner.owns("Artist K")&&owner.owns("Artist L")&&!owner.owns("Artist K & Artist L"))
    check(LocalTrackCredits.displayNames("Song","Tyler, The Creator, Guest",albumArtist="Tyler, The Creator")==listOf("Tyler, The Creator","Guest"))
    check(LocalTrackCredits.displayNames("Track","Simon & Garfunkel",setOf("simon"))==listOf("Simon & Garfunkel"))
    check(!LocalTrackCredits.realCorrection("Artist K & Artist L","Artist K, Artist L"))
    val target=LocalTrackCredits.Target("Track","Alpha & Beta","Release",200)
    val candidate=LocalTrackCredits.Candidate("Track",listOf("Release"),200,listOf("Alpha","Beta"),structured=true)
    check(LocalTrackCredits.structuredCredits(target,listOf(candidate))==listOf("Alpha","Beta"))
    val bandCandidate=candidate.copy(credits=listOf("Alpha & Beta"))
    check(LocalTrackCredits.structuredCredits(target,listOf(candidate,bandCandidate))==null)
    check(LocalTrackCredits.structuredCredits(target,listOf(candidate.copy(structured=false)))==null)
    check(LocalTrackCredits.structuredCredits(target,listOf(candidate.copy(seconds=250)))==null)
    println("PASS: screenshot comma case; independent ampersand collaborators, real bands, real comma artist; local navigation, co-ownership, guests, exact structured matching, no display-only file rewrite")
}
