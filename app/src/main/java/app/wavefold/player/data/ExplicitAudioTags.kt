package app.wavefold.player.data

import java.nio.ByteBuffer
import java.nio.channels.SeekableByteChannel
import java.util.Locale

/** Reads declared advisory metadata only, never classifies a title, lyrics or audio. */
internal object ExplicitAudioTags {
    private const val MAX_TEXT = 256 * 1024
    private const val MAX_BOXES = 1024
    private val ratingNames = setOf("ITUNESADVISORY", "CONTENTRATING", "EXPLICIT", "EXPLICITCONTENT", "EXPLICITLYRIC", "EXPLICITLYRICS", "PARENTALADVISORY")

    fun advisory(name: String, value: String): Boolean? {
        val key = name.trim().uppercase(Locale.ROOT).filterNot { it == ' ' || it == '_' || it == '-' }
        if (key !in ratingNames) return null
        val v = value.trim().trimStart('\uFEFF').trim().lowercase(Locale.ROOT)
        return when (v) {
            "explicit", "explicit content", "1", "true", "yes" -> true
            "clean", "cleaned", "notexplicit", "not explicit", "false", "no", "2" -> false
            "0" -> if (key.startsWith("EXPLICIT")) false else null
            else -> null
        }
    }
    fun rating(value: Int): Boolean? = when (value) { 1 -> true; 2 -> false; else -> null }

    internal data class FileTags(
        val explicit: Boolean? = null,
        val releaseDate: String? = null,
        val albumArtist: String? = null,
        val releaseType: String? = null,
        val catalogueTrackId: Long? = null,
        val isrc: String? = null,
        val identityScanned: Boolean = true,
        val duplicateArtistByline: String? = null,
        val artistCreditsScanned: Boolean = true,
        val totalTracks: Int? = null,
        val totalDiscs: Int? = null,
        val structuredArtistNames: List<String> = emptyList(),
    )

    /** Bounds every read and skips media payloads and cover images. */
    fun read(channel: SeekableByteChannel): Boolean? = readFileTags(channel).explicit

    fun readFileTags(channel: SeekableByteChannel): FileTags = runCatching {
        val r = Reader(channel)
        scan(r)
        FileTags(r.explicit, r.releaseDate, r.albumArtist,r.releaseType,r.catalogueTrackId,r.isrc, duplicateArtistByline=r.duplicateArtistByline(), totalTracks=r.totalTracks, totalDiscs=r.totalDiscs, structuredArtistNames=r.structuredArtistNames())
    }.getOrDefault(FileTags())

    /** Same bounded container traversal, but reads only ReplayGain metadata; no ratings/catalogue. */
    fun readReplayGain(channel: SeekableByteChannel): Int? = runCatching {
        val r = Reader(channel, gainOnly = true)
        scan(r)
        r.replayGain?.gainMb()
    }.getOrNull()

    private fun scan(r: Reader) {
        val header = r.bytes(0, 10) ?: return
        when {
            header.ascii(0, 3) == "ID3" -> {
                id3(r, header, 0L, r.size)
                val at = (header.sync(6) ?: 0) + 10
                if (r.bytes(at,4)?.ascii(0,4) == "fLaC") flac(r,at)
            }
            header.ascii(0, 4) == "fLaC" -> flac(r)
            header.ascii(0, 4) == "OggS" -> oggComments(r)
            header.ascii(4, 4) == "ftyp" -> mp4(r, 0, r.size, 0)
            header.ascii(0, 4) == "RIFF" || header.ascii(0, 4) == "FORM" -> chunkedId3(r, header.ascii(0, 4) == "RIFF")
        }
    }

