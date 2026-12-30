package app.wavefold.player.playback

import app.wavefold.player.data.ExplicitAudioTags
import app.wavefold.player.data.ReplayGainTags
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.file.Files
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import kotlin.math.pow
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout

private fun gain(vararg fields: Pair<String,String>): Int? =
    ReplayGainTags().apply { fields.forEach { (k,v) -> accept(k,v) } }.gainMb()

private fun ascii(s: String) = s.toByteArray(Charsets.US_ASCII)
private fun be(n: Int) = ByteBuffer.allocate(4).putInt(n).array()
private fun le(n: Int) = ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putInt(n).array()
private fun sync(n: Int) = byteArrayOf(((n shr 21) and 127).toByte(), ((n shr 14) and 127).toByte(), ((n shr 7) and 127).toByte(), (n and 127).toByte())
private fun tagFixture(bytes: ByteArray): Int? {
    val file=Files.createTempFile("wf-rg-test",".bin")
    return try {
        Files.write(file,bytes)
        Files.newByteChannel(file).use { ExplicitAudioTags.readReplayGain(it) }
    } finally { Files.deleteIfExists(file) }
}
private fun id3Fixture(vararg fields: Pair<String,String>): ByteArray {
    val frames = ByteArrayOutputStream()
    fields.forEach { (k,v) ->
        val payload = byteArrayOf(3) + ascii(k) + byteArrayOf(0) + ascii(v)
        frames.write(ascii("TXXX") + be(payload.size) + byteArrayOf(0,0) + payload)
    }
    val data=frames.toByteArray()
    return ascii("ID3")+byteArrayOf(3,0,0)+sync(data.size)+data
}
private fun flacFixture(vararg fields: Pair<String,String>): ByteArray {
    val data=ByteArrayOutputStream()
    data.write(le(0)); data.write(le(fields.size))
    fields.forEach { (k,v) -> val b=ascii("$k=$v"); data.write(le(b.size)); data.write(b) }
    val b=data.toByteArray()
    return ascii("fLaC") + byteArrayOf(0x84.toByte(),(b.size shr 16).toByte(),(b.size shr 8).toByte(),b.size.toByte()) + b
}
private fun atom(name: String, data: ByteArray): ByteArray = be(data.size+8)+ascii(name)+data
private fun mp4Fixture(): ByteArray {
    val tag=atom("----",atom("mean",be(0)+ascii("com.apple.iTunes"))+
        atom("name",be(0)+ascii("replaygain_track_gain"))+
        atom("data",be(1)+be(0)+ascii("-4.00 dB")))
    return atom("ftyp",ascii("M4A "))+atom("moov",atom("udta",atom("meta",be(0)+atom("ilst",tag))))
}

