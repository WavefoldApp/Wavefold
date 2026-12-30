package app.wavefold.player.data.listentogether

import java.io.ByteArrayOutputStream
import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.Base64
import kotlinx.coroutines.CancellationException
import app.wavefold.player.data.lyrics.EmbeddedLyrics

/** Metadata of one explicitly selected room file. Never read the media
 * payload, allocate an entire MP4/FLAC tag, follow an external picture or
 * look up lyrics online. File positions are checked before bounded reads. */
internal object HostedRoomPresentation {
    private const val MAX_PICTURE = 8 * 1024 * 1024
    private const val MAX_TEXT = 128 * 1024
    private const val MAX_OGG_PACKET = 1024 * 1024
    private const val WORD_LYRICS = "BITCHORD_LYRICS"
    data class Assets(val cover:ByteArray?,val lyrics:String?)
    fun read(file:File,checkActive:()->Unit = {}):Assets {
        return try { RandomAccessFile(file,"r").use { Reader(it,checkActive).assets() } }
        catch(e:CancellationException){throw e}
        catch(_:Exception){Assets(null,null)}
    }

    private class Reader(private val file:RandomAccessFile,private val active:()->Unit) {
        private val size=file.length()
        private var reads=0
        private var cover:ByteArray?=null
        private var front=false
        private var lyrics:String?=null
        private var wordLyrics=false
        private fun read(at:Long,count:Int):ByteArray? {
            active()
            if(++reads>4096 || count<0 || count>MAX_PICTURE || at<0 || at>size || count.toLong()>size-at)return null
            file.seek(at)
            return ByteArray(count).also(file::readFully)
        }
        fun assets():Assets {
            val head=read(0,12) ?: return Assets(null,null)
            when {
                head.type(0,3)=="ID3" -> id3(0,size)
                head.type(0,4)=="fLaC" -> flac()
                head.type(4,4)=="ftyp" -> mp4()
                head.type(0,4)=="OggS" -> ogg()
                head.type(0,4)=="RIFF" && head.type(8,4)=="WAVE" -> wave()
            }
            active()
            return Assets(cover,lyrics)
        }
        private fun text(value:String?,word:Boolean=false) {
            if(value.isNullOrBlank() || value.encodeToByteArray().size>HostedAudioWire.LYRICS_MAX)return
            if(lyrics==null || word && !wordLyrics){lyrics=value;wordLyrics=word}
        }
        private fun picture(bytes:ByteArray?,isFront:Boolean=false) {
            if(bytes==null || bytes.size !in 1..MAX_PICTURE)return
            // Never follow a linked APIC/Picture. Accept only common image
            // signatures; actual bitmap bounds/type are checked by Android.
            val jpeg=bytes.size>=3 && bytes.u(0)==255 && bytes.u(1)==216 && bytes.u(2)==255
            val png=bytes.size>=8 && bytes.u(0)==137 && bytes.type(1,3)=="PNG"
            val webp=bytes.size>=12 && bytes.type(0,4)=="RIFF" && bytes.type(8,4)=="WEBP"
            val gif=bytes.size>=6 && bytes.type(0,3)=="GIF"
            if(!jpeg && !png && !webp && !gif)return
            if(cover==null || isFront && !front){cover=bytes;front=isFront}
        }

        private fun id3(start:Long,limit:Long) {
            val h=read(start,10) ?: return
            val v=h.u(3)
            if(h.type(0,3)!="ID3" || v !in 2..4 || (6..9).any{h.u(it)>127})return
            val body=h.sync(6)
            val end=start+10+body
            if(end>limit || end>size)return
            // Whole-tag unsynchronisation is rare and would require rewriting
            // frame offsets. Refuse rather than scan arbitrary audio bytes.
            if(h.u(5) and 128!=0 && v<4) {
                // Preserve the old parser's whole-tag de-unsync support,
                // but only for a bounded small metadata block, never audio.
                if(end-start<=2L*1024*1024)read(start,(end-start).toInt())?.let{ text(EmbeddedLyrics.fromBytes(it)) }
                return
            }
            if(v==2 && h.u(5) and 64!=0)return
            var at=start+10
            if(v>=3 && h.u(5) and 64!=0) {
                val ext=read(at,4) ?: return
                val n=if(v==4)ext.sync(0) else ext.be32(0)+4
                if(n<4 || n>end-at)return
                at+=n
            }
            val header=if(v==2)6 else 10
            repeat(1024) {
                if(at+header>end)return
                val f=read(at,header) ?: return
                val type=f.type(0,if(v==2)3 else 4)
                if(!type.all{it in 'A'..'Z' || it in '0'..'9'})return
                val n=when(v){2->f.be24(3).toLong();3->f.be32(4);else->f.sync(4)}
                val data=at+header
                if(n<=0 || n>end-data)return
                if(v==2 || f.u(9)==0) {
                    if(type in setOf("USLT","ULT") && n in 5..MAX_TEXT.toLong())read(data,n.toInt())?.let(::uslt)
                    if(type in setOf("APIC","PIC") && n in 6..MAX_PICTURE.toLong() && !front)read(data,n.toInt())?.let{apic(it,v==2)}
                }
                at=data+n
            }
        }
        private fun terminated(bytes:ByteArray,at:Int,wide:Boolean):Int? {
            var pos=at
            while(pos<bytes.size) {
                if(!wide && bytes.u(pos)==0)return pos+1
                if(wide && pos+1<bytes.size && bytes.u(pos)==0 && bytes.u(pos+1)==0)return pos+2
                pos+=if(wide)2 else 1
            }
            return null
        }
        private fun uslt(bytes:ByteArray) {
            val encoding=bytes.u(0)
            val charset=when(encoding){0->Charsets.ISO_8859_1;1->Charsets.UTF_16;2->Charsets.UTF_16BE;3->Charsets.UTF_8;else->return}
            val from=terminated(bytes,4,encoding in 1..2) ?: return
            if(from>=bytes.size)return
            text(String(bytes,from,bytes.size-from,charset).trimEnd('\u0000'))
        }
        private fun apic(bytes:ByteArray,v22:Boolean) {
            val encoding=bytes.u(0);if(encoding !in 0..3)return
            val typeAt=if(v22)4 else terminated(bytes,1,false) ?: return
            if(typeAt>=bytes.size)return
            if(!v22 && bytes.type(1,typeAt-2)=="-->")return
            val kind=bytes.u(typeAt)
            val start=terminated(bytes,typeAt+1,encoding in 1..2) ?: return
            if(start<bytes.size)picture(bytes.copyOfRange(start,bytes.size),kind==3)
        }

