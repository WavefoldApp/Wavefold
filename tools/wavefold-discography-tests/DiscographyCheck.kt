package app.wavefold.player.data

import app.wavefold.player.data.model.Song
import java.util.Locale
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.file.Files
import java.nio.channels.FileChannel
import kotlin.system.measureTimeMillis

private fun song(id:String, artist:String, album:String?, date:String?, track:Int?, disc:Int?=1, albumId:String?=null, albumArtist:String?=null) =
    Song(id,id,artist,null,albumName=album,trackNumber=track,discNumber=disc,localAlbumPageId=albumId,localReleaseDate=date,localAlbumArtist=albumArtist)
private fun be(n:Int)=ByteBuffer.allocate(4).putInt(n).array()
private fun le(n:Int)=ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putInt(n).array()
private fun syn(n:Int)=byteArrayOf((n shr 21).toByte(),(n shr 14 and 127).toByte(),(n shr 7 and 127).toByte(),(n and 127).toByte())
private fun atom(n:String,v:ByteArray)=be(v.size+8)+n.toByteArray(Charsets.ISO_8859_1)+v
private fun frame(k:String,v:ByteArray)=k.toByteArray()+be(v.size)+byteArrayOf(0,0)+v
private fun tags(bytes:ByteArray):ExplicitAudioTags.FileTags {
    val p=Files.createTempFile("discography-tags",".bin")
    try { Files.write(p,bytes);return FileChannel.open(p).use(ExplicitAudioTags::readFileTags) } finally { Files.deleteIfExists(p) }
}
fun main(){
    val pt=Locale.forLanguageTag("pt-BR")
    fun sorted(rows:List<Song>)=rows.sortedByDiscography(pt).map{it.videoId}
    val rows=listOf(song("z","Zebra","Z", "1990",1),
        song("second-disc","Álfa","Later","2020-08-01",1,2,"release2"),
        song("a2","Álfa feat. Beta","Debut",null,2,1,"release1","Álfa"),
        song("a1","Álfa","Debut","2014",1,1,"release1","Álfa"),
        song("july","Álfa","July","2020-07-01",1),
        song("first-disc","Álfa","Later",null,9,1,"release2"),
        song("missing-track","Álfa","Later","2020",null,1,"release2"),
        song("unknown","Álfa","No date",null,1),
        song("single","Beta",null,"2010",1),
        song("b","Beta","Debut","2008",1,1,"beta-debut"))
    check(sorted(rows)==listOf("a1","a2","july","first-disc","second-disc","missing-track","unknown","b","single","z")){sorted(rows)}
    check(sorted(rows.reversed())==sorted(rows))
    // The same title/MediaStore id can identify an EP, a single and an album.
    // Group by their actual release types and dates, not by category ordering.
    fun release(id:String,kind:String,date:String?,track:Int?,artist:String="Álfa")=
        song(id,artist,"Shared title",date,track,1,"coalesced","Álfa").copy(localDeclaredReleaseType=kind)
    val mixed=listOf(
        release("album-2","ALBUM","2024-01-01",2,"Álfa feat. Gamma"),
        release("early-single","SINGLE","2019-07-15",1),
        release("ep-2","EP","2021-04-12",2),
        release("late-single","SINGLE","2025-09-01",1),
        release("album-1","ALBUM","2024-01-01",1),
        release("ep-1","EP","2021-04-12",1),
        release("ep-3","EP",null,3),
        release("single-2","SINGLE","2019",2),
        song("unknown-4","Álfa","Shared title","2021-04-12",4,1,"coalesced","Álfa"),
        song("beta-first","Beta","Same", "1995",1),
    )
    val expected=listOf("early-single","single-2","ep-1","ep-2","ep-3","unknown-4","album-1","album-2","late-single","beta-first")
    check(sorted(mixed)==expected){sorted(mixed)}
    check(sorted(mixed.reversed())==expected){sorted(mixed.reversed())}
    val suffix=listOf(song("s1","Álfa","Song - Single","2018",1),
        song("e1","Álfa","Collection - EP","2019",1),
        song("a10","Álfa","Album","2020",1))
    check(sorted(suffix.reversed())==listOf("s1","e1","a10"))
    // Unknown release type must not be inferred from partial track count.
    val partial=listOf(song("old","Zebra","Incomplete album","2020",9),
        song("first","Zebra","Incomplete album","2020",1))
    check(sorted(partial)==listOf("first","old"))

    check(LocalReleaseDates.normalize("2024-2-29")=="2024-02-29")
    check(LocalReleaseDates.normalize("2023-02-29")==null)
    check(LocalReleaseDates.normalize("2024-01-31T00:00:00Z")=="2024-01-31")
    check(LocalReleaseDates.normalize("2024-13-01")==null)
    check(LocalReleaseDates.normalize("0")==null)
    check(LocalReleaseDates.forRelease(listOf("2020","2020-08-01"))=="2020-08-01")
    val frames=frame("TXXX",byteArrayOf(3)+"EXPLICIT".toByteArray()+byteArrayOf(0)+"1".toByteArray())+
        frame("TPE2",byteArrayOf(3)+"Álfa".toByteArray())+frame("TYER",byteArrayOf(3)+"2001".toByteArray())+
        frame("TDRL",byteArrayOf(3)+"2001-06-18".toByteArray())
    val id3="ID3".toByteArray()+byteArrayOf(3,0,0)+syn(frames.size)+frames
    check(tags(id3).releaseDate=="2001-06-18" && tags(id3).albumArtist=="Álfa")
    val comments=listOf("DATE=2012-08-23","ALBUMARTIST=Beta","RELEASETYPE=EP").map{it.toByteArray()}
    val flacBody=le(0)+le(comments.size)+comments.fold(byteArrayOf()){a,b->a+le(b.size)+b}
    val flac="fLaC".toByteArray()+byteArrayOf(0x84.toByte(),0,0,flacBody.size.toByte())+flacBody
    check(tags(flac).releaseDate=="2012-08-23" && tags(flac).albumArtist=="Beta" && tags(flac).releaseType=="EP"){tags(flac)}
    val mp4=atom("ftyp","M4A ".toByteArray()+be(0))+atom("moov",atom("udta",atom("meta",be(0)+atom("ilst",
        atom("©day",atom("data",be(1)+be(0)+"2023-07-14".toByteArray()))+
        atom("aART",atom("data",be(1)+be(0)+"Gamma".toByteArray()))+
        atom("rtng",atom("data",be(21)+be(0)+byteArrayOf(1)))))))
    check(tags(mp4).releaseDate=="2023-07-14" && tags(mp4).albumArtist=="Gamma") { tags(mp4) }
    val big=(0 until 10_000).map{n->song("id$n","Artist ${n/100}","Album ${n/10}",(2000+(n/10)%25).toString(),n%10+1,1,"r${n/10}")}.shuffled(java.util.Random(12))
    var result:List<Song> = emptyList()
    val elapsed=measureTimeMillis{result=big.sortedByDiscography(pt)}
    check(result.size==10_000 && result.toSet()==big.toSet())
    check(result.chunked(10).all{g->g.map{it.localAlbumPageId}.distinct().size==1&&g.map{it.trackNumber}==(1..10).toList()})
    println("PASS: mixed albums/EPs/singles; release type/date grouping, ambiguous tags, multiple discs, ID3/FLAC/MP4 metadata, 10,000 tracks in ${elapsed}ms")
    val huge=(0 until 100_000).map{n->
        song("large$n","Artist ${n/100}","Release ${n/10}","${1980+(n/10)%45}-03-01",n%10+1,1,"big${n/10}")
            .copy(localDeclaredReleaseType=listOf("ALBUM","EP","SINGLE")[(n/10)%3])
    }.shuffled(java.util.Random(29))
    val elapsedLarge=measureTimeMillis{result=huge.sortedByDiscography(pt)}
    check(result.size==100_000 && result.chunked(10).all{g->g.map{it.localAlbumPageId}.distinct().size==1&&g.map{it.trackNumber}==(1..10).toList()})
    println("PASS: 100,000 mixed release tracks in ${elapsedLarge}ms")
    // One million logical entries with shared immutable media objects; stress
    // grouping/output without pretending the host is an actual 1M-file phone.
    val million=object:AbstractList<Song>(){
        override val size=1_000_000
        override fun get(index:Int):Song=huge[index%huge.size]
    }
    val elapsedMillion=measureTimeMillis{result=million.sortedByDiscography(pt)}
    check(result.size==million.size)
    check(result.chunked(100).all{g->g.map{it.localAlbumPageId}.distinct().size==1&&g.map{it.trackNumber}==(1..10).flatMap{n->List(10){n}}})
    println("PASS: 1,000,000 logical mixed release entries in ${elapsedMillion}ms")

}
