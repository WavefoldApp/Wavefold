package app.wavefold.player.playback.audio

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import app.wavefold.player.playback.audio.bitperfect.DacFormatConverter
import java.nio.ByteBuffer

/**
 * The ordinary 16-bit Android mixer path prefers 48 kHz on compatible
 * phone/wired outputs. Never downsample higher-rate sources, change the
 * exclusive DAC path, or alter compressed passthrough/float streams.
 *
 * Media3 owns trimming, draining, seeking, playback speed and timestamps.
 * This processor runs after its gapless trimmer and before silence/Sonic.
 * The existing band-limited polyphase DAC converter carries fractional
 * phase across chunks and drains the last samples at end-of-stream.
 */
@androidx.annotation.OptIn(UnstableApi::class)
internal class MixedOutputRateProcessor(
    private val supports48k: () -> Boolean,
) : BaseAudioProcessor() {
    private var converter: DacFormatConverter? = null
    private var converterRate = 0
    private var converterChannels = 0
    private var configuredInputRate = 0
    private var configuredConversion = false

    fun converts(inputRate: Int): Boolean =
        configuredConversion && configuredInputRate == inputRate

    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
        val rate = inputAudioFormat.sampleRate
        configuredInputRate = rate
        configuredConversion = inputAudioFormat.encoding == C.ENCODING_PCM_16BIT &&
            targetRate(rate, supports48k()) != rate
        return if (configuredConversion) {
            AudioProcessor.AudioFormat(TARGET_RATE, inputAudioFormat.channelCount, C.ENCODING_PCM_16BIT)
        } else AudioProcessor.AudioFormat.NOT_SET
    }

    override fun onFlush(streamMetadata: AudioProcessor.StreamMetadata) {
        val rate = inputAudioFormat.sampleRate
        val channels = inputAudioFormat.channelCount
        if (outputAudioFormat.sampleRate != TARGET_RATE || rate !in MIN_RATE until TARGET_RATE ||
            channels <= 0 || inputAudioFormat.encoding != C.ENCODING_PCM_16BIT
        ) {
            converter = null
            return
        }
        if (converter == null || converterRate != rate || converterChannels != channels) {
            converter = DacFormatConverter(C.ENCODING_PCM_16BIT, channels, rate, TARGET_RATE, 16, 16)
            converterRate = rate
            converterChannels = channels
        } else converter?.reset()
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val current = checkNotNull(converter)
        val frameBytes = inputAudioFormat.bytesPerFrame
        val inputFrames = inputBuffer.remaining() / frameBytes
        // The phase carried over from the preceding block needs at most one
        // additional output frame. A few spare frames cover integer rounding.
        val maxFrames = (inputFrames.toLong() * TARGET_RATE / converterRate + 4).toInt()
        val output = replaceOutputBuffer(maxFrames * frameBytes)
        current.process(inputBuffer, output)
        output.flip()
    }

    override fun onQueueEndOfStream() {
        val current = converter ?: return
        // Filter lookahead is 64 input frames for upsampling. Reserve space
        // for all remaining output, including its fractional final frame.
        val maxFrames = (128L * TARGET_RATE / converterRate + 4).toInt()
        val output = replaceOutputBuffer(maxFrames * inputAudioFormat.bytesPerFrame)
        check(current.drain(output)) { "Insufficient SRC drain buffer" }
        output.flip()
    }

    override fun onReset() {
        converter = null
        converterRate = 0
        converterChannels = 0
        configuredInputRate = 0
        configuredConversion = false
    }

    companion object {
        const val TARGET_RATE = 48_000
        private const val MIN_RATE = 8_000

        fun targetRate(sourceRate: Int, supports48k: Boolean): Int =
            if (supports48k && sourceRate in MIN_RATE until TARGET_RATE &&
                DacFormatConverter.canResample(sourceRate, TARGET_RATE)
            ) TARGET_RATE else sourceRate
    }
}
