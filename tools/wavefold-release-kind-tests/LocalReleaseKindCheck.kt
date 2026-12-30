package app.wavefold.player.data

import app.wavefold.player.data.model.Song
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.channels.FileChannel
import java.nio.file.Files

private fun be(n:Int)=ByteBuffer.allocate(4).putInt(n).array()
private fun le(n:Int)=ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putInt(n).array()
private fun syn(n:Int)=byteArrayOf((n shr 21).toByte(),(n shr 14 and 127).toByte(),(n shr 7 and 127).toByte(),(n and 127).toByte())
private fun atom(n:String,v:ByteArray)=be(v.size+8)+n.toByteArray(Charsets.ISO_8859_1)+v
private fun frame(k:String,v:String)=k.toByteArray()+be(v.toByteArray().size+1)+byteArrayOf(0,0,3)+v.toByteArray()
private fun id3(frames:ByteArray)="ID3".toByteArray()+byteArrayOf(3,0,0)+syn(frames.size)+frames
private fun flac(vararg tags:String):ByteArray {
    val body=le(0)+le(tags.size)+tags.fold(byteArrayOf()){a,t->a+le(t.toByteArray().size)+t.toByteArray()}
    return "fLaC".toByteArray()+byteArrayOf(0x84.toByte(),0,0,body.size.toByte())+body
}
private fun mp4(tags:ByteArray)=atom("ftyp","M4A ".toByteArray()+be(0))+atom("moov",atom("udta",atom("meta",be(0)+atom("ilst",tags))))
private fun parse(bytes:ByteArray):ExplicitAudioTags.FileTags {
    val path=Files.createTempFile("wavefold-release-test",".bin")
    try { Files.write(path,bytes);return FileChannel.open(path).use(ExplicitAudioTags::readFileTags) }
    finally {Files.deleteIfExists(path)}
}
private fun song(title:String, album:String, tags:ExplicitAudioTags.FileTags, artist:String="Nova", id:Long=title.hashCode().toLong(), track:Int=1):Song {
    val kind=LocalReleaseKind.resolve(title,album,tags.releaseType,null,tags.totalTracks,track,1,tags.totalDiscs)
    return Song("$id",title,artist,null,albumName=album,localAlbumArtist="Nova",localReleaseType=kind?.name,
        localAlbumPageId=LocalGroups.mediaStoreAlbumPageId(id),trackNumber=track,discNumber=1)
}
fun main() {
    val mp3=parse(id3(frame("TRCK","1/1")+frame("TPOS","1/1")))
    val f=parse(flac("TRACKNUMBER=1","TRACKTOTAL=1","TOTALDISCS=1"))
    val m=parse(mp4(atom("trkn",atom("data",be(0)+be(0)+byteArrayOf(0,0,0,1,0,1,0,0)))+
        atom("disk",atom("data",be(0)+be(0)+byteArrayOf(0,0,0,1,0,1)))))
    for (tags in listOf(mp3,f,m)) check(tags.totalTracks==1 && tags.totalDiscs==1){tags}
    check(parse(flac("ARTIST=Nova","ARTIST=Lumen")).structuredArtistNames==listOf("Nova","Lumen"))
    check(parse(id3(frame("TPE1","Nova\u0000Lumen"))).structuredArtistNames==listOf("Nova","Lumen"))
    check(parse(flac("ARTIST=Nova & Lumen")).structuredArtistNames.isEmpty())
    val single=song("Signal", " signal ", mp3)
    val ep=song("Intro","Sampler",parse(flac("RELEASETYPE=EP","TRACKTOTAL=4")))
    val album=song("One","One",parse(flac("RELEASETYPE=album","TRACKTOTAL=1")))
    val partial=song("Eponym","Eponym",parse(id3(frame("TRCK","1/12"))))
    val unknown=song("Unknown","Unknown",parse(id3(frame("TRCK","1"))))
    val feature=song("Guest","Guest",f,"Nova feat. Lumen")
    val multidisc=song("Double","Double",parse(flac("TOTALTRACKS=1","TOTALDISCS=2")))
    val mismatch=song("Different song","Different release",m)
    val badtrack=song("Malformed","Malformed",m,track=2)
    val freeform=parse(mp4(atom("----",atom("mean",be(0)+"com.apple.iTunes".toByteArray())+
        atom("name",be(0)+"RELEASETYPE".toByteArray())+atom("data",be(1)+be(0)+"Single".toByteArray()))))
    check(freeform.releaseType=="SINGLE"){freeform}
    val rows=listOf(single,ep,album,partial,unknown,feature,multidisc,mismatch,badtrack)
    val cards=LocalGroups.artistReleaseCards(LocalGroups.artistPageId("local:all","Nova"),rows,rows).associateBy{it.item.title}
    check(cards[" signal "]?.kind==LocalReleaseKind.SINGLE)
    check(cards["Sampler"]?.kind==LocalReleaseKind.EP)
    for (name in listOf("One","Eponym","Unknown","Double","Different release","Malformed")) check(cards[name]?.kind==LocalReleaseKind.ALBUM){cards}
    val guest=LocalGroups.artistReleaseCards(LocalGroups.artistPageId("local:all","Lumen"), listOf(feature),rows)
    check(guest.single().kind==LocalReleaseKind.SINGLE && !guest.single().owned)
    check(LocalReleaseKind.resolve("One","One - Single","ALBUM",null,1,1,1,1)==LocalReleaseKind.ALBUM)
    val target=LocalTrackCredits.Target("Signal","Nova","Signal",210)
    val recording=LocalTrackCredits.Candidate("Signal",listOf("Signal"),210,listOf("Nova"),listOf("Signal" to LocalReleaseKind.SINGLE))
    check(LocalTrackCredits.releaseKind(target,listOf(recording))==LocalReleaseKind.SINGLE)
    check(LocalTrackCredits.releaseKind(target,listOf(recording,recording.copy(releaseKinds=listOf("Signal" to LocalReleaseKind.ALBUM))))==null)
    check(LocalTrackCredits.releaseKind(target,listOf(recording.copy(seconds=200)))==null)
    check(LocalTrackCredits.releaseKind(target,listOf(recording.copy(credits=listOf("Someone Else"))))==null)
    check(LocalTrackCredits.releaseKind(target,listOf(recording.copy(releaseKinds=listOf("Not Signal" to LocalReleaseKind.SINGLE))))==null)
    println("PASS: tag parser, declared types, exact title and total=1, incomplete/multidisc/unknown albums, artist cards and guest appearances")
}
