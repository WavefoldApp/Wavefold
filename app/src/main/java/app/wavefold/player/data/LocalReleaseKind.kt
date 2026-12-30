package app.wavefold.player.data

import app.wavefold.player.data.model.Song
import java.text.Normalizer
import java.util.Locale

/** Release type is a property of the entire edition, not its imported subset.
 * Declared file tags and title markers take precedence over numerical guesses. */
internal enum class LocalReleaseKind {
    ALBUM, SINGLE, EP;

    companion object {
        private val whitespace = Regex("\\s+")
        private fun normalized(raw: String?) = raw?.let {
            Normalizer.normalize(it.trim(), Normalizer.Form.NFKC)
                .lowercase(Locale.ROOT).replace(whitespace, " ")
        }.orEmpty()
        private val suffix = Regex("""(?:\s*[-–—−]\s*|\s*[\[(]\s*)(single|ep|e\.p\.|extended play|album|lp)\s*[\])]?$""")

        fun fromTag(value: String?): LocalReleaseKind? {
            val words = normalized(value).split(';', '/', ',', '|', '\u0000').map(String::trim)
            val primary = words.mapNotNull {
                when (it) {
                    "single" -> SINGLE
                    "ep", "e.p.", "extended play" -> EP
                    "album", "lp", "long play" -> ALBUM
                    else -> null
                }
            }.distinct()
            // A secondary type such as soundtrack does not change the primary;
            // incompatible primary tags cannot be resolved by field order.
            return primary.singleOrNull() ?: ALBUM.takeIf { primary.isEmpty() && "compilation" in words }
        }

        fun fromTitle(title: String?): LocalReleaseKind? =
            suffix.find(normalized(title))?.groupValues?.getOrNull(1)?.let(::fromTag)

        fun durationSeconds(text: String?): Int? {
            val parts = text?.trim()?.split(':') ?: return null
            if (parts.size !in 2..3 || parts.drop(1).any { it.length != 2 }) return null
            val nums = parts.map { it.toIntOrNull()?.takeIf { n -> n >= 0 } ?: return null }
            if (nums.drop(1).any { it >= 60 } || nums.first() > 24*60) return null
            val seconds=nums.fold(0L) { total, n -> total*60+n }
            return seconds.takeIf { it in 1..86_400 }?.toInt()
        }

        /** Strong one-file evidence. For short multitrack releases, use the
         * full edition's durations and positions, never the number imported. */
        fun fromTrackCount(trackTitle: String?, releaseTitle: String?, totalTracks: Int?, trackNumber: Int?, discNumber: Int?, totalDiscs: Int?, durationText: String? = null): LocalReleaseKind? {
            val total = totalTracks?.takeIf { it in 1..100_000 }
            if (totalDiscs?.let { it > 1 } == true || discNumber?.let { it > 1 } == true || trackNumber?.let { it >= 7 } == true) return ALBUM
            if (total == null || (trackNumber ?: 1) !in 1..total) return null
            if (total >= 7) return ALBUM
            if (total != 1) return null
            val duration = durationSeconds(durationText)
            if (duration != null) return when {
                duration > 30*60 -> ALBUM
                duration >= 10*60 -> EP
                else -> SINGLE
            }
            // Without a duration, require matching titles for an inferred single.
            return SINGLE.takeIf { normalized(trackTitle).isNotBlank() && normalized(trackTitle) == normalized(releaseTitle) }
        }

        fun resolve(trackTitle: String?, releaseTitle: String?, declared: String?, storedKind: String?,
                    totalTracks: Int?, trackNumber: Int?, discNumber: Int?, totalDiscs: Int?, durationText: String? = null): LocalReleaseKind? =
            stored(declared) ?: fromTitle(releaseTitle)
            ?: fromTrackCount(trackTitle, releaseTitle, totalTracks, trackNumber, discNumber, totalDiscs, durationText)
            ?: stored(storedKind)

        /** Shared by the artist profile, picker, local releases and discography.
         * For untyped editions, numerical inference requires declared totals
         * and a complete set of unique positions, with all durations present.
         * Unknown or partial releases remain albums unless stronger evidence exists.
         */
        fun classifyRelease(songs: List<Song>): LocalReleaseKind {
            if (songs.isEmpty()) return ALBUM
            val declarations = songs.mapNotNull { stored(it.localDeclaredReleaseType) }.distinct()
            declarations.singleOrNull()?.let { return it }
            val titleKind = songs.mapNotNull { fromTitle(it.albumName) }.distinct().singleOrNull()
            titleKind?.let { return it }
            songs.mapNotNull { stored(it.localCatalogueReleaseType) }.distinct().singleOrNull()?.let { return it }
            val unique = songs.distinctBy { it.localPath ?: it.localUri ?: it.videoId }
            val totals = unique.mapNotNull { it.localReleaseTotalTracks?.takeIf { n -> n > 0 } }.distinct()
            if (unique.any { (it.localReleaseTotalDiscs ?: 1) > 1 || (it.discNumber ?: 1) > 1 || (it.trackNumber ?: 0) >= 7 } ||
                totals.any { it >= 7 } || unique.size >= 7) return ALBUM
            // Four distinct tracks cannot be a single by the fallback rule.
            // Explicit tags above still win for official exceptions.
            val total = totals.singleOrNull()
            if (total != null && total in 1..6 && unique.size == total &&
                unique.mapNotNull { it.trackNumber }.toSet() == (1..total).toSet()) {
                val times = unique.map { durationSeconds(it.durationText) }
                if (times.all { it != null }) {
                    val seconds = times.filterNotNull()
                    val sum = seconds.sum()
                    return when {
                        sum > 30*60 -> ALBUM
                        total <= 3 && seconds.all { it < 10*60 } -> SINGLE
                        else -> EP
                    }
                }
            }
            // A cached catalogue match can be useful when evidence is incomplete,
            // but must not turn a multitrack release with contradictory totals
            // into a single. Prefer consensus only, never a random row.
            val cached = unique.mapNotNull { stored(it.localReleaseType) }.distinct().singleOrNull()
            if (cached == SINGLE && (unique.size >= 4 || (total ?: 0) >= 4)) return ALBUM
            return cached ?: ALBUM
        }

        /** Evidence tied to the edition, not a stale per-track inference. */
        fun authoritative(song: Song): LocalReleaseKind? =
            stored(song.localDeclaredReleaseType) ?: fromTitle(song.albumName)
            ?: stored(song.localCatalogueReleaseType)

        fun effective(song: Song): LocalReleaseKind? =
            authoritative(song)
            ?: fromTrackCount(song.title, song.albumName, song.localReleaseTotalTracks, song.trackNumber,
                song.discNumber, song.localReleaseTotalDiscs, song.durationText)
            ?: stored(song.localReleaseType)

        fun fromCardSubtitle(subtitle: String): LocalReleaseKind? =
            subtitle.split('•', '·').firstNotNullOfOrNull { fromTag(it.trim()) }
        fun stored(value: String?): LocalReleaseKind? = entries.firstOrNull { it.name.equals(value,ignoreCase = true) }
    }
}
