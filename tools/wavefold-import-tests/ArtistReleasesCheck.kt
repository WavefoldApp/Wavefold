package app.wavefold.player.data
import app.wavefold.player.data.model.Song

fun main(){
    fun song(id:String,album:String,date:String?,type:String?=null,track:Int=1)=Song(
        videoId=id,title=id,artist="Artist",thumbnailUrl=null,albumName=album,
        localUri="content://audio/$id",localReleaseDate=date,localReleaseType=type,trackNumber=track)
    val songs=listOf(
        song("a","Zeta","2019-02-04"),
        song("b","Alpha","2023-03-01"),
        song("c","New - Single","2020-08-12"),
        song("d","EP collection","2020-05-05","EP"),
        song("e","Older single","2018-02-11","SINGLE"),
        song("f","Unknown album",null),
        song("g","One imported track of a full album","2017")
    )
    val cards=LocalGroups.artistReleaseCards(LocalGroups.artistPageId("local:all","Artist"),songs)
    check(cards.filter{it.kind==LocalReleaseKind.ALBUM}.map{it.item.title}==
        listOf("Alpha","Zeta","One imported track of a full album","Unknown album"))
    check(cards.filter{it.kind==LocalReleaseKind.SINGLE}.map{it.item.title}==listOf("New - Single","Older single"))
    check(cards.filter{it.kind==LocalReleaseKind.EP}.single().item.title=="EP collection")
    check(cards.first{it.item.title=="Zeta"}.item.subtitle.endsWith("2019"))
    val gnx = listOf(
        Song("g1","squabble up","Kendrick Lamar",null,albumName="GNX",localUri="content://g1",localAlbumPageId="local:group:release:all:123",localAlbumArtist="Kendrick Lamar"),
        Song("g2","tv off","Kendrick Lamar, Lefty Gunplay",null,albumName="GNX",localUri="content://g2",localAlbumPageId="local:group:release:all:123"),
        Song("g3","luther","Kendrick Lamar, SZA",null,albumName="GNX",localUri="content://g3",localAlbumPageId="local:group:release:all:123")
    )
    val guest = LocalGroups.artistReleaseCards(LocalGroups.artistPageId("local:all","Lefty Gunplay"),listOf(gnx[1]),gnx).single()
    check(!guest.owned && guest.item.subtitle=="Kendrick Lamar")
    val guestReleases=listOf(
        song("feat1","Older guest release","2020-01-01","ALBUM").copy(artist="Lead, Guest",localAlbumArtist="Lead"),
        song("feat2","Newer guest release","2022-09-01","SINGLE").copy(artist="Lead, Guest",localAlbumArtist="Lead"),
        song("feat3","Recent guest release","2022-12-01","EP").copy(artist="Lead, Guest",localAlbumArtist="Lead"),
        song("feat4","Undated guest release",null,"ALBUM").copy(artist="Lead, Guest",localAlbumArtist="Lead")
    )
    val appearances=LocalGroups.artistReleaseCards(LocalGroups.artistPageId("local:all","Guest"),guestReleases,guestReleases)
    check(appearances.none{it.owned})
    check(appearances.map{it.item.title}==listOf("Recent guest release","Newer guest release","Older guest release","Undated guest release"))

    check(LocalGroups.artistAlbumCards(LocalGroups.artistPageId("local:all","Lefty Gunplay"),listOf(gnx[1])).isEmpty())
    val primary = LocalGroups.artistReleaseCards(LocalGroups.artistPageId("local:all","Kendrick Lamar"),gnx,gnx).single()
    check(primary.owned && primary.item.subtitle=="Kendrick Lamar")
    check(LocalGroups.albumsOf("local:all",gnx,emptyList()).single().subtitle=="Kendrick Lamar")
    check(LocalAlbumCredit.resolve(gnx.map{it.copy(localAlbumArtist=null)})?.display=="Kendrick Lamar")
    val joint=gnx[1].copy(localAlbumArtist="Kendrick Lamar, Lefty Gunplay",localReleaseType="SINGLE")
    val coowned=LocalGroups.artistReleaseCards(LocalGroups.artistPageId("local:all","Lefty Gunplay"),listOf(joint),listOf(joint)).single()
    check(coowned.owned && coowned.kind==LocalReleaseKind.SINGLE)
    val guestEp=gnx[1].copy(localAlbumArtist="Kendrick Lamar",localReleaseType="EP")
    check(!LocalGroups.artistReleaseCards(LocalGroups.artistPageId("local:all","Lefty Gunplay"),listOf(guestEp)).single().owned)
    for(kind in listOf("ALBUM","EP","SINGLE")) {
        val stale=gnx[0].copy(localReleaseType=kind,isExplicit=null)
        val rated=stale.copy(localReleaseExplicit=true)
        val release=LocalGroups.artistReleaseCards(LocalGroups.artistPageId("local:all","Kendrick Lamar"),listOf(stale),listOf(rated)).single()
        check(release.item.isExplicit==true && release.kind.name==kind)
    }
    val remix=Song("cocoon","Cocoon (Martin Garrix & Space Ducks Remix)", "070 Shake, Martin Garrix, Space Ducks",null,albumName="Cocoon - Single",localUri="content://cocoon",localAlbumArtist="070 Shake, Martin Garrix, Space Ducks")
    check(LocalGroups.artistsOf("local:all",listOf(remix)).map{it.title}.toSet()==setOf("070 Shake","Martin Garrix","Space Ducks"))
    check(LocalGroups.artistDestinations(remix).map{it.name}.toSet()==setOf("070 Shake","Martin Garrix","Space Ducks"))
    val duplicates=listOf(
        gnx[0],gnx[2].copy(artist="Kendrick Lamar & SZA, SZA"),
        gnx[2].copy(videoId="g4",localUri="content://g4",artist="SZA"),
        gnx[1].copy(artist="Kendrick Lamar; Lefty Gunplay, LEFTY  GUNPLAY"),
        gnx[0].copy(videoId="g5",localUri="content://g5",artist="Tyler, The Creator",localAlbumArtist="Tyler, The Creator")
    )
    val grouped=LocalGroups.artistsOf("local:all",duplicates)
    check(grouped.map{it.title}.toSet()==setOf("Kendrick Lamar","SZA","Lefty Gunplay","Tyler, The Creator"))
    val sza=grouped.single{it.title=="SZA"}
    check(sza.songs.size==2 && LocalGroups.songsOf(sza.browseId,duplicates).size==2)
    println("PASS: GNX credited to Kendrick; guests appear separately; true co-primary single and guest EP.")
    println("PASS: actual artist cards sort per release date, separate EPs/singles, and preserve unknown or incomplete albums.")
}