    private class Reader(val channel: SeekableByteChannel, val gainOnly: Boolean = false) {
        val replayGain = if (gainOnly) ReplayGainTags() else null
        val size = channel.size()
        var reads = 0
        var explicit: Boolean? = null
        var releaseDate: String? = null
        var albumArtist: String? = null
        var releaseType: String? = null
        private var releaseTypePriority = -1
        private var conflictingReleaseType = false
        var totalTracks: Int? = null
        var totalDiscs: Int? = null
        private fun total(value: String) = value.trim().toIntOrNull()?.takeIf { it in 1..100_000 }
        var catalogueTrackId: Long? = null
        var isrc: String? = null
        private val trackArtists=ArrayList<String>()
        fun structuredArtistNames():List<String> {
            val values=trackArtists.flatMap { it.split('\u0000') }.map(String::trim).filter(String::isNotBlank)
            return if(values.size>1) values.distinctBy(LocalTrackCredits::displayKey) else emptyList()
        }
        fun duplicateArtistByline():String? {
            val raw=if(trackArtists.size==1)trackArtists.first() else trackArtists.joinToString(", ")
            return raw.takeIf { it.length in 1..1024 && LocalTrackCredits.duplicateByline(it)!=null }
        }
        private var datePriority = -1
        fun tag(name: String, value: String) {
            if (gainOnly) {
                replayGain?.accept(name, value)
                return
            }
            if (explicit == null) explicit = advisory(name,value)
            val key = name.uppercase(Locale.ROOT).filterNot { it == ' ' || it == '_' || it == '-' }
            when (key) {
                "ARTIST", "TPE1", "TP1", "©ART" -> if(trackArtists.size<64 && value.length<=1024)
                    value.trim().trimEnd('\u0000').takeIf(String::isNotBlank)?.let(trackArtists::add)

                "ITUNESTRACKID", "APPLEMUSICTRACKID", "APPLETRACKID", "CNID" ->
                    if (catalogueTrackId == null) catalogueTrackId=value.trim().toLongOrNull()?.takeIf { it>0 }
                "ISRC", "TSRC", "TRC" -> if (isrc == null) isrc=value.uppercase(Locale.ROOT)
                    .filter { it.isLetterOrDigit() }.takeIf { it.matches(Regex("[A-Z]{2}[A-Z0-9]{3}\\d{7}")) }
                "SOURCE", "URL", "WWW", "WOAS", "WXXX" -> if (catalogueTrackId == null) catalogueTrackId=appleTrackId(value)
                "ALBUMARTIST", "TPE2", "TP2", "AART" -> if (albumArtist == null)
                    albumArtist = value.trim().trimEnd('\u0000').take(512)
                        .takeIf { it.isNotBlank() && it != "<unknown>" }
                "TRACKTOTAL", "TOTALTRACKS", "TOTALTRACK", "TRACKCOUNT" -> totalTracks = total(value) ?: totalTracks
                "DISCTOTAL", "TOTALDISCS", "TOTALDISC", "DISCCOUNT" -> totalDiscs = total(value) ?: totalDiscs
                "TRACKNUMBER", "TRCK", "TRK" -> if ('/' in value) totalTracks = total(value.substringAfter('/')) ?: totalTracks
                "DISCNUMBER", "TPOS", "TPA" -> if ('/' in value) totalDiscs = total(value.substringAfter('/')) ?: totalDiscs
                "RELEASETYPE", "ALBUMTYPE", "RELEASEGROUPTYPE", "MUSICBRAINZALBUMTYPE", "MUSICBRAINZRELEASETYPE",
                "MUSICBRAINZRELEASEGROUPTYPE", "MUSICBRAINZPRIMARYRELEASETYPE", "MUSICBRAINZRELEASEGROUPPRIMARYTYPE" -> {
                    val type = LocalReleaseKind.fromTag(value)?.name ?: return
                    val priority = when (key) {
                        "MUSICBRAINZPRIMARYRELEASETYPE", "MUSICBRAINZRELEASEGROUPPRIMARYTYPE" -> 4
                        "MUSICBRAINZALBUMTYPE", "MUSICBRAINZRELEASETYPE", "MUSICBRAINZRELEASEGROUPTYPE" -> 3
                        "RELEASETYPE", "RELEASEGROUPTYPE" -> 2
                        else -> 1
                    }
                    if (priority > releaseTypePriority) {
                        releaseType=type;releaseTypePriority=priority;conflictingReleaseType=false
                    } else if (priority == releaseTypePriority && releaseType != type && !conflictingReleaseType) {
                        releaseType=null;conflictingReleaseType=true
                    }
                }
                "RELEASEDATE", "TDRL", "DATE", "TDRC", "TYER", "TYE", "YEAR", "©DAY" -> {
                    val date = LocalReleaseDates.normalize(value) ?: return
                    val priority = when (key) {
                        "RELEASEDATE", "TDRL" -> 3
                        "DATE", "TDRC", "©DAY" -> 2
                        else -> 1
                    }
                    if (priority > datePriority || (priority == datePriority &&
                            date.length > (releaseDate?.length ?: 0))) {
                        releaseDate = date
                        datePriority = priority
                    }
                }
            }
        }
        fun rating(value: Boolean?) { if (!gainOnly && explicit == null) explicit = value }
        fun catalogueId(value: Long) { if (!gainOnly && catalogueTrackId == null && value>0) catalogueTrackId=value }