fun main() = runBlocking {
    check(gain("REPLAYGAIN_TRACK_GAIN" to "-7.50 dB")==-750)
    check(gain("replaygain_album_gain" to "-3 dB","REPLAYGAIN_TRACK_GAIN" to "4 dB")==-300)
    check(gain("REPLAYGAIN_TRACK_GAIN" to "NaN")==null)
    check(gain("REPLAYGAIN_TRACK_GAIN" to "99 dB")==null)
    check(gain("EXPLICIT" to "1")==null)
    val clipped = requireNotNull(gain("REPLAYGAIN_TRACK_GAIN" to "+6 dB","REPLAYGAIN_TRACK_PEAK" to "0.97"))
    check(0.97 * 10.0.pow(clipped / 2000.0) <= 0.985)
    check(gain("REPLAYGAIN_TRACK_GAIN" to "+6 dB")==300)
    check(gain("REPLAYGAIN_ALBUM_GAIN" to "+6 dB","REPLAYGAIN_TRACK_PEAK" to "0.2")==0)
    check(gain("REPLAYGAIN_ALBUM_GAIN" to "+6 dB","REPLAYGAIN_TRACK_PEAK" to "0.5")==0)
    check(gain("REPLAYGAIN_ALBUM_GAIN" to "+6 dB","REPLAYGAIN_ALBUM_PEAK" to "0.3")==600)
    check(gain("REPLAYGAIN_TRACK_GAIN" to "-60 dB")==-2400)
    check(tagFixture(id3Fixture("REPLAYGAIN_TRACK_GAIN" to "-6.0 dB", "EXPLICIT" to "1"))==-600)
    check(tagFixture(flacFixture("REPLAYGAIN_ALBUM_GAIN" to "-4.5 dB","REPLAYGAIN_TRACK_GAIN" to "-6.0 dB"))==-450)
    check(tagFixture(mp4Fixture())==-400)
    val waveId=id3Fixture("REPLAYGAIN_TRACK_GAIN" to "-3.5 dB")
    val waveChunk=ascii("ID3 ")+le(waveId.size)+waveId+ByteArray(waveId.size and 1)
    check(tagFixture(ascii("RIFF")+le(waveChunk.size+4)+ascii("WAVE")+waveChunk)==-350)
    check(tagFixture(byteArrayOf(0,1,2))==null)
    println("ReplayGain math/container checks: ID3 MP3, FLAC comment, M4A freeform, WAV ID3; peak capped")

    val p=AudioPlaybackPolicy
    check(!p.normalizationAllowed(false,false,false,false))
    check(!p.normalizationAllowed(true,true,false,false))
    check(!p.normalizationAllowed(true,false,true,true))
    check(p.normalizationAllowed(true,false,true,false))
    check(p.preserveAlbum(false,"ALBUM","artist"," album ","ARTIST"))
    check(!p.preserveAlbum(true,"album","artist","album","artist"))
    check(!p.preserveAlbum(false,"album",null,"album",null))
    check(!p.preserveAlbum(false,"album","artist","album","other"))
    check(p.preserveAlbum(false,null,"guest A",null,"guest B","local:release","local:release"))
    check(!p.preserveAlbum(false,"album","artist","album","artist","local:original","local:deluxe"))
    check(!p.preserveAlbum(true,"album","artist","album","artist","local:release","local:release"))
    println("Disabled/exclusive/speaker bypass and same-album policy passed")

    val calls=AtomicInteger(0)
    val entered=CountDownLatch(1)
    val release=CountDownLatch(1)
    val cache=LocalReplayGain { key ->
        calls.incrementAndGet()
        if (key.uri=="slow") {
            entered.countDown()
            check(release.await(5,TimeUnit.SECONDS))
        }
        if (key.uri=="changed") -500 else -300
    }
    val k=LocalReplayGain.Key("a","path",1)
    cache.warm(this, listOf(k), false)
    delay(40)
    check(calls.get()==0 && cache.gainMb("a")==null)
    cache.warm(this,listOf(k), true)
    withTimeout(2000) { while(cache.gainMb("a")==null) delay(5) }
    check(cache.gainMb("a")==-300 && calls.get()==1)
    cache.warm(this,listOf(k), true)
    delay(30); check(calls.get()==1)
    cache.warm(this,listOf(LocalReplayGain.Key("a","slow",2)),true)
    check(cache.gainMb("a")==null)
    withTimeout(2000) { while(entered.count>0) delay(5) }
    cache.warm(this,listOf(LocalReplayGain.Key("a","changed",3)),true)
    release.countDown()
    withTimeout(2000) { while(cache.gainMb("a")==null) delay(5) }
    check(cache.gainMb("a")==-500)
    cache.warm(this,listOf(LocalReplayGain.Key("a",null,null)),true)
    check(cache.gainMb("a")==null)
    cache.warm(this, listOf(k), true)
    withTimeout(2000) { while(cache.gainMb("a")==null) delay(5) }
    cache.warm(this, listOf(k), false)
    check(cache.gainMb("a")==null)
    val changes=AtomicInteger(0)
    val unknown=LocalReplayGain { changes.incrementAndGet(); -100*changes.get() }
    val a=LocalReplayGain.Key("same","pathA",null)
    val b=LocalReplayGain.Key("same","pathB",null)
    unknown.warm(this,listOf(a),true)
    withTimeout(2000){while(unknown.gainMb("same")==null)delay(5)}
    check(unknown.gainMb("same")==-100)
    unknown.warm(this,listOf(a,b),true)
    check(unknown.gainMb("same")==null)
    delay(30);check(changes.get()==1)
    unknown.warm(this,listOf(a),true)
    withTimeout(2000){while(unknown.gainMb("same")==null)delay(5)}
    check(unknown.gainMb("same")==-200)
    unknown.warm(this,emptyList(),true)
    unknown.warm(this,listOf(a),true)
    withTimeout(2000){while(unknown.gainMb("same")==null)delay(5)}
    check(unknown.gainMb("same")==-300) // no stale tag on a new selection without mtime
    println("Asynchronous cache: off performs no reads, hits reused, cancellation and local/remote replacement safe; conflicting renditions neutral, unknown mtime re-read")
}
