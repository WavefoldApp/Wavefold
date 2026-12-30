package app.wavefold.player.data
import java.nio.ByteBuffer
import java.nio.ByteOrder
private fun be(n:Int)=ByteBuffer.allocate(4).putInt(n).array()
private fun le(n:Int)=ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putInt(n).array()
private fun sync(n:Int)=byteArrayOf((n shr 21).toByte(),(n shr 14 and 127).toByte(),(n shr 7 and 127).toByte(),(n and 127).toByte())
private fun frame(k:String,v:String)=k.toByteArray()+sync(1+v.toByteArray().size)+byteArrayOf(0,0,3)+v.toByteArray()
private fun open(b:ByteArray)=checkNotNull(LocalMetadataEdit.open(b.size.toLong()){at,n->if(at>=0&&at+n<=b.size)b.copyOfRange(at.toInt(),at.toInt()+n)else null})
private fun apply(b:ByteArray,p:LocalMetadataEdit.Change):ByteArray {
    check(b.copyOfRange(p.offset.toInt(),p.offset.toInt()+p.before.size).contentEquals(p.before))
    return b.copyOfRange(0,p.offset.toInt())+p.after+b.copyOfRange(p.offset.toInt()+p.before.size,b.size)
}
private fun box(k:String,b:ByteArray)=be(b.size+8)+k.toByteArray(Charsets.ISO_8859_1)+b
private fun atom(k:String,v:String)=box(k,box("data",be(1)+be(0)+v.toByteArray()))
private fun block(k:Int,b:ByteArray,last:Boolean)=byteArrayOf((k or if(last)128 else 0).toByte(),(b.size shr 16).toByte(),(b.size shr 8).toByte(),b.size.toByte())+b
fun main(){
    val title=LocalMetadataEdit.Field.TITLE
    val artist=LocalMetadataEdit.Field.ARTIST
    val genre=LocalMetadataEdit.Field.GENRE
    val track=LocalMetadataEdit.Field.TRACK
    val opaque=frame("TXXX","Protected tag - preserved")
    val audio=ByteArray(2048){(it%127+1).toByte()}
    val frames=frame("TIT2","Original")+frame("TPE1","Artist")+opaque
    fun mp3(padding:Int)= "ID3".toByteArray()+byteArrayOf(4,0,0)+sync(frames.size+padding)+frames+ByteArray(padding)+audio
    val mp3=mp3(512);val doc=open(mp3)
    check(doc.snapshot.values[title]=="Original")
    val edit=checkNotNull(doc.plan(mapOf(title to "Canção inédita",artist to "Artista",genre to "Jazz",track to "1/12")))
    check(edit.inPlace)
    val changed=apply(mp3,edit);check(changed.takeLast(audio.size).toByteArray().contentEquals(audio))
    check(open(changed).snapshot.values[title]=="Canção inédita")
    check(open(changed).snapshot.values[track]=="1/12")
    check(changed.toList().windowed(opaque.size).any{it==opaque.toList()})
    check(doc.plan(doc.snapshot.values)==null)
    val tight=mp3(0);val grow=checkNotNull(open(tight).plan(mapOf(title to "Long ".repeat(40))))
    check(!grow.inPlace&&apply(tight,grow).takeLast(audio.size).toByteArray().contentEquals(audio))
    val vendor="test".toByteArray();val comments=listOf("TITLE=Old","ARTIST=A","REPLAYGAIN_TRACK_GAIN=-4 dB","UNRELATED=Keep").map{it.toByteArray()}
    val vorbis=le(vendor.size)+vendor+le(comments.size)+comments.fold(byteArrayOf()){b,c->b+le(c.size)+c}
    val f="fLaC".toByteArray()+block(0,ByteArray(34),false)+block(4,vorbis,false)+block(1,ByteArray(256),true)+audio
    val fp=checkNotNull(open(f).plan(mapOf(title to "Novo",artist to "B",genre to "Rock")))
    check(fp.inPlace);val revised=apply(f,fp)
    check(open(revised).snapshot.values[title]=="Novo")
    check(revised.takeLast(audio.size).toByteArray().contentEquals(audio))
    check(String(revised,Charsets.ISO_8859_1).contains("REPLAYGAIN_TRACK_GAIN=-4 dB"))
    check(String(revised,Charsets.ISO_8859_1).contains("UNRELATED=Keep"))
    val ilst=box("ilst",atom("©nam","Old")+atom("©ART","Artist")+atom("©lyr","Preserve")+box("free",ByteArray(150)))
    val moov=box("moov",box("udta",box("meta",be(0)+ilst+box("free",ByteArray(256)))))
    val m=box("ftyp","M4A ".toByteArray())+moov+box("mdat",audio)
    val me=checkNotNull(open(m).plan(mapOf(title to "New title",track to "4/10")))
    check(me.inPlace)
    val m2=apply(m,me);check(open(m2).snapshot.values[title]=="New title"&&open(m2).snapshot.values[track]=="4/10")
    check(m2.takeLast(audio.size).toByteArray().contentEquals(audio))
    check(String(m2,Charsets.ISO_8859_1).contains("Preserve"))
    val riffTag=mp3(512).dropLast(audio.size).toByteArray()
    val payload="WAVE".toByteArray()+"ID3 ".toByteArray()+le(riffTag.size)+riffTag+ByteArray(riffTag.size%2)+"data".toByteArray()+le(audio.size)+audio
    val w="RIFF".toByteArray()+le(payload.size)+payload
    val we=checkNotNull(open(w).plan(mapOf(title to "Wave")))
    check(we.inPlace);check(open(apply(w,we)).snapshot.values[title]=="Wave")
    check(apply(w,we).takeLast(audio.size).toByteArray().contentEquals(audio))
    val raw=byteArrayOf(0xff.toByte(),0xfb.toByte(),0x90.toByte(),0x64)+audio
    val rawDoc=open(raw);check(rawDoc.snapshot.values.isEmpty()&&rawDoc.snapshot.canExport)
    val rawChange=checkNotNull(rawDoc.plan(mapOf(title to "New tag")))
    val withTag=apply(raw,rawChange);check(!rawChange.inPlace&&withTag.takeLast(raw.size).toByteArray().contentEquals(raw))
    check(open(withTag).snapshot.values[title]=="New tag")
    check(LocalMetadataEdit.open(64){_,n->ByteArray(n)}==null)
    check(open(mp3).snapshot.fingerprint!=open(changed).snapshot.fingerprint)
    // Synthetic legacy MP3 tags with embedded opaque artwork, plus a
    // non-CRC extended header and tag-level unsynchronisation.
    fun f22(id:String,p:ByteArray)=id.toByteArray()+byteArrayOf((p.size shr 16).toByte(),(p.size shr 8).toByte(),p.size.toByte())+p
    fun f23(id:String,p:ByteArray)=id.toByteArray()+be(p.size)+byteArrayOf(0,0)+p
    fun tag(version:Int,flags:Int,body:ByteArray)="ID3".toByteArray()+byteArrayOf(version.toByte(),0,flags.toByte())+sync(body.size)+body+audio
    val pic=byteArrayOf(0,74,80,71,3,0,255.toByte(),224.toByte(),255.toByte(),0,17)
    val legacyPic=f22("PIC",pic)
    val legacy=tag(2,0,f22("TT2",byteArrayOf(0)+"Old".toByteArray())+legacyPic+ByteArray(128))
    val legacyNew=apply(legacy,checkNotNull(open(legacy).plan(mapOf(title to "Novo"))))
    check(open(legacyNew).snapshot.values[title]=="Novo")
    check(legacyNew.toList().windowed(legacyPic.size).any{it==legacyPic.toList()})
    check(legacyNew.takeLast(audio.size).toByteArray().contentEquals(audio))
    val apic=f23("APIC",pic)
    val ext=be(6)+byteArrayOf(0,0)+be(128)
    val body23=ext+f23("TIT2",byteArrayOf(0)+"Old".toByteArray())+apic+ByteArray(128)
    val encoded=java.io.ByteArrayOutputStream()
    body23.indices.forEach { i->val v=body23[i].toInt() and 255;encoded.write(v)
        if(v==255&&(i+1==body23.size||(body23[i+1].toInt() and 255)==0||(body23[i+1].toInt() and 255)>=224))encoded.write(0)}
    val extended=tag(3,0xC0,encoded.toByteArray())
    val extNew=apply(extended,checkNotNull(open(extended).plan(mapOf(title to "Novo"))))
    check(open(extNew).snapshot.values[title]=="Novo")
    check(extNew.toList().windowed(apic.size).any{it==apic.toList()})
    check(extNew.takeLast(audio.size).toByteArray().contentEquals(audio))
    // A CRC-bearing extended header and compression remain safely rejected.
    val crcTag=tag(3,0x40,be(10)+byteArrayOf(0x80.toByte(),0)+be(128)+be(0)+ByteArray(128))
    check(LocalMetadataEdit.open(crcTag.size.toLong()){at,n->crcTag.copyOfRange(at.toInt(),at.toInt()+n)}==null)
    val compressed=tag(2,0x40,ByteArray(128))
    check(LocalMetadataEdit.open(compressed.size.toLong()){at,n->compressed.copyOfRange(at.toInt(),at.toInt()+n)}==null)
    // Batch preview is only metadata planning; titles and track numbers may
    // not be overwritten across an album. Identical tracks need no write,
    // growth-only tracks stay original, and safe tracks retain opaque data.
    val album=LocalMetadataEdit.Field.ALBUM
    val b1=open(mp3)
    check(LocalMetadataEdit.batchDisposition(b1,mapOf(artist to "Artist"))==LocalMetadataEdit.BatchDisposition.UNCHANGED)
    check(LocalMetadataEdit.batchDisposition(b1,mapOf(title to "a"))==LocalMetadataEdit.BatchDisposition.UNSUPPORTED)
    check(LocalMetadataEdit.batchDisposition(b1,mapOf(track to "4"))==LocalMetadataEdit.BatchDisposition.UNSUPPORTED)
    check(LocalMetadataEdit.batchDisposition(open(tight),mapOf(album to "long ".repeat(100)))==LocalMetadataEdit.BatchDisposition.COPY_REQUIRED)
    val selected=mapOf(album to "Unified album",artist to "Unified artist")
    check(LocalMetadataEdit.batchDisposition(b1,selected)==LocalMetadataEdit.BatchDisposition.CHANGE)
    val afterBatch=apply(mp3,checkNotNull(b1.plan(selected)))
    check(open(afterBatch).snapshot.values[album]=="Unified album")
    check(open(afterBatch).snapshot.values[title]=="Original")
    check(afterBatch.toList().windowed(opaque.size).any{it==opaque.toList()})
    check(afterBatch.takeLast(audio.size).toByteArray().contentEquals(audio))
    check(LocalMetadataEdit.batchDisposition(open(afterBatch),selected)==LocalMetadataEdit.BatchDisposition.UNCHANGED)
    println("Batch preview: selected album fields only, unchanged/copy refusal, opaque metadata/audio preserved")
    println("Legacy ID3v2.2, v2.3 extended/unsync and artwork preservation passed")
    println("MP3, FLAC, MP4, WAV: field read/write, Unicode, unknown tags and byte-identical audio, growth copy, malformed rejection passed")
}