        fun bytes(at: Long, n: Int): ByteArray? {
            if (n < 0 || n > MAX_TEXT || at < 0 || at > size || n.toLong() > size - at || ++reads > MAX_BOXES) return null
            val b = ByteBuffer.allocate(n)
            channel.position(at)
            while (b.hasRemaining()) if (channel.read(b) <= 0) return null
            return b.array()
        }
    }
    internal fun appleTrackId(value: String): Long? = runCatching {
        val url=Regex("https://(?:music|itunes)\\.apple\\.com/[^\\s\\u0000]+",RegexOption.IGNORE_CASE)
            .find(value)?.value ?: return@runCatching null
        val uri=java.net.URI(url)
        if (uri.host?.lowercase(Locale.ROOT) !in setOf("music.apple.com","itunes.apple.com")) return@runCatching null
        val track=uri.rawQuery?.split('&')?.firstOrNull { it.startsWith("i=") }?.removePrefix("i=")
            ?: uri.path.takeIf { "/song/" in it }?.substringAfterLast('/')
        track?.toLongOrNull()?.takeIf { it>0 }
    }.getOrNull()
    private fun ByteArray.ascii(i: Int, n: Int) = String(this, i, n, Charsets.ISO_8859_1)
    private fun ByteArray.u(i: Int) = this[i].toInt() and 255
    private fun ByteArray.u32(i: Int): Long = (u(i).toLong() shl 24) or (u(i+1).toLong() shl 16) or (u(i+2).toLong() shl 8) or u(i+3).toLong()
    private fun ByteArray.le(i: Int): Long = u(i).toLong() or (u(i+1).toLong() shl 8) or (u(i+2).toLong() shl 16) or (u(i+3).toLong() shl 24)
    private fun ByteArray.sync(i: Int): Long? {
        if ((i until i+4).any { u(it) > 127 }) return null
        return (0..3).fold(0L) { n,k -> (n shl 7) or u(i+k).toLong() }
    }
    private fun id3(r: Reader, h: ByteArray, start: Long, limit: Long): Boolean? {
        val version = h.u(3)
        if (version !in 2..4 || h.u(5) and 0x80 != 0) return null // unsynchronisation not supported
        if (version == 2 && h.u(5) and 0x40 != 0) return null // compressed tag
        val end = minOf(limit, start + 10 + (h.sync(6) ?: return null))
        var at = start + 10
        if (version >= 3 && h.u(5) and 0x40 != 0) {
            val ext = r.bytes(at,4) ?: return null
            val n = if (version == 4) ext.sync(0) ?: return null else ext.u32(0) + 4
            if (n < 4 || n > end-at) return null
            at += n
        }
        val frameHeader = if (version == 2) 6 else 10
        val idLength = if (version == 2) 3 else 4
        while (at + frameHeader <= end) {
            val f = r.bytes(at, frameHeader) ?: return null
            val id = f.ascii(0,idLength)
            if (!id.all { it in 'A'..'Z' || it in '0'..'9' }) return null
            val n = when (version) {
                2 -> ((f.u(3) shl 16) or (f.u(4) shl 8) or f.u(5)).toLong()
                4 -> f.sync(4) ?: return null
                else -> f.u32(4)
            }
            if (n <= 0 || n > end - at - frameHeader) return null
            if (id in setOf("TXXX", "TXX", "TDRL", "TDRC", "TYER", "TYE", "TPE2", "TP2", "TPE1", "TP1", "TSRC", "TRC", "WOAS", "WXXX", "WXX", "TRCK", "TRK", "TPOS", "TPA")
                && (version == 2 || f.u(9) == 0) && n in 2..4096) {
                val b = r.bytes(at + frameHeader, n.toInt()) ?: return null
                if (id in setOf("WOAS","WXXX","WXX")) {
                    r.tag("WOAS",String(b,Charsets.ISO_8859_1))
                    at += frameHeader+n
                    continue
                }
                val charSet = when (b.u(0)) { 0 -> Charsets.ISO_8859_1; 1 -> Charsets.UTF_16; 2 -> Charsets.UTF_16BE; 3 -> Charsets.UTF_8; else -> null }
                if (charSet != null) {
                    val values = String(b, 1, b.size-1, charSet).split('\u0000')
                    if (id == "TXXX" || id == "TXX") {
                        if (values.size >= 2) r.tag(values[0], values[1])
                    } else r.tag(id, if(id=="TPE1" || id=="TP1") values.joinToString("\u0000").trimEnd('\u0000') else values.firstOrNull().orEmpty())
                }
            }
            at += frameHeader + n
        }
        return null
    }
    // WAV/AIFF may contain a standard ID3 chunk; skip PCM and every other chunk.
    private fun chunkedId3(r: Reader, little: Boolean): Boolean? {
        val h = r.bytes(0,12) ?: return null
        val kind = h.ascii(8,4)
        if (if (little) kind != "WAVE" else kind != "AIFF" && kind != "AIFC") return null
        val end = minOf(r.size, 8 + if (little) h.le(4) else h.u32(4))
        var at = 12L
        while (at + 8 <= end) {
            val chunk = r.bytes(at,8) ?: return null
            val n = if (little) chunk.le(4) else chunk.u32(4)
            if (n > end-at-8) return null
            if (chunk.ascii(0,4).equals("id3 ",ignoreCase=true) && n >= 10) {
                val id = r.bytes(at+8,10) ?: return null
                if (id.ascii(0,3) == "ID3") id3(r,id,at+8,at+8+n)?.let { return it }
            }
            at += 8+n+(n and 1)
        }
        return null
    }
    private fun flac(r: Reader, start: Long = 0): Boolean? {
        var at = start + 4L
        while (at+4 <= r.size) {
            val b = r.bytes(at, 4) ?: return null
            val n = ((b.u(1) shl 16) or (b.u(2) shl 8) or b.u(3)).toLong()
            if (n > r.size-at-4) return null
            if (b.u(0) and 127 == 4 && n in 8..MAX_TEXT.toLong()) {
                val tags = r.bytes(at+4, n.toInt()) ?: return null
                comments(r,tags)
            }
            if (b.u(0) and 128 != 0) return null
            at += 4+n
        }
        return null
    }
    private fun comments(r: Reader, tags: ByteArray): Boolean? {
        if (tags.size < 8) return null
        val vendor = tags.le(0)
        if (vendor > tags.size-8) return null
        var pos = 4 + vendor.toInt()
        val count = tags.le(pos).coerceAtMost(4096).toInt()
        pos += 4
        repeat(count) {
            if (pos+4 > tags.size) return null
            val len=tags.le(pos);pos+=4
            if (len > tags.size-pos) return null
            val text=String(tags,pos,len.toInt(),Charsets.UTF_8);pos+=len.toInt()
            val split=text.indexOf('=')
            if (split>0) r.tag(text.substring(0,split),text.substring(split+1))
        }
        return null
    }
    /** Ogg/Vorbis and Opus comment packet only; do not decode media or read later packets. */
    private fun oggComments(r: Reader): Boolean? {
        var at=0L
        var serial: Long?=null
        var packetIndex=0
        var opus=false
        val packet=java.io.ByteArrayOutputStream()
        while (at+27 <= r.size && packetIndex<2) {
            val h=r.bytes(at,27) ?: return null
            if (h.ascii(0,4)!="OggS" || h.u(4)!=0) return null
            val stream=h.le(14)
            if (serial==null) serial=stream else if (serial!=stream) return null
            val count=h.u(26)
            val lacing=r.bytes(at+27,count) ?: return null
            var body=at+27+count
            for (i in 0 until count) {
                val size=lacing.u(i)
                if (packet.size()+size>MAX_TEXT) return null
                if (size>0) packet.write(r.bytes(body,size) ?: return null)
                body+=size
                if (size<255) {
                    val bytes=packet.toByteArray()
                    packet.reset()
                    if (packetIndex==0) {
                        opus=bytes.size>=8 && bytes.ascii(0,8)=="OpusHead"
                        if (!opus && (bytes.size<7 || bytes.u(0)!=1 || bytes.ascii(1,6)!="vorbis")) return null
                    } else {
                        val prefix=if (opus) 8 else 7
                        if (bytes.size < prefix+8) return null
                        if (opus && bytes.ascii(0,8)!="OpusTags") return null
                        if (!opus && (bytes.u(0)!=3 || bytes.ascii(1,6)!="vorbis")) return null
                        return comments(r,bytes.copyOfRange(prefix,bytes.size))
                    }
                    packetIndex++
                }
            }
            at=body
        }
        return null
    }
    /** iTunes freeform tags: mean/name/data children of ----; bounded and textual only. */
    private fun freeformGain(r: Reader, start: Long, end: Long) {
        var at = start
        var mean: String? = null
        var name: String? = null
        var value: String? = null
        while (at + 8 <= end) {
            val h = r.bytes(at, 8) ?: return
            val size = h.u32(0)
            if (size < 8 || size > end - at) return
            val type = h.ascii(4, 4)
            val skip = when (type) { "mean", "name" -> 12; "data" -> 16; else -> 0 }
            if (skip > 0 && size in (skip + 1).toLong()..4096L) {
                val bytes = r.bytes(at + skip, (size - skip).toInt()) ?: return
                val text = String(bytes, Charsets.UTF_8)
                when (type) {
                    "mean" -> mean = text
                    "name" -> name = text
                    "data" -> value = text
                }
            }
            at += size
        }
        if (mean == "com.apple.iTunes" && name != null && value != null) r.tag(name, value)
    }

