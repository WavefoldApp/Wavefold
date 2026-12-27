package com.music.bitchord.data

import java.util.Locale

/** Explicit release metadata; never infer a single from one imported track
 * of an incomplete album. Unknown releases remain in Albums. */
internal enum class LocalReleaseKind {
    ALBUM, SINGLE, EP;

    companion object {
        fun fromTag(value: String?): LocalReleaseKind? {
            val words = value?.lowercase(Locale.ROOT)?.split(';', '/', ',')?.map(String::trim).orEmpty()
            return when {
                "single" in words -> SINGLE
                "ep" in words || "extended play" in words -> EP
                "album" in words || "compilation" in words -> ALBUM
                else -> null
            }
        }
        fun fromTitle(title: String?): LocalReleaseKind? {
            val value = title?.trim()?.lowercase(Locale.ROOT) ?: return null
            return when {
                value.endsWith(" - single") || value.endsWith(" (single)") || value.endsWith(" [single]") -> SINGLE
                value.endsWith(" - ep") || value.endsWith(" (ep)") || value.endsWith(" [ep]") -> EP
                else -> null
            }
        }
        /** Only infer a single from complete embedded track-count evidence and a
         * matching release/track title, never from the imported subset size. */
        fun fromTrackCount(trackTitle: String?, releaseTitle: String?, totalTracks: Int?, trackNumber: Int?, discNumber: Int?, totalDiscs: Int?): LocalReleaseKind? {
            if (totalTracks != 1 || (trackNumber ?: 1) != 1 || (discNumber ?: 1) != 1 || (totalDiscs ?: 1) != 1) return null
            fun key(value: String?) = value?.let {
                java.text.Normalizer.normalize(it.trim(), java.text.Normalizer.Form.NFKC)
                    .lowercase(Locale.ROOT).replace(Regex("\\s+"), " ")
                    .takeIf(String::isNotBlank)
            }
            val title = key(trackTitle) ?: return null
            return SINGLE.takeIf { title == key(releaseTitle) }
        }

        fun resolve(trackTitle: String?, releaseTitle: String?, declared: String?, storedKind: String?,
                    totalTracks: Int?, trackNumber: Int?, discNumber: Int?, totalDiscs: Int?): LocalReleaseKind? =
            stored(declared) ?: fromTitle(releaseTitle) ?: stored(storedKind)
                ?: fromTrackCount(trackTitle, releaseTitle, totalTracks, trackNumber, discNumber, totalDiscs)

        fun fromCardSubtitle(subtitle: String): LocalReleaseKind? =
            subtitle.split('•', '·').firstNotNullOfOrNull { fromTag(it.trim()) }
        fun stored(value: String?): LocalReleaseKind? = entries.firstOrNull { it.name == value }
    }
}
