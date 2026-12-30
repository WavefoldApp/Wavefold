package app.wavefold.player.data

import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Metadata-only, fixed-length patches. No audio is copied, shifted or decoded.
 * Only recognized, well-formed tags with sufficient existing padding can be
 * written. Unsupported containers/flags or conflicting existing credits fall
 * back to the local catalogue. The caller journals original bytes.
 */
internal object LocalArtistTagPatch {
    data class Patch(val offset:Long,val before:ByteArray,val after:ByteArray)
    private const val MAX=4*1024*1024
    private fun ByteArray.ascii(at:Int,n:Int)=String(this,at,n,Charsets.ISO_8859_1)
    private fun ByteArray.u(i:Int)=this[i].toInt() and 255
    private fun ByteArray.be(i:Int)=ByteBuffer.wrap(this,i,4).int
    private fun ByteArray.le(i:Int)=ByteBuffer.wrap(this,i,4).order(ByteOrder.LITTLE_ENDIAN).int
    private fun be(n:Int)=ByteBuffer.allocate(4).putInt(n).array()
    private fun le(n:Int)=ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putInt(n).array()
    private fun sync(b:ByteArray,at:Int):Int? = if((at until at+4).any{b.u(it)>127})null else (at until at+4).fold(0){n,i->(n shl 7) or b.u(i)}
    private fun sync(n:Int)=byteArrayOf((n shr 21).toByte(),(n shr 14 and 127).toByte(),(n shr 7 and 127).toByte(),(n and 127).toByte())
    private fun header(type:Int,size:Int,last:Boolean)=byteArrayOf((type or if(last)128 else 0).toByte(),(size shr 16).toByte(),(size shr 8).toByte(),size.toByte())
    private fun validOriginal(actual:String,expected:String)=actual.trim().equals(expected.trim(),true)
    private fun text(bytes:ByteArray):String? {
        if(bytes.isEmpty())return null
        val charset=when(bytes.u(0)){0->Charsets.ISO_8859_1;1->Charsets.UTF_16;2->Charsets.UTF_16BE;3->Charsets.UTF_8;else->return null}
        return String(bytes,1,bytes.size-1,charset).trimEnd('\u0000')
    }

    fun plan(size:Long,read:(Long,Int)->ByteArray?,expected:String,updated:String):Patch?=runCatching {
        if(!LocalTrackCredits.realCorrection(expected,updated)||updated.length>1024)return@runCatching null
        val h=read(0,10)?:return@runCatching null
        when {
            h.ascii(0,3)=="ID3"->mp3(size,read,h,expected,updated)
            h.ascii(0,4)=="fLaC"->flac(size,read,expected,updated)
            h.ascii(4,4)=="ftyp"->mp4(size,read,expected,updated)
            else->null
        }
    }.getOrNull()

    private fun mp3(size:Long,read:(Long,Int)->ByteArray?,h:ByteArray,expected:String,updated:String):Patch? {
        val version=h.u(3)
        if(version !in 3..4||h.u(5)!=0)return null
        val n=sync(h,6)?:return null
        if(n !in 10..MAX||10L+n>size)return null
        val old=read(10,n)?:return null
        val out=java.io.ByteArrayOutputStream(n)
        var pos=0
        val artists=ArrayList<String>()
                while(pos+10<=old.size){
            if(old[pos]==0.toByte())break
            val id=old.ascii(pos,4)
            if(!id.all { it in 'A'..'Z'||it in '0'..'9' })return null
            val length=if(version==4)sync(old,pos+4)?:return null else old.be(pos+4)
            if(length<=0||length>old.size-pos-10)return null
            if(id=="TPE1"){
                if(old.u(pos+8)!=0||old.u(pos+9)!=0)return null
                val payload=old.copyOfRange(pos+10,pos+10+length)
                val actual=text(payload)?:return null
                if(artists.isEmpty()){
                    val encoding=payload.u(0)
                    val latin=updated.toByteArray(Charsets.ISO_8859_1)
                    val newPayload=if(encoding==0 && String(latin,Charsets.ISO_8859_1)==updated)
                        byteArrayOf(0)+latin
                    else if(version==3) byteArrayOf(1)+updated.toByteArray(Charsets.UTF_16)
                    else byteArrayOf(3)+updated.toByteArray(Charsets.UTF_8)
                    out.write("TPE1".toByteArray());out.write(if(version==4)sync(newPayload.size)else be(newPayload.size))
                    out.write(byteArrayOf(0,0));out.write(newPayload)
                }
                artists.add(actual)
            }else out.write(old,pos,10+length)
            pos+=10+length
        }
        if(artists.isEmpty()||!validOriginal(artists.joinToString(", "),expected)||
            (artists.size>1 && LocalTrackCredits.duplicateByline(artists.joinToString(", "))==null)||
            old.copyOfRange(pos,old.size).any{it!=0.toByte()}||out.size()>n)return null
        return Patch(10,old,out.toByteArray().copyOf(n))
    }

