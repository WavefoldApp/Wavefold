package app.wavefold.player.data

import app.wavefold.player.data.model.Song
import java.text.Normalizer

/**
 * Conservative offline fallback for a query with no literal title/artist/album
 * matches. Accent folding and at most one misspelling (including a swap) preserve
 * the existing substring search instead of changing its normal result order.
 * No edit-distance matrices, catalog-wide normalization cache or network.
 */
internal class LocalTypoQuery private constructor(
    private val query: String,
    private val tokens: List<String>,
) {
    private val minimumTokenLength = (tokens.sumOf(String::length) - 1).coerceAtLeast(0)
    fun score(song: Song): Int {
        val title = score(song.title)
        if (title == FOLDED) return title
        val artist = score(song.artist)
        if (artist == FOLDED) return artist
        return maxOf(title, artist, score(song.albumName))
    }

    internal fun score(value: String?): Int {
        if (value.isNullOrEmpty()) return NONE
        val text = foldLatin(value)
        if (text.contains(query, ignoreCase = true)) return FOLDED
        if (tokens.isEmpty() || text.length < minimumTokenLength) return NONE
        // Try the first query word at each word boundary, then the remaining
        // words in order. Budget one edit for the entire phrase, not each word.
        var start = 0
        while (start < text.length) {
            while (start < text.length && !text[start].isLetterOrDigit()) start++
            if (start == text.length) break
            val wordStart = start
            while (start < text.length && text[start].isLetterOrDigit()) start++
            var left = wordStart
            var right = start
            var edits = 0
            var matched = true
            for ((index, target) in tokens.withIndex()) {
                if (index > 0) {
                    left = right
                    while (left < text.length && !text[left].isLetterOrDigit()) left++
                    right = left
                    while (right < text.length && text[right].isLetterOrDigit()) right++
                }
                val remaining = right - left
                val edit = editCost(text, left, remaining, target)
                if (edit > 1 || (edit != 0 && (target.length < 4 || target.none(Char::isLetter)))) {
                    matched = false; break
                }
                edits += edit
                if (edits > 1) { matched = false; break }
            }
            if (matched) return TYPO
        }
        return NONE
    }

    companion object {
        const val NONE = 0
        const val TYPO = 1
        const val FOLDED = 2
        // Small terms are meaningfully different with one changed letter. Only
        // accents are folded for those terms; no fuzzy one-to-three-letter hits.
        private const val MAX_QUERY_LENGTH = 96
        fun create(raw: String): LocalTypoQuery? {
            if (raw.isBlank() || raw.length > MAX_QUERY_LENGTH) return null
            val query = foldLatin(raw.trim())
            if (query.isEmpty() || query.none(Char::isLetter)) return null
            val tokens = ArrayList<String>(6)
            var start = 0
            while (start < query.length) {
                while (start < query.length && !query[start].isLetterOrDigit()) start++
                val from = start
                while (start < query.length && query[start].isLetterOrDigit()) start++
                if (start > from) tokens.add(query.substring(from, start))
                if (tokens.size > 6) return LocalTypoQuery(query, emptyList())
            }
            return LocalTypoQuery(query, tokens.takeIf { it.any { word -> word.length >= 4 && word.any(Char::isLetter) } }.orEmpty())
        }

        /** Strip only Latin combining marks. Preserve accents essential to
         * other writing systems. Most local tags are ASCII: the fast path
         * returns the original string without allocating or normalizing it. */
        private fun foldLatin(text: String): String {
            if (text.all { it.code < 128 }) return text
            val decomposed = Normalizer.normalize(text, Normalizer.Form.NFD)
            val folded = StringBuilder(decomposed.length)
            var latin = false
            for (char in decomposed) {
                val category = Character.getType(char)
                val mark = category == Character.NON_SPACING_MARK.toInt() ||
                    category == Character.COMBINING_SPACING_MARK.toInt() ||
                    category == Character.ENCLOSING_MARK.toInt()
                if (!mark) latin = Character.UnicodeScript.of(char.code) == Character.UnicodeScript.LATIN
                if (!mark || !latin) folded.append(char)
            }
            // Return NFC to preserve non-Latin canonical spelling.
            return Normalizer.normalize(folded, Normalizer.Form.NFC)
        }

        private fun same(a: Char, b: Char) = a.equals(b, ignoreCase = true)

        /** Full token, not substring, in O(length) and constant memory.
         * 2 means farther than one edit. Adjacent transposition counts as one. */
        private fun editCost(text: String, start: Int, length: Int, target: String): Int {
            if (length == 0 || kotlin.math.abs(length - target.length) > 1) return 2
            val end = start + length
            var i = start
            var j = 0
            while (i < end && j < target.length && same(text[i], target[j])) { i++; j++ }
            if (i == end || j == target.length) return (end - i) + (target.length - j)
            if (length == target.length) {
                // Either one changed letter or two adjacent letters exchanged.
                if (i + 1 < end && j + 1 < target.length && same(text[i], target[j+1]) &&
                    same(text[i+1], target[j])) { i += 2; j += 2 }
                else { i++; j++ }
            } else if (length > target.length) i++ else j++
            while (i < end && j < target.length && same(text[i], target[j])) { i++; j++ }
            return if (i == end && j == target.length) 1 else 2
        }
    }
}