    private fun mp4(r: Reader, start: Long, end: Long, depth: Int): Boolean? {
        if (depth > 5) return null
        var at = start
        while (at+8 <= end) {
            val h=r.bytes(at,8) ?: return null
            var bytes=h.u32(0); var header=8L
            if (bytes==1L) {
                val ext=r.bytes(at+8,8) ?: return null
                val hi=ext.u32(0)
                if (hi > Int.MAX_VALUE) return null
                bytes=(hi shl 32) or ext.u32(4);header=16
            } else if (bytes==0L) bytes=end-at
            if (bytes<header || bytes>end-at) return null
            val type=h.ascii(4,4);val body=at+header;val limit=at+bytes
            when(type) {
                "moov","udta","ilst" -> mp4(r,body,limit,depth+1)?.let{return it}
                "meta" -> if (limit-body>=4) mp4(r,body+4,limit,depth+1)?.let{return it}
                "©day", "aART", "©ART" -> if (depth>=3 && limit-body>=17) {
                    val v=r.bytes(body,16) ?: return null
                    val len=v.u32(0)
                    if (v.ascii(4,4)=="data" && len in 17..minOf(limit-body,4096L)) {
                        val payload=r.bytes(body+16,(len-16).toInt()) ?: return null
                        r.tag(type,String(payload,Charsets.UTF_8))
                    }
                }
                "----" -> if (depth >= 3) freeformGain(r, body, limit)
                "trkn", "disk" -> if (depth>=3 && limit-body>=22) {
                    val v=r.bytes(body,16) ?: return null
                    val len=v.u32(0)
                    if (v.ascii(4,4)=="data" && len in 22..minOf(limit-body,24L)) {
                        val payload=r.bytes(body+16,(len-16).toInt()) ?: return null
                        val total=(payload.u(4) shl 8) or payload.u(5)
                        if (total>0) r.tag(if(type=="trkn") "TOTALTRACKS" else "TOTALDISCS", total.toString())
                    }
                }
                "cnID" -> if (depth>=3 && limit-body>=20) {
                    val v=r.bytes(body,16) ?: return null
                    val len=v.u32(0)
                    if (v.ascii(4,4)=="data" && len in setOf(20L,24L) && len<=limit-body) {
                        val payload=r.bytes(body+16,(len-16).toInt()) ?: return null
                        if (payload.size==4) r.catalogueId(payload.u32(0))
                        if (payload.size==8 && payload.u(0)<128) r.catalogueId((payload.u32(0) shl 32) or payload.u32(4))
                    }
                }
                "rtng" -> if (depth>=3 && limit-body>=17) {
                    val v=r.bytes(body,16) ?: return null
                    val len = v.u32(0)
                    if (v.ascii(4,4)=="data" && len in 17..(limit-body) && len in setOf(17L,18L,20L)) {
                        val payload = r.bytes(body+16,(len-16).toInt()) ?: return null
                        // Some taggers use a wider unsigned integer for the same rating.
                        if (payload.dropLast(1).all { it == 0.toByte() }) r.rating(rating(payload.u(payload.lastIndex)))
                    }
                }
            }
            at=limit
        }
        return null
    }
}
