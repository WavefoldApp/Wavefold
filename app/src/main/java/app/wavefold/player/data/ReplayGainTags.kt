package app.wavefold.player.data

import java.util.Locale
import kotlin.math.log10

/**
 * ReplayGain is read from declared file metadata, never guessed by decoding
 * whole tracks. Prefer album gain (preserves mastered relative levels,
 * especially continuous/live albums), otherwise use track gain. Never use a
 * peak from a different gain mode to justify boosting a signal.
 */
internal class ReplayGainTags {
    private var trackGain: Double? = null
    private var albumGain: Double? = null
    private var trackPeak: Double? = null
    private var albumPeak: Double? = null

    fun accept(name: String, raw: String) {
        val key = name.trim().uppercase(Locale.ROOT)
        when (key) {
            "REPLAYGAIN_TRACK_GAIN" -> if (trackGain == null) trackGain = parseGain(raw)
            "REPLAYGAIN_ALBUM_GAIN" -> if (albumGain == null) albumGain = parseGain(raw)
            "REPLAYGAIN_TRACK_PEAK" -> if (trackPeak == null) trackPeak = parsePeak(raw)
            "REPLAYGAIN_ALBUM_PEAK" -> if (albumPeak == null) albumPeak = parsePeak(raw)
        }
    }

    fun gainMb(): Int? {
        val useAlbum = albumGain != null
        val gain = (albumGain ?: trackGain) ?: return null
        // Album peak applies uniformly across an album. If it is missing,
        // do not boost one album track on its own peak while another is
        // attenuated: the mastered relative levels would change at a seam.
        // A reported track peak can still force safety attenuation.
        val peak = if (useAlbum) albumPeak ?: trackPeak else trackPeak
        val bounded = gain.coerceIn(-24.0, if(useAlbum && albumPeak==null) 0.0 else 6.0)
        // 0.985 matches the DSP ceiling. With an unknown peak keep positive
        // gain conservative; the existing peak limiter handles the odd over.
        val capped = if (peak != null) minOf(bounded, 20.0 * log10(0.985 / peak)) else minOf(bounded, 3.0)
        // Round DOWN, not nearest, to avoid exceeding the peak ceiling.
        return kotlin.math.floor(capped * 100.0).toInt().coerceAtLeast(-4800)
    }

    companion object {
        private val number = Regex("[+-]?(?:[0-9]+(?:\\.[0-9]*)?|\\.[0-9]+)")
        private fun parseGain(raw: String): Double? {
            val text = raw.trim().trimStart('\uFEFF').trim().trimEnd('\u0000').trim()
                .removeSuffix("dB").removeSuffix("DB").removeSuffix("db").trim()
            if (text.length !in 1..24 || !number.matches(text)) return null
            return text.toDoubleOrNull()?.takeIf { it.isFinite() && it in -60.0..60.0 }
        }
        private fun parsePeak(raw: String): Double? {
            val text = raw.trim().trimEnd('\u0000').trim()
            if (text.length !in 1..24 || !number.matches(text)) return null
            return text.toDoubleOrNull()?.takeIf { it.isFinite() && it > 0.0 && it <= 100.0 }
        }
    }
}
