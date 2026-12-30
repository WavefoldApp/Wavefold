package app.wavefold.player.data

import java.util.Locale

/** Local metadata facts; absence is not a genre, release year or quality tier. */
internal data class SmartTrackMetadata(
    val genre: String? = null,
    val year: Int? = null,
    val quality: String? = null,
    val bitrateKbps: Int? = null,
)

internal object SmartMetadataFacts {
    private val yearPattern = Regex("^([0-9]{4})(?:$|[-/T .])")
    fun year(value: String?): Int? = value?.trim()?.let { yearPattern.find(it)?.groupValues?.get(1)?.toIntOrNull() }
        ?.takeIf { it in 1000..2999 }

    fun bitrate(bps: Long?): Int? = bps?.takeIf { it in 1..1_000_000_000L }?.let { ((it + 500) / 1000).coerceAtMost(Int.MAX_VALUE.toLong()).toInt() }

    private val losslessMime = setOf("audio/flac", "audio/x-flac", "audio/alac", "audio/x-alac", "audio/raw",
        "audio/pcm", "audio/x-ape", "audio/ape", "audio/wavpack", "audio/x-dsf", "audio/x-dff", "audio/dsd")
    private val lossyMime = setOf("audio/mpeg", "audio/mp3", "audio/mp4a-latm", "audio/aac", "audio/aac-adts", "audio/x-aac", "audio/aacp",
        "audio/vorbis", "audio/opus", "audio/ac3", "audio/eac3", "audio/eac3-joc", "audio/3gpp", "audio/amr-wb", "audio/amr")

    /** AAC and ALAC can share .m4a; a WAV may contain compressed samples.
     * Do not infer losslessness from these suffixes or a high bitrate alone. */
    fun quality(codecMime: String?, extension: String?, bitrateKbps: Int?, sourceQuality: String? = null): String? {
        val mime = codecMime?.lowercase(Locale.ROOT)
        val ext = extension?.lowercase(Locale.ROOT)
        if (mime in losslessMime) return "LOSSLESS"
        if (mime !in lossyMime && ext in setOf("flac", "dsf", "dff", "ape", "wv")) return "LOSSLESS"
        // A decoded lossy codec cannot become lossless because a source
        // label claimed it was. An ambiguous MP4/ALAC alias also needs real
        // codec evidence, not an old cached quality claim.
        if (mime in lossyMime || ext in setOf("mp3", "aac", "adts", "opus")) {
            return bitrateKbps?.let { if (it >= 256) "HIGH" else "STANDARD" }
                ?: when (sourceQuality?.uppercase(Locale.ROOT)) {"HIGH" -> "HIGH"; "LOW" -> "STANDARD"; else -> null}
        }
        if (ext in LocalAacAlacMetadata.extensions) return null
        if (sourceQuality?.uppercase(Locale.ROOT) in setOf("LOSSLESS", "HI_RES_LOSSLESS")) return "LOSSLESS"
        return when (sourceQuality?.uppercase(Locale.ROOT)) {"HIGH" -> "HIGH"; "LOW" -> "STANDARD"; else -> null}
    }
}
