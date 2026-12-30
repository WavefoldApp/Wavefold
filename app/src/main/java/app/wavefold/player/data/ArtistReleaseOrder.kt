package app.wavefold.player.data

import app.wavefold.player.data.model.ShelfItem

/** Chronological ordering for artist-profile shelves only. The local folder's
 * artist/discography track ordering is independent and remains unchanged. */
internal object ArtistReleaseOrder {
    private val numericDate = Regex("""^(?:19|20)\d{2}(?:[-/.]\d{1,2}(?:[-/.]\d{1,2})?)?$""")
    private val trailingDate = Regex("""(?:^|\s)((?:19|20)\d{2}(?:[-/.]\d{1,2}(?:[-/.]\d{1,2})?)?)$""")

    fun isRelease(item: ShelfItem): Boolean {
        val id = item.browseId ?: return false
        return id.startsWith("MPRE") || id.startsWith("VLOLAK") || id.startsWith("OLAK")
    }

    // The catalogue usually supplies only a year in the card subtitle; use
    // a precise date if present, and preserve source order for equal dates
    // without guessing from the title or the date the file was saved.
    fun dateFromSubtitle(subtitle: String): String? {
        val tokens = subtitle.split('•', '·', '|').map(String::trim)
        val explicit = tokens.asReversed().firstNotNullOfOrNull {
            it.takeIf(numericDate::matches)?.let(LocalReleaseDates::normalize)
        }
        if (explicit != null) return explicit
        return trailingDate.find(subtitle.trim())?.groupValues?.get(1)?.let(LocalReleaseDates::normalize)
    }

    fun newestFirst(items: List<ShelfItem>): List<ShelfItem> = items
        .map { it to dateFromSubtitle(it.subtitle) }
        .sortedWith(compareBy<Pair<ShelfItem,String?>> { it.second == null }.thenByDescending { it.second })
        .map { it.first }
}
