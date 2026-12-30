package app.wavefold.player.playback.audio

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.AudioProcessingPipeline
import androidx.media3.common.audio.SonicAudioProcessor
import com.google.common.collect.ImmutableList
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

/** Exercise exactly the Media3 processor used by the Android player, with synthetic PCM. */
fun main() {
    val native = listOf(48_000, 88_200, 96_000, 192_000)
    for (rate in native) check(MixedOutputRateProcessor.targetRate(rate, true) == rate)
    val rates = listOf(8000, 11025, 16000, 22050, 24000, 32000, 44100)
    for (rate in rates) {
        check(MixedOutputRateProcessor.targetRate(rate, true) == 48000)
        check(MixedOutputRateProcessor.targetRate(rate, false) == rate)
    }
    check(MixedOutputRateProcessor.targetRate(0, true) == 0)
    check(MixedOutputRateProcessor.targetRate(47999, true) == 47999)

    for (rate in rates) {
        val input = ShortArray(rate * 2) { i ->
            if (i % 2 == 0) (sin(2 * PI * 440 * (i / 2) / rate) * 20000).toInt().toShort()
            else 0
        }
        val processor = MixedOutputRateProcessor { true }
        val format = AudioProcessor.AudioFormat(rate, 2, C.ENCODING_PCM_16BIT)
        check(processor.configure(format).sampleRate == 48000)
        check(processor.converts(rate))
        processor.flush()
        val chunked = render(processor, input, intArrayOf(2, 14, 106, 1024, 8192))
        check(chunked.size == 48000 * 2 * 2) { "incorrect output count at $rate: ${chunked.size}" }
        val output = ByteBuffer.wrap(chunked).order(ByteOrder.LITTLE_ENDIAN)
        var zeroCrossings = 0
        var last = 0
        repeat(48000) {
            val left = output.short.toInt()
            val right = output.short.toInt()
            check(abs(right) <= 1) { "channel leak" }
            if (it > 100 && left > 0 && last <= 0) zeroCrossings++
            last = left
        }
        check(zeroCrossings in 438..441) { "pitch drift: $zeroCrossings at $rate" }
        // Reconfigure a new stream: no rate, count, or history leaks across seek/flush.
        processor.flush()
        val muted = render(processor, ShortArray(rate * 2), intArrayOf(44, 2048))
        check(muted.size == chunked.size && muted.all { it == 0.toByte() }) { "seek leaked samples" }
        processor.reset()
        println("$rate Hz → 48000 Hz: exact 1-second stereo duration, pitch/channel isolation, EOS/flush OK")
    }
    val bypass = MixedOutputRateProcessor { true }
    for (rate in native) {
        check(bypass.configure(AudioProcessor.AudioFormat(rate, 2, C.ENCODING_PCM_16BIT)) == AudioProcessor.AudioFormat.NOT_SET)
        check(!bypass.converts(rate))
    }
    check(bypass.configure(AudioProcessor.AudioFormat(44100, 2, C.ENCODING_PCM_FLOAT)) == AudioProcessor.AudioFormat.NOT_SET)
    check(MixedOutputRateProcessor { false }.configure(AudioProcessor.AudioFormat(44100, 2, C.ENCODING_PCM_16BIT)) == AudioProcessor.AudioFormat.NOT_SET)
    println("native high-resolution, float and unsupported-route bypass OK")
    val pipeline = AudioProcessingPipeline(ImmutableList.of(MixedOutputRateProcessor { true }, SonicAudioProcessor()))
    check(pipeline.configure(AudioProcessor.AudioFormat(44100, 2, C.ENCODING_PCM_16BIT)).sampleRate == 48000)
    pipeline.flush(AudioProcessor.StreamMetadata.DEFAULT)
    val input = ByteBuffer.allocateDirect(44100 * 4).order(ByteOrder.LITTLE_ENDIAN)
    var frames = 0
    var loops = 0
    while (input.hasRemaining()) {
        pipeline.queueInput(input)
        val out = pipeline.output
        frames += out.remaining() / 4
        out.position(out.limit())
        check(++loops < 1000)
    }
    pipeline.queueEndOfStream()
    while (!pipeline.isEnded) {
        val out = pipeline.output
        frames += out.remaining() / 4
        out.position(out.limit())
        check(++loops < 1000)
    }
    check(frames == 48000) { "Media3 pipeline duration incorrect: $frames" }
    pipeline.reset()
    println("Media3 processor chain: 44100 -> 48000 frames, complete EOS")
}

private fun render(processor: MixedOutputRateProcessor, samples: ShortArray, chunks: IntArray): ByteArray {
    val pcm = ByteBuffer.allocateDirect(samples.size * 2).order(ByteOrder.LITTLE_ENDIAN)
    for (sample in samples) pcm.putShort(sample)
    pcm.flip()
    val captured = ByteArrayOutputStream()
    var index = 0
    fun capture() {
        val out = processor.output
        val data = ByteArray(out.remaining())
        out.get(data)
        captured.write(data)
    }
    while (pcm.hasRemaining()) {
        val end = minOf(pcm.limit(), pcm.position() + chunks[index++ % chunks.size] * 2)
        val oldLimit = pcm.limit()
        pcm.limit(end)
        processor.queueInput(pcm)
        check(!pcm.hasRemaining()) { "input not consumed" }
        capture()
        pcm.limit(oldLimit)
    }
    processor.queueEndOfStream()
    capture()
    check(processor.isEnded)
    return captured.toByteArray()
}
