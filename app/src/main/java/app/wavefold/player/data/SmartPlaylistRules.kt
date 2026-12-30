package app.wavefold.player.data

import java.text.Normalizer
import java.util.Locale

/** All enabled conditions must match. Missing tags never become a positive match. */
internal data class SmartPlaylistRules(
    val artist: String = "",
    val genre: String = "",
    val yearStart: Int? = null,
    val yearEnd: Int? = null,
    val quality: SmartQuality? = null,
    val minPlays: Long? = null,
    val maxPlays: Long? = null,
    val frequencyWindow: SmartFrequencyWindow = SmartFrequencyWindow.ALL,
) {
    val needsFrequency: Boolean get() = minPlays != null || maxPlays != null
    val needsYear: Boolean get() = yearStart != null || yearEnd != null
    val hasConditions: Boolean get() = artist.isNotBlank() || genre.isNotBlank() ||
        needsYear || quality != null || needsFrequency
    fun isValid(): Boolean =
        artist.length <= 120 && genre.length <= 120 &&
        (yearStart == null || yearStart in 1000..9999) &&
        (yearEnd == null || yearEnd in 1000..9999) &&
        (yearStart == null || yearEnd == null || yearStart <= yearEnd) &&
        (minPlays == null || minPlays in 0..1_000_000) &&
        (maxPlays == null || maxPlays in 0..1_000_000) &&
        (minPlays == null || maxPlays == null || minPlays <= maxPlays) && hasConditions
}

internal enum class SmartQuality { LOSSLESS, HIGH, STANDARD }
internal enum class SmartFrequencyWindow { ALL, MONTH, FORTNIGHT }

internal data class SmartListenCounts(val all: Long = 0, val month: Long = 0, val fortnight: Long = 0) {
    fun inWindow(window: SmartFrequencyWindow): Long = when (window) {
        SmartFrequencyWindow.ALL -> all
        SmartFrequencyWindow.MONTH -> month
        SmartFrequencyWindow.FORTNIGHT -> fortnight
    }
}

internal object SmartPlaylistMatcher {
    private val accents = Regex("\\p{M}+")
    fun normalize(value: String): String = Normalizer.normalize(value.trim(), Normalizer.Form.NFD)
        .replace(accents, "").lowercase(Locale.ROOT)

    fun yearOf(value: String?): Int? =
        value?.trim()?.take(4)?.toIntOrNull()?.takeIf { it in 1000..9999 }

    /** Compile user-entered text once, not for every track in a large catalogue. */
    fun compile(rule: SmartPlaylistRules) = CompiledRule(rule, normalize(rule.artist), normalize(rule.genre))

    internal class CompiledRule(
        private val rule: SmartPlaylistRules,
        private val artist: String,
        private val genre: String,
    ) {
        private fun matchesYear(year: Int): Boolean =
            (rule.yearStart == null || year >= rule.yearStart) && (rule.yearEnd == null || year <= rule.yearEnd)

        /** Reject cheap non-matches before opening any media file. */
        fun mayMatch(artistByline: String, knownYear: Int?, counts: SmartListenCounts): Boolean {
            if (artist.isNotEmpty() && !artistByline.contains(artist)) return false
            if (knownYear != null && !matchesYear(knownYear)) return false
            if (rule.needsFrequency) {
                val plays = counts.inWindow(rule.frequencyWindow)
                if (rule.minPlays != null && plays < rule.minPlays) return false
                if (rule.maxPlays != null && plays > rule.maxPlays) return false
            }
            return true
        }

        val needsArtist: Boolean get() = artist.isNotEmpty()

        fun requiresMetadata(knownYear: Int?): Boolean =
            genre.isNotEmpty() || rule.quality != null || (rule.needsYear && knownYear == null)

        fun matchesMetadata(knownYear: Int?, fileYear: Int?, normalizedGenre: String?, quality: String?): Boolean {
            if (rule.needsYear && (knownYear ?: fileYear)?.let(::matchesYear) != true) return false
            if (genre.isNotEmpty() && normalizedGenre?.contains(genre) != true) return false
            if (rule.quality != null && quality != rule.quality.name) return false
            return true
        }
    }
}
