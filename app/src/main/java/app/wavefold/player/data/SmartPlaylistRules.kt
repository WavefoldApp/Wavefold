package app.wavefold.player.data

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