        private fun flac() {
            var at=4L
            repeat(1024) {
                val h=read(at,4) ?: return
                val n=h.be24(1);val body=at+4
                if(n.toLong()>size-body)return
                when(h.u(0) and 127) {
                    4 -> comments(body,body+n)
                    6 -> if(!front)flacPicture(body,body+n)
                }
                if(h.u(0) and 128!=0)return
                at=body+n
            }
        }
        private fun comments(start:Long,end:Long) {
            var pos=start
            fun length():Long? {
                if(end-pos<4)return null
                val n=read(pos,4)?.le32(0) ?: return null
                pos+=4;return n
            }
            val vendor=length() ?: return
            if(vendor>end-pos)return
            pos+=vendor
            val count=length() ?: return
            repeat(count.coerceAtMost(4096).toInt()) {
                val n=length() ?: return
                if(n>end-pos)return
                if(n in 1..MAX_TEXT.toLong())read(pos,n.toInt())?.let{comment(it.decodeToString())}
                pos+=n
            }
        }
        private fun comment(value:String) {
            val name=value.substringBefore('=').uppercase()
            val contents=value.substringAfter('=',"")
            when(name){WORD_LYRICS->text(contents,true);"LYRICS","UNSYNCEDLYRICS","SYNCEDLYRICS"->text(contents)}
        }
        private fun flacPicture(start:Long,end:Long) {
            var pos=start
            fun u32():Long? {
                if(end-pos<4)return null
                val n=read(pos,4)?.be32(0) ?: return null
                pos+=4;return n
            }
            val kind=u32() ?: return
            val mimeLength=u32() ?: return
            if(mimeLength>end-pos || mimeLength>256)return
            val mime=read(pos,mimeLength.toInt())?.decodeToString() ?: return
            if(mime=="-->")return
            pos+=mimeLength
            val desc=u32() ?: return
            if(desc>end-pos)return
            pos+=desc
            if(end-pos<16)return
            pos+=16
            val length=u32() ?: return
            if(length in 1..MAX_PICTURE.toLong() && length<=end-pos)picture(read(pos,length.toInt()),kind==3L)
        }

        private data class Box(val type:String,val body:Long,val end:Long)
        private fun boxes(start:Long,end:Long):Sequence<Box> = sequence {
            var at=start
            while(end-at>=8) {
                val h=read(at,8) ?: break
                var len=h.be32(0);var header=8L
                if(len==1L){
                    val ext=read(at+8,8) ?: break
                    val high=ext.be32(0)
                    if(high>Int.MAX_VALUE)break
                    len=(high shl 32) or ext.be32(4);header=16
                }else if(len==0L)len=end-at
                if(len<header || len>end-at)break
                yield(Box(h.type(4,4),at+header,at+len));at+=len
            }
        }
        private fun mp4() {
            val root=boxes(0,size).firstOrNull{it.type=="moov"} ?: return
            val meta=boxes(root.body,root.end).flatMap { top ->
                when(top.type){"meta"->sequenceOf(top);"udta"->boxes(top.body,top.end).filter{it.type=="meta"};else->emptySequence()}
            }
            for(m in meta) {
                if(m.end-m.body<4)continue
                for(ilst in boxes(m.body+4,m.end).filter{it.type=="ilst"}) {
                    for(tag in boxes(ilst.body,ilst.end)) {
                        when(tag.type) {
                            "©lyr" -> dataText(tag)?.let{ text(it) }
                            "----" -> {
                                val name=boxes(tag.body,tag.end).firstOrNull{it.type=="name"}
                                val named=name?.takeIf{it.end-it.body in 5..256}?.let{read(it.body+4,(it.end-it.body-4).toInt())?.decodeToString()}
                                if(named==WORD_LYRICS)dataText(tag)?.let{text(it,true)}
                            }
                            "covr" -> if(cover==null) {
                                val d=boxes(tag.body,tag.end).firstOrNull{it.type=="data"}
                                if(d!=null && d.end-d.body in 9..(MAX_PICTURE+8L)) {
                                    val type=read(d.body,4)?.be32(0) ?: continue
                                    if(type in setOf(13L,14L))picture(read(d.body+8,(d.end-d.body-8).toInt()),true)
                                }
                            }
                        }
                    }
                }
            }
        }
        private fun dataText(tag:Box):String? {
            val d=boxes(tag.body,tag.end).firstOrNull{it.type=="data"} ?: return null
            if(d.end-d.body !in 9..(MAX_TEXT+8L))return null
            val type=read(d.body,4)?.be32(0) ?: return null
            val data=read(d.body+8,(d.end-d.body-8).toInt()) ?: return null
            return when(type){1L->data.decodeToString();2L->String(data,Charsets.UTF_16BE);else->null}
        }

