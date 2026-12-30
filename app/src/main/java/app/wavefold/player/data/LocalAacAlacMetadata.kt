package app.wavefold.player.data

import java.nio.ByteBuffer
import java.nio.channels.SeekableByteChannel

/** Header-only probe for AAC/ALAC. MP4 is a container, not a codec: inspect
 * its audio sample descriptions instead of assuming every M4A is lossless.
 * Only a few bounded reads/seeks; never decode or traverse media payloads. */
internal object LocalAacAlacMetadata {
    val extensions = setOf("aac", "adts", "alac", "m4a", "mp4", "m4b")
    const val AAC = "audio/mp4a-latm"
    const val ALAC = "audio/alac"

    fun codec(channel: SeekableByteChannel): String? = runCatching {
        val reader = Reader(channel)
        val start = reader.afterId3()
        if (reader.adts(start)) AAC else reader.mp4(start)
    }.getOrNull()

    private class Reader(private val channel: SeekableByteChannel) {
        private val size=channel.size()
        private var reads=0
        private fun bytes(at:Long,n:Int):ByteArray? {
            if(n<0 || n>16_384 || at<0 || at>size || n.toLong()>size-at || ++reads>2048)return null
            val data=ByteBuffer.allocate(n)
            channel.position(at)
            while(data.hasRemaining())if(channel.read(data)<=0)return null
            return data.array()
        }
        fun afterId3():Long {
            val h=bytes(0,10) ?: return 0
            if(h.type(0,3)!="ID3" || (6..9).any{h.u(it)>127})return 0
            val length=(6..9).fold(0L){n,i->(n shl 7) or h.u(i).toLong()}
            return 10+length+if(h.u(3)==4 && h.u(5) and 0x10!=0) 10 else 0
        }
        private fun adtsFrame(at:Long):Pair<Int,Int>? {
            val h=bytes(at,7) ?: return null
            if(h.u(0)!=255 || h.u(1) and 0xF6!=0xF0)return null
            val rate=(h.u(2) shr 2) and 15
            if(rate>=13)return null
            val len=((h.u(3) and 3) shl 11) or (h.u(4) shl 3) or (h.u(5) shr 5)
            val header=if(h.u(1) and 1!=0)7 else 9
            if(len<=header || len.toLong()>size-at)return null
            return len to rate
        }
        fun adts(at:Long):Boolean {
            val first=adtsFrame(at) ?: return false
            val second=adtsFrame(at+first.first) ?: return false
            return first.second==second.second
        }

        private data class Box(val type:String,val body:Long,val end:Long)
        private fun box(at:Long,end:Long):Box? {
            if(end-at<8)return null
            val h=bytes(at,8) ?: return null
            val type=h.type(4,4)
            var length=h.u32(0)
            var header=8L
            if(length==1L){
                val ext=bytes(at+8,8) ?: return null
                val hi=ext.u32(0)
                if(hi>Int.MAX_VALUE)return null
                length=(hi shl 32) or ext.u32(4)
                header=16L
            } else if(length==0L) length=end-at
            if(length<header || length>end-at)return null
            return Box(type,at+header,at+length)
        }
        private fun children(start:Long,end:Long):Sequence<Box> = sequence {
            var at=start
            while(at<end){
                val b=box(at,end) ?: break
                yield(b)
                at=b.end
            }
        }
        private fun path(start:Long,end:Long,vararg names:String):Sequence<Box> {
            if(names.isEmpty())return emptySequence()
            return children(start,end).filter{it.type==names[0]}.flatMap {
                if(names.size==1) sequenceOf(it) else path(it.body,it.end,*names.copyOfRange(1,names.size))
            }
        }
        fun mp4(start:Long):String? {
            // Some valid mov/mp4 files omit ftyp; actual sample descriptions
            // still establish the codec. Ignore metadata strings and mdat.
            val codecs=path(start,size,"moov","trak","mdia","minf","stbl","stsd")
                .flatMap(::sampleDescriptions).distinct().toList()
            return codecs.singleOrNull()
        }
        private fun sampleDescriptions(b:Box):Sequence<String> {
            val h=bytes(b.body,8) ?: return emptySequence()
            val count=h.u32(4).coerceAtMost(64).toInt()
            return children(b.body+8,b.end).take(count).mapNotNull{ entry ->
                when(entry.type){
                    "alac" -> ALAC.takeIf{entry.end-entry.body>=28}
                    "mp4a" -> AAC.takeIf{aacSampleEntry(entry)}
                    else -> null
                }
            }
        }
        private fun aacSampleEntry(entry:Box):Boolean {
            val h=bytes(entry.body,28) ?: return false
            val version=(h.u(8) shl 8) or h.u(9)
            val childStart=entry.body+when(version){0->28L;1->44L;2->64L;else->return false}
            // QuickTime sometimes wraps an ES descriptor under a 'wave' box.
            val descriptor=path(childStart,entry.end,"esds").firstOrNull()
                ?: path(childStart,entry.end,"wave","esds").firstOrNull()
                ?: return false
            val payload=bytes(descriptor.body+4,(descriptor.end-descriptor.body-4).takeIf{it in 1..16_384}?.toInt()?:return false)
                ?:return false
            return aacDescriptor(payload)
        }
    }

    /** MPEG-4 systems descriptors. MP4A can also carry MPEG audio or
     * MPEG-4 ALS, so require an AAC-specific object type/configuration. */
    private fun aacDescriptor(data:ByteArray):Boolean {
        fun walk(start:Int,end:Int,depth:Int):Boolean {
            if(depth>3)return false
            var pos=start
            while(pos<end) {
                val tag=data.u(pos++)
                var length=0
                var done=false
                repeat(4){if(!done){if(pos>=end)return false;val v=data.u(pos++);length=(length shl 7) or (v and 127);done=v and 128==0}}
                if(!done || length>end-pos)return false
                val limit=pos+length
                when(tag) {
                    3 -> if(length>=3){
                        val flags=data.u(pos+2)
                        var child=pos+3
                        if(flags and 128!=0)child+=2
                        if(flags and 64!=0){if(child>=limit)return false;child+=1+data.u(child)}
                        if(flags and 32!=0)child+=2
                        if(child<=limit && walk(child,limit,depth+1))return true
                    }
                    4 -> if(length>=13){
                        val objectType=data.u(pos)
                        if(objectType in 0x66..0x68)return true // MPEG-2 AAC
                        if(objectType==0x40 && walk(pos+13,limit,depth+1))return true
                    }
                    5 -> if(length>=2) {
                        val initial=data.u(pos) shr 3
                        val audioType=if(initial==31)32+((data.u(pos) and 7) shl 3)+(data.u(pos+1) shr 5) else initial
                        if(audioType in setOf(1,2,3,4,5,6,17,19,20,23,29,39,42))return true
                    }
                }
                pos=limit
            }
            return false
        }
        return walk(0,data.size,0)
    }
    private fun ByteArray.u(i:Int)=this[i].toInt() and 255
    private fun ByteArray.u32(i:Int)=(u(i).toLong() shl 24) or (u(i+1).toLong() shl 16) or (u(i+2).toLong() shl 8) or u(i+3).toLong()
    private fun ByteArray.type(i:Int,n:Int)=String(this,i,n,Charsets.ISO_8859_1)
}
