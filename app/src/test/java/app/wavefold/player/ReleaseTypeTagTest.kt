package app.wavefold.player

import app.wavefold.player.data.ExplicitAudioTags
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.channels.FileChannel
import java.nio.file.Files
import org.junit.Assert.*
import org.junit.Test

class ReleaseTypeTagTest {
    private fun le(n: Int) = ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putInt(n).array()
    private fun be(n: Int) = ByteBuffer.allocate(4).putInt(n).array()
    private fun bytes(s: String) = s.toByteArray(Charsets.UTF_8)
    private fun flac(vararg tags: String): ByteArray {
        val body = le(0) + le(tags.size) + tags.fold(byteArrayOf()) { acc, tag ->
            val payload = bytes(tag)
            acc + le(payload.size) + payload
        }
        return bytes("fLaC") + byteArrayOf(0x84.toByte(), (body.size shr 16).toByte(), (body.size shr 8).toByte(), body.size.toByte()) + body
    }
    private fun id3(vararg tags: Pair<String,String>): ByteArray {
        val frames = tags.fold(byteArrayOf()) { acc, (name,value) ->
            val body = byteArrayOf(3) + bytes(name) + byteArrayOf(0) + bytes(value)
            acc + bytes("TXXX") + be(body.size) + byteArrayOf(0,0) + body
        }
        val n=frames.size
        return bytes("ID3")+byteArrayOf(3,0,0,(n shr 21).toByte(),(n shr 14 and 127).toByte(),(n shr 7 and 127).toByte(),(n and 127).toByte())+frames
    }
    private fun box(name: String, payload: ByteArray) = be(payload.size+8)+bytes(name)+payload
    private fun mp4(name: String, value: String): ByteArray {
        val tag=box("----",box("mean",be(0)+bytes("com.apple.iTunes"))+
            box("name",be(0)+bytes(name))+box("data",be(1)+be(0)+bytes(value)))
        return box("ftyp",bytes("M4A ")+be(0))+box("moov",box("udta",box("meta",be(0)+box("ilst",tag))))
    }
    private fun read(content: ByteArray): ExplicitAudioTags.FileTags {
        val path=Files.createTempFile("wavefold-release-tags", ".bin")
        try {
            Files.write(path,content)
            return FileChannel.open(path).use(ExplicitAudioTags::readFileTags)
        } finally { Files.deleteIfExists(path) }
    }

    @Test fun flacPrimaryTypeAndCounts() {
        val tags=read(flac("ALBUMTYPE=album","MUSICBRAINZ_RELEASE_GROUP_PRIMARY_TYPE=EP","TRACKCOUNT=4","DISCCOUNT=1"))
        assertEquals("EP",tags.releaseType)
        assertEquals(4,tags.totalTracks)
        assertEquals(1,tags.totalDiscs)
    }

    @Test fun contradictoryTagsAbstainRatherThanFirstWins() {
        assertNull(read(flac("RELEASETYPE=EP","RELEASETYPE=Single")).releaseType)
        assertNull(read(flac("RELEASETYPE=Single","RELEASETYPE=EP")).releaseType)
        assertEquals("ALBUM",read(flac("RELEASETYPE=Single","MUSICBRAINZ_ALBUM_TYPE=album")).releaseType)
    }

    @Test fun mp3AndMp4ContainerFields() {
        assertEquals("SINGLE",read(id3("MusicBrainz Album Type" to "single" )).releaseType)
        assertEquals("EP",read(mp4("RELEASETYPE","EP")).releaseType)
    }
}