    private fun flac(size:Long,read:(Long,Int)->ByteArray?,expected:String,updated:String):Patch? {
        var pos=4L
        repeat(128){
            val h=read(pos,4)?:return null
            val type=h.u(0) and 127;val last=h.u(0) and 128 !=0
            val n=(h.u(1) shl 16) or(h.u(2) shl 8) or h.u(3)
            if(pos+4+n>size)return null
            if(type==4 && n in 8..MAX) {
                val body=read(pos+4,n)?:return null
                val vendor=body.le(0)
                if(vendor<0||vendor>n-8)return null
                var at=4+vendor; val count=body.le(at);at+=4
                if(count !in 0..4096)return null
                val fields=ArrayList<ByteArray>();val artists=ArrayList<String>()
                repeat(count){
                    if(at+4>body.size)return null
                    val len=body.le(at);at+=4
                    if(len<0||len>body.size-at)return null
                    val field=body.copyOfRange(at,at+len);at+=len
                    val str=String(field,Charsets.UTF_8)
                    if(str.substringBefore('=').equals("ARTIST",true)){
                        if(artists.isEmpty())fields.add((str.substringBefore('=')+"="+updated).toByteArray(Charsets.UTF_8))
                        artists.add(str.substringAfter('=',""))
                    }else fields.add(field)
                }
                if(artists.isEmpty()||at!=body.size||!validOriginal(artists.joinToString(", "),expected)||
                    (artists.size>1 && LocalTrackCredits.duplicateByline(artists.joinToString(", "))==null))return null
                val output=java.io.ByteArrayOutputStream()
                output.write(body,0,4+vendor);output.write(le(fields.size))
                for(field in fields){output.write(le(field.size));output.write(field)}
                val replacement=output.toByteArray()
                if(replacement.size==n)return Patch(pos+4,body,replacement)
                // A smaller tag can reclaim its own space as a new padding
                // block even if there was no reserved padding before.
                if(n-replacement.size>=4){
                    val remaining=n-replacement.size-4
                    return Patch(pos,h+body,header(4,replacement.size,false)+replacement+
                        header(1,remaining,last)+ByteArray(remaining))
                }
                if(last)return null
                val pad=read(pos+4+n,4)?:return null
                if(pad.u(0) and 127 !=1)return null
                val p=(pad.u(1) shl 16) or (pad.u(2) shl 8) or pad.u(3)
                val capacity=n+p
                if(capacity>MAX || replacement.size>capacity || pos+8+capacity>size)return null
                val before=read(pos,8+capacity)?:return null
                val remaining=capacity-replacement.size
                val after=header(4,replacement.size,false)+replacement+header(1,remaining,pad.u(0) and 128!=0)+ByteArray(remaining)
                return Patch(pos,before,after)
            }
            if(last)return null
            pos+=4+n
        }
        return null
    }
    private data class Box(val pos:Int,val length:Int,val kind:String){val end get()=pos+length}
    private fun boxes(bytes:ByteArray,start:Int,end:Int):List<Box>? {
        var i=start;val boxes=ArrayList<Box>()
        while(i<end){
            if(i+8>end)return null
            val n=bytes.be(i);if(n<8||n>end-i)return null // extended sizes intentionally unsupported
            boxes.add(Box(i,n,bytes.ascii(i+4,4)));i+=n
        }
        return boxes
    }
    private fun box(kind:String,payload:ByteArray)=be(payload.size+8)+kind.toByteArray(Charsets.ISO_8859_1)+payload

    /** M4A/MP4: replace ©ART in an iTunes ilst only when same-length metadata
     * or immediately following free padding is available. No stco changes. */
    private fun mp4(size:Long,read:(Long,Int)->ByteArray?,expected:String,updated:String):Patch? {
        var at=0L
        repeat(128) {
            val h=read(at,8)?:return null;val len=h.be(0);val kind=h.ascii(4,4)
            if(len<8||at+len>size)return null
            if(kind=="moov"&&len<=MAX){
                val old=read(at,len)?:return null
                val udta=boxes(old,8,old.size)?.singleOrNull{it.kind=="udta"}?:return null
                val meta=boxes(old,udta.pos+8,udta.end)?.singleOrNull{it.kind=="meta"}?:return null
                val children=boxes(old,meta.pos+12,meta.end)?:return null
                val ilst=children.singleOrNull{it.kind=="ilst"}?:return null
                val items=boxes(old,ilst.pos+8,ilst.end)?:return null
                val artist=items.singleOrNull{it.kind=="©ART"}?:return null
                val data=boxes(old,artist.pos+8,artist.end)?.singleOrNull{it.kind=="data"}?:return null
                if(data.length<16||data.end!=artist.end||data.pos!=artist.pos+8||old.be(data.pos+8)!=1)return null
                val actual=String(old,data.pos+16,data.end-data.pos-16,Charsets.UTF_8).trimEnd('\u0000')
                if(!validOriginal(actual,expected))return null
                val replacement=box("©ART",box("data",old.copyOfRange(data.pos+8,data.pos+16)+updated.toByteArray(Charsets.UTF_8)))
                val delta=replacement.size-artist.length
                if(delta==0)return Patch(at+artist.pos,old.copyOfRange(artist.pos,artist.end),replacement)
                // If deduplication frees enough bytes, reuse them as an
                // in-list free atom without moving any sibling or media offset.
                if(delta<=-8)return Patch(at+artist.pos,old.copyOfRange(artist.pos,artist.end),
                    replacement+box("free",ByteArray(-delta-8)))
                // First use padding immediately after the ART item.
                val neighbour=items.getOrNull(items.indexOf(artist)+1)
                if(neighbour?.kind=="free"&&neighbour.length-delta>=8){
                    val before=old.copyOfRange(artist.pos,neighbour.end)
                    return Patch(at+artist.pos,before,replacement+box("free",ByteArray(neighbour.length-delta-8)))
                }
                // Otherwise grow ilst into an adjacent free atom at meta level.
                val pad=children.getOrNull(children.indexOf(ilst)+1)
                if(pad?.kind!="free"||pad.length-delta<8)return null
                val revisedIlst=box("ilst",old.copyOfRange(ilst.pos+8,artist.pos)+replacement+old.copyOfRange(artist.end,ilst.end))
                val before=old.copyOfRange(ilst.pos,pad.end)
                return Patch(at+ilst.pos,before,revisedIlst+box("free",ByteArray(pad.length-delta-8)))
            }
            at+=len
        }
        return null
    }
}
