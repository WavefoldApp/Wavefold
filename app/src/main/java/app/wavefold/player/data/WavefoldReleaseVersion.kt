package app.wavefold.player.data

/** Numeric versions for the three independent public release channels. */
internal data class WavefoldReleaseVersion(
    val major: Long,
    val minor: Long,
    val patch: Long,
    val kind: Kind,
    val sequence: Long,
) : Comparable<WavefoldReleaseVersion> {
    enum class Kind { PREVIEW, EXPERIMENTAL, BETA, STABLE }

    fun sameBase(other: WavefoldReleaseVersion) = major == other.major && minor == other.minor && patch == other.patch

    override fun compareTo(other: WavefoldReleaseVersion): Int = compareValuesBy(this, other,
        { it.major }, { it.minor }, { it.patch }, { it.kind.ordinal }, { it.sequence })

    companion object {
        private val publicVersion = Regex("(0|[1-9][0-9]*)\\.(0|[1-9][0-9]*)\\.(0|[1-9][0-9]*)(?:-(beta(?:\\.[1-9][0-9]*)?|redesign\\.[1-9][0-9]*))?")
        private val legacyVersion = Regex("(0|[1-9][0-9]*)\\.(0|[1-9][0-9]*)\\.(0|[1-9][0-9]*)-(preview|beta[1-9][0-9]*)")

        fun parse(raw: String, allowLegacy: Boolean = false): WavefoldReleaseVersion? {
            val match = publicVersion.matchEntire(raw) ?: (if (allowLegacy) legacyVersion.matchEntire(raw) else null) ?: return null
            val major = match.groupValues[1].toLongOrNull() ?: return null
            val minor = match.groupValues[2].toLongOrNull() ?: return null
            val patch = match.groupValues[3].toLongOrNull() ?: return null
            val suffix = match.groupValues[4]
            val kind = when {
                suffix.isEmpty() -> Kind.STABLE
                suffix.startsWith("redesign.") -> Kind.EXPERIMENTAL
                suffix.startsWith("beta") -> Kind.BETA
                else -> Kind.PREVIEW
            }
            val digits = when (kind) {
                Kind.EXPERIMENTAL -> suffix.substringAfter('.')
                Kind.BETA -> suffix.removePrefix("beta").removePrefix(".")
                else -> ""
            }
            val sequence = if (digits.isEmpty()) 0L else digits.toLongOrNull() ?: return null
            return WavefoldReleaseVersion(major, minor, patch, kind, sequence)
        }
    }
}