        private fun ogg() {
            var at=0L;var number=0;var serial:Long?=null
            val packet=ByteArrayOutputStream()
            repeat(128) {
                val head=read(at,27) ?: return
                if(head.type(0,4)!="OggS" || head.u(4)!=0)return
                val stream=head.le32(14)
                if(serial==null)serial=stream else if(serial!=stream)return
                val lacing=read(at+27,head.u(26)) ?: return
                var body=at+27+lacing.size
                for(segment in lacing) {
                    val n=segment.toInt() and 255
                    if(packet.size()+n>MAX_OGG_PACKET)return
                    if(n>0)packet.write(read(body,n) ?: return)
                    body+=n
                    if(n<255){
                        val bytes=packet.toByteArray();packet.reset();number++
                        if(number==2) {
                            val offset=when {
                                bytes.size>=8 && bytes.type(0,8)=="OpusTags"->8
                                bytes.size>=7 && bytes.u(0)==3 && bytes.type(1,6)=="vorbis"->7
                                else->return
                            }
                            oggComments(bytes,offset);return
                        }
                    }
                }
                at=body
            }
        }
        private fun oggComments(bytes:ByteArray,start:Int) {
            val buf=ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN);buf.position(start)
            fun n():Int?=if(buf.remaining()>=4)buf.int.takeIf{it>=0}else null
            val vendor=n() ?: return
            if(vendor>buf.remaining())return
            buf.position(buf.position()+vendor)
            val count=n() ?: return
            repeat(count.coerceAtMost(4096)) {
                val length=n() ?: return
                if(length>buf.remaining())return
                val value=ByteArray(length).also(buf::get).decodeToString()
                if(value.startsWith("METADATA_BLOCK_PICTURE=",true) && !front) {
                    val decoded=runCatching{Base64.getDecoder().decode(value.substringAfter('='))}.getOrNull()
                    if(decoded!=null)oggPicture(decoded)
                }else if(length<=MAX_TEXT)comment(value)
            }
        }
        private fun oggPicture(bytes:ByteArray) {
            val b=ByteBuffer.wrap(bytes)
            fun n():Int?=if(b.remaining()>=4)b.int.takeIf{it>=0}else null
            fun skip(n:Int):Boolean{if(n>b.remaining())return false;b.position(b.position()+n);return true}
            val kind=n() ?: return
            val mime=n() ?: return
            if(mime>256 || mime>b.remaining())return
            val mimeType=ByteArray(mime).also(b::get).decodeToString()
            if(mimeType=="-->")return
            if(!skip(n() ?: return) || !skip(16))return
            val length=n() ?: return
            if(length in 1..MAX_PICTURE && length<=b.remaining())picture(ByteArray(length).also(b::get),kind==3)
        }
        private fun wave() {
            var at=12L
            repeat(1024) {
                val h=read(at,8) ?: return
                val length=h.le32(4);val body=at+8
                if(length>size-body)return
                if(h.type(0,4).equals("id3 ",true)){id3(body,body+length);return}
                at=body+length+(length and 1)
            }
        }
    }
    private fun ByteArray.u(i:Int)=this[i].toInt() and 255
    private fun ByteArray.type(i:Int,n:Int)=String(this,i,n,Charsets.ISO_8859_1)
    private fun ByteArray.be24(i:Int)=(u(i) shl 16) or (u(i+1) shl 8) or u(i+2)
    private fun ByteArray.be32(i:Int)=(u(i).toLong() shl 24) or (u(i+1).toLong() shl 16) or (u(i+2).toLong() shl 8) or u(i+3).toLong()
    private fun ByteArray.le32(i:Int)=u(i).toLong() or (u(i+1).toLong() shl 8) or (u(i+2).toLong() shl 16) or (u(i+3).toLong() shl 24)
    private fun ByteArray.sync(i:Int)=(i..i+3).fold(0L){n,j->(n shl 7) or (u(j) and 127).toLong()}
}
