package app.wavefold.player.data

import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.file.Files
import java.nio.channels.FileChannel
import java.nio.file.StandardOpenOption

private fun be(n:Int)=ByteBuffer.allocate(4).putInt(n).array()
private fun le(n:Int)=ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putInt(n).array()
private fun syn(n:Int)=byteArrayOf((n shr 21).toByte(),(n shr 14 and 127).toByte(),(n shr 7 and 127).toByte(),(n and 127).toByte())
private fun atom(n:String, v:ByteArray)=be(v.size+8)+n.toByteArray(Charsets.ISO_8859_1)+v
private fun id3(key:String, v:String):ByteArray {
 val value=byteArrayOf(3)+key.toByteArray()+byteArrayOf(0)+v.toByteArray()
 val frame="TXXX".toByteArray()+be(value.size)+byteArrayOf(0,0)+value
 return "ID3".toByteArray()+byteArrayOf(3,0,0)+syn(frame.size)+frame
}
private fun flac(key:String,v:String):ByteArray {
 val value=(key+"="+v).toByteArray()
 val body=le(0)+le(1)+le(value.size)+value
 return "fLaC".toByteArray()+byteArrayOf(0x84.toByte(),0,0,body.size.toByte())+body
}
private fun mp4(v:Int):ByteArray {
 val rating=atom("rtng",atom("data",be(21)+be(0)+byteArrayOf(v.toByte())))
 return atom("ftyp","M4A ".toByteArray()+be(0))+atom("mdat",ByteArray(32))+atom("moov",atom("udta",atom("meta",be(0)+atom("ilst",rating))))
}
private fun read(x:ByteArray):Boolean? {
 val p=Files.createTempFile("explicit-metadata-test",".bin")
 try { Files.write(p,x); return FileChannel.open(p, StandardOpenOption.READ).use(ExplicitAudioTags::read) }
 finally { Files.deleteIfExists(p) }
}
fun main(args: Array<String>){
 check(read(id3("ITUNESADVISORY","1"))==true)
 check(read(id3("ITUNESADVISORY","2"))==false)
 check(read(id3("ITUNESADVISORY","0"))==null)
 check(read(id3("EXPLICIT","true"))==true)
 check(read(id3("EXPLICIT","0"))==false)
 check(read(id3("COMMENT","explicit"))==null)
 check(read(flac("ITUNESADVISORY","1"))==true)
 check(read(flac("EXPLICIT","no"))==false)
 check(read(flac("COMMENT","explicit"))==null)
 check(read(mp4(1))==true)
 check(read(mp4(2))==false)
 check(read(mp4(0))==null)
 check(read(ByteArray(64))==null)
 check(read(mp4(1).copyOf(30))==null)
 check(read(id3("EXPLICIT","1").copyOf(14))==null)
 check(read(atom("ftyp","M4A ".toByteArray()+be(0))+atom("mdat",atom("rtng",atom("data",be(21)+be(0)+byteArrayOf(1)))))==null)
 check(read(flac("EXPLICIT_CONTENT","1"))==true)
 check(read(id3("ITUNES_ADVISORY","1"))==true)
 check(read(id3("EXPLICIT","\uFEFFyes"))==true) // UTF-8 BOM in the text value
 val tag=id3("EXPLICIT","true")
 val wavChunk="id3 ".toByteArray()+le(tag.size)+tag+ByteArray(tag.size%2)
 val wavBody="WAVE".toByteArray()+"data".toByteArray()+le(4)+ByteArray(4)+wavChunk
 check(read("RIFF".toByteArray()+le(wavBody.size)+wavBody)==true)
 val ext=be(6)+ByteArray(6)
 val idWithExt="ID3".toByteArray()+byteArrayOf(3,0,0x40)+syn(ext.size+tag.size-10)+ext+tag.copyOfRange(10,tag.size)
 check(read(idWithExt)==true)
 val ratingWide=atom("rtng",atom("data",be(21)+be(0)+be(1)))
 check(read(atom("ftyp","M4A ".toByteArray()+be(0))+atom("moov",atom("udta",atom("meta",be(0)+atom("ilst",ratingWide)))))==true)
 // Two metadata packets in one Ogg page. No audio packets are generated.
 fun ogg(first:ByteArray,second:ByteArray):ByteArray {
   val header=ByteArray(27)
   "OggS".toByteArray().copyInto(header)
   header[5]=2;header[26]=2
   return header+byteArrayOf(first.size.toByte(),second.size.toByte())+first+second
 }
 val comments=flac("EXPLICIT","1").copyOfRange(8,flac("EXPLICIT","1").size)
 check(read(ogg("OpusHead".toByteArray(),"OpusTags".toByteArray()+comments))==true)
 check(read(ogg(byteArrayOf(1)+"vorbis".toByteArray(),byteArrayOf(3)+"vorbis".toByteArray()+comments))==true)
 check(read(ogg("OpusHead".toByteArray(),"OpusTags".toByteArray()+ByteArray(8)))==null)
 fun readTags(bytes:ByteArray):ExplicitAudioTags.FileTags {
   val p=Files.createTempFile("edition-id-tags",".bin")
   try { Files.write(p,bytes);return FileChannel.open(p).use(ExplicitAudioTags::readFileTags) }
   finally { Files.deleteIfExists(p) }
 }
 check(readTags(id3("ITUNES_TRACK_ID","1781270321")).catalogueTrackId==1781270321L)
 check(readTags(id3("ISRC","US-AAA-24-12345")).isrc=="USAAA2412345")
 check(readTags(flac("APPLE_MUSIC_TRACK_ID","1781316884")).catalogueTrackId==1781316884L)
 check(readTags(id3("URL","https://music.apple.com/us/album/gnx/1781270319?i=1781270321")).catalogueTrackId==1781270321L)
 check(ExplicitAudioTags.appleTrackId("https://music.apple.com/us/album/gnx/1781270319")==null)
 check(ExplicitAudioTags.appleTrackId("https://untrusted.example/song/1781270321")==null)
 val contentId=atom("cnID",atom("data",be(21)+be(0)+be(1781270321)))
 check(readTags(atom("ftyp","M4A ".toByteArray()+be(0))+atom("moov",atom("udta",atom("meta",be(0)+atom("ilst",contentId))))).catalogueTrackId==1781270321L)
 println("PASS: 32 synthetic rating and edition-id metadata cases, including Ogg Vorbis/Opus, WAV, extended ID3, wide MP4 integers and unknown tags.")
 if(args.size==1) {
   val rating=FileChannel.open(java.nio.file.Path.of(args[0]),StandardOpenOption.READ).use(ExplicitAudioTags::read)
   check(rating==null)
   println("PASS: supplied sample has no declared advisory; unknown, not clean.")
 }
}
