package app.wavefold.player.data.discord

/** Only user-facing track metadata, never a media URI, local path or library ID. */
internal data class WavefoldDiscordPayload(
    val title: String,
    val artist: String,
    val quality: String,
    val startMillis: Long,
    val endMillis: Long,
    val leadWithTitle: Boolean,
    val projectLink: Boolean,
) {
    companion object {
        private fun label(value: String, fallback: String): String {
            val clean = value.trim().filterNot { it.isISOControl() }
            val looksPrivate = clean.startsWith("/") || clean.startsWith("content://", true) ||
                clean.startsWith("file://", true) || Regex("^[A-Za-z]:[\\\\/]").containsMatchIn(clean)
            val safe = if (clean.isBlank() || looksPrivate) fallback else clean
            val length = safe.codePointCount(0, safe.length)
            return if (length <= 120) safe else safe.substring(0, safe.offsetByCodePoints(0, 119)) + "…"
        }

        fun from(
            title: String, artist: String, quality: String?, positionMillis: Long, durationMillis: Long,
            speed: Float, nowMillis: Long, leadWithTitle: Boolean, projectLink: Boolean,
        ): WavefoldDiscordPayload {
            val valid = durationMillis in 1..(7L * 24 * 60 * 60 * 1000) &&
                speed.isFinite() && speed in 0.1f..8f && nowMillis > 0
            val position = if (valid) positionMillis.coerceIn(0L, durationMillis) else 0L
            val elapsed = if (valid) (position / speed.toDouble()).toLong() else 0
            val remaining = if (valid) ((durationMillis - position) / speed.toDouble()).toLong() else 0
            val safeStart = if (valid) (nowMillis - elapsed).coerceAtLeast(1L) else 0L
            val safeEnd = if (valid) nowMillis + remaining else 0L
            return WavefoldDiscordPayload(
                label(title, "Wavefold"), label(artist, "Wavefold"),
                quality?.let { label(it, "") }.orEmpty(),
                safeStart, safeEnd, leadWithTitle, projectLink,
            )
        }
    }
}
