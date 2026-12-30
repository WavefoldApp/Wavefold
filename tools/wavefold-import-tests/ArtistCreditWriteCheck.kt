package app.wavefold.player.data

import java.nio.ByteBuffer
import java.nio.ByteOrder

private fun be(n:Int)=ByteBuffer.allocate(4).putInt(n).array()
private fun le(n:Int)=ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putInt(n).array()
private fun sync(n:Int)=byteArrayOf((n shr 21).toByte(),(n shr 14 and 127).toByte(),(n shr 7 and 127).toByte(),(n and 127).toByte())
private fun frame(name:String,payload:ByteArray)=name.toByteArray()+be(payload.size)+byteArrayOf(0,0)+payload
private fun atom(name:String,payload:ByteArray)=be(8+payload.size)+name.toByteArray(Charsets.ISO_8859_1)+payload
private fun comment(s:String)=le(s.toByteArray().size)+s.toByteArray()
private fun flacHeader(type:Int,n:Int,last:Boolean)=byteArrayOf((type or if(last) 128 else 0).toByte(),(n shr 16).toByte(),(n shr 8).toByte(),n.toByte())
fun main(){
    val audio=ByteArray(63){(it*17).toByte()} // sentinel bytes, not playable audio
    val other=frame("TALB",byteArrayOf(0)+"Album".toByteArray())
    val track=frame("TPE1",byteArrayOf(0)+"Kendrick Lamar".toByteArray())
    val tag=other+track+ByteArray(128)
    val mp3="ID3".toByteArray()+byteArrayOf(3,0,0)+sync(tag.size)+tag+audio
    fun test(bytes:ByteArray):ByteArray {
        val patch=LocalArtistTagPatch.plan(bytes.size.toLong(),{at,n->if(at>=0&&at+n<=bytes.size)bytes.copyOfRange(at.toInt(),at.toInt()+n)else null},"Kendrick Lamar","Kendrick Lamar, SZA")!!
        check(patch.before.size==patch.after.size)
        val updated=bytes.copyOf();patch.after.copyInto(updated,patch.offset.toInt())
        check(updated.copyOfRange(updated.size-audio.size,updated.size).contentEquals(audio))
        check(bytes.size==updated.size)
        return updated
    }
    check(String(test(mp3),Charsets.ISO_8859_1).contains("TALB"))
    val withoutPadding="ID3".toByteArray()+byteArrayOf(3,0,0)+sync((track+other).size)+track+other+audio
    check(LocalArtistTagPatch.plan(withoutPadding.size.toLong(),{at,n->if(at>=0&&at+n<=withoutPadding.size)withoutPadding.copyOfRange(at.toInt(),at.toInt()+n)else null},"Kendrick Lamar","Kendrick Lamar, SZA")==null)
    val vendor=le(0);val comments=vendor+le(3)+comment("ARTIST=Kendrick Lamar")+comment("ALBUMARTIST=Kendrick Lamar")+comment("LYRICS=KEEP")
    val flac="fLaC".toByteArray()+flacHeader(4,comments.size,false)+comments+flacHeader(1,128,true)+ByteArray(128)+audio
    val changed=test(flac);check(String(changed,Charsets.ISO_8859_1).contains("ARTIST=Kendrick Lamar, SZA"));check(String(changed,Charsets.ISO_8859_1).contains("ALBUMARTIST=Kendrick Lamar"));check(String(changed,Charsets.ISO_8859_1).contains("LYRICS=KEEP"))
    val artist=atom("©ART",atom("data",be(1)+be(0)+"Kendrick Lamar".toByteArray()))
    val albumArtist=atom("aART",atom("data",be(1)+be(0)+"Kendrick Lamar".toByteArray()))
    val mp4=atom("ftyp","M4A ".toByteArray()+be(0))+atom("moov",atom("udta",atom("meta",be(0)+atom("ilst",artist+albumArtist)+atom("free",ByteArray(128)))))+atom("mdat",audio)
    val updatedMp4=test(mp4)
    check(String(updatedMp4,Charsets.ISO_8859_1).contains("Kendrick Lamar, SZA"))
    check(String(updatedMp4,Charsets.ISO_8859_1).contains("aART"))
    val target=LocalTrackCredits.Target("gloria","Kendrick Lamar","GNX",287)
    val exact=LocalTrackCredits.Candidate("gloria",listOf("GNX"),288,listOf("Kendrick Lamar","SZA"))
    check(LocalTrackCredits.match(target,listOf(exact))==listOf("SZA"))
    check(LocalTrackCredits.match(target,listOf(exact.copy(credits=listOf("Kendrick Lamar","Wrong")),exact))==null)
    check(LocalTrackCredits.match(target,listOf(exact.copy(albums=listOf("Other"))))==null)
    check(LocalTrackCredits.match(target,listOf(exact.copy(seconds=314)))==null)
    check(LocalTrackCredits.localByline("tv off (feat. Lefty Gunplay)","Kendrick Lamar")=="Kendrick Lamar, Lefty Gunplay")
    check(LocalTrackCredits.localByline("tv off (feat. Lefty Gunplay)","Kendrick Lamar, Lefty Gunplay")==null)
    check(LocalTrackCredits.catalogueCredits("gloria","Kendrick Lamar & SZA","Kendrick Lamar")==listOf("Kendrick Lamar","SZA"))
    check(LocalTrackCredits.correctedByline("Track","Artist A; Artist B",listOf("Artist B"))==null)
    check(LocalTrackCredits.correctedByline("Track","Artist A, ARTIST A, Artist B")=="Artist A, Artist B")
    check(LocalTrackCredits.correctedByline("Track (feat. Artist B)","Artist A, Artist B")==null)
    check(LocalTrackCredits.correctedByline("Track","AB, A B")==null)
    check(!LocalTrackCredits.realCorrection("Artist A; Artist B","Artist A, Artist B"))
    check(!LocalTrackCredits.realCorrection("Artist A, Artist B","Artist A"))
    check(LocalTrackCredits.realCorrection("Artist A, Artist A, Artist B","Artist A, Artist B"))
    fun patch(bytes:ByteArray,old:String,new:String):ByteArray? {
        val p=LocalArtistTagPatch.plan(bytes.size.toLong(),{at,n->if(at>=0&&at+n<=bytes.size)bytes.copyOfRange(at.toInt(),at.toInt()+n)else null},old,new)?:return null
        check(p.before.size==p.after.size)
        return bytes.copyOf().also { p.after.copyInto(it,p.offset.toInt());check(it.takeLast(audio.size)==audio.toList()) }
    }
    check(patch(mp3,"Kendrick Lamar","Kendrick Lamar")==null)
    val duplication=track+track+other
    val mp3dup="ID3".toByteArray()+byteArrayOf(3,0,0)+sync(duplication.size)+duplication+audio
    val mp3fixed=patch(mp3dup,"Kendrick Lamar, Kendrick Lamar","Kendrick Lamar")!!
    check(String(mp3fixed,Charsets.ISO_8859_1).split("TPE1").size==2)
    check(patch(mp3fixed,"Kendrick Lamar","Kendrick Lamar")==null)
    val repeatComments=vendor+le(5)+comment("ARTIST=Kendrick Lamar")+comment("ARTIST=Kendrick Lamar")+comment("ARTIST=SZA")+comment("ALBUMARTIST=Kendrick Lamar")+comment("LYRICS=KEEP")
    val repeatFlac="fLaC".toByteArray()+flacHeader(4,repeatComments.size,true)+repeatComments+audio
    val fixedFlac=patch(repeatFlac,"Kendrick Lamar, Kendrick Lamar, SZA","Kendrick Lamar, SZA")!!
    check(String(fixedFlac,Charsets.ISO_8859_1).contains("ARTIST=Kendrick Lamar, SZA"))
    check(String(fixedFlac,Charsets.ISO_8859_1).contains("LYRICS=KEEP"))
    val repeatArt=atom("©ART",atom("data",be(1)+be(0)+"Kendrick Lamar, Kendrick Lamar".toByteArray()))
    val repeatMp4=atom("ftyp","M4A ".toByteArray()+be(0))+atom("moov",atom("udta",atom("meta",be(0)+atom("ilst",repeatArt+albumArtist))))+atom("mdat",audio)
    check(patch(repeatMp4,"Kendrick Lamar, Kendrick Lamar","Kendrick Lamar")!=null)
    fun rawDuplicate(bytes:ByteArray):String? {
        val file=java.nio.file.Files.createTempFile("wavefold-credit-fixture",".bin")
        return try {
            java.nio.file.Files.write(file,bytes)
            java.nio.channels.FileChannel.open(file,java.nio.file.StandardOpenOption.READ).use {
                ExplicitAudioTags.readFileTags(it).duplicateArtistByline
            }
        } finally { java.nio.file.Files.deleteIfExists(file) }
    }
    check(rawDuplicate(mp3dup)=="Kendrick Lamar, Kendrick Lamar")
    check(rawDuplicate(mp3fixed)==null)
    check(rawDuplicate(repeatFlac)=="Kendrick Lamar, Kendrick Lamar, SZA")
    check(rawDuplicate(fixedFlac)==null)
    check(rawDuplicate(repeatMp4)=="Kendrick Lamar, Kendrick Lamar")
    check(LocalTrackCredits.displayNames("Track","Kendrick Lamar & SZA, SZA")==listOf("Kendrick Lamar","SZA"))
    check(LocalTrackCredits.displayNames("Track","Kendrick Lamar & SZA",setOf("kendrick lamar","sza"))==listOf("Kendrick Lamar","SZA"))
    check(LocalTrackCredits.displayNames("Track","Kendrick Lamar & SZA",albumArtist="Kendrick Lamar")==listOf("Kendrick Lamar","SZA"))
    check(LocalTrackCredits.displayNames("Track","Simon & Garfunkel",setOf("simon"))==listOf("Simon & Garfunkel"))
    check(LocalTrackCredits.displayNames("Track","Artist A; Artist B, ARTIST  B")==listOf("Artist A","Artist B"))
    check(LocalTrackCredits.displayByline("Track (feat. Artist B)","Artist A & Artist B")=="Artist A, Artist B")
    check(!LocalTrackCredits.realCorrection("Artist A & Artist B","Artist A, Artist B"))
    check(LocalTrackCredits.displayNames("Song","Tyler, The Creator",albumArtist="Tyler, The Creator")==listOf("Tyler, The Creator"))
    check(LocalTrackCredits.displayNames("Song","Tyler, The Creator, Guest",albumArtist="Tyler, The Creator")==listOf("Tyler, The Creator","Guest"))
    check(LocalTrackCredits.displayNames("Song","A, B",setOf("a","b"),albumArtist="A, B")==listOf("A","B"))
    println("PASS: fixed-length MP3/FLAC/M4A artist patches preserve sentinel media, album artist, lyrics, and size; insufficient space and conflicting credits refused.")
}
