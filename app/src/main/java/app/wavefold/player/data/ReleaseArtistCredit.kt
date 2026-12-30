package app.wavefold.player.data

import app.wavefold.player.data.model.ArtistRef

/** Exact credit spans. Do not silently link a different, featured artist. */
internal data class ReleaseArtistSpan(val start: Int, val end: Int, val name: String, val browseId: String?)

internal fun releaseArtistSpans(credit: String, candidates: List<ArtistRef>, allowNameLookup: Boolean): List<ReleaseArtistSpan> {
    val spans = ArrayList<ReleaseArtistSpan>()
    val covered = BooleanArray(credit.length)
    // Longest first keeps an artist named with punctuation intact.
    val refs = candidates.filter { it.name.isNotBlank() && !it.browseId.isNullOrBlank() }
        .groupBy { LocalAdvisoryMatch.key(it.name) }
        .values.mapNotNull { group -> group.distinctBy { it.browseId }.singleOrNull() }
        .sortedByDescending { it.name.length }
    for (ref in refs) {
        val at = credit.indexOf(ref.name,ignoreCase=true)
        val end = at + ref.name.length
        if (at < 0) continue
        val before = credit.substring(0,at).trimEnd().lowercase()
        val after = credit.substring(end).trimStart().lowercase()
        val punctuation = listOf(",", "&", "+", "/")
        val beforeWord = before.substringAfterLast(' ')
        val afterWord = after.substringBefore(' ')
        val startsAtBoundary = before.isEmpty() || punctuation.any(before::endsWith) ||
            beforeWord in setOf("feat.", "feat", "featuring", "ft.", "ft", "x")
        val endsAtBoundary = after.isEmpty() || punctuation.any(after::startsWith) ||
            afterWord in setOf("feat.", "feat", "featuring", "ft.", "ft", "x")
        if (!startsAtBoundary || !endsAtBoundary || (at until end).any { covered[it] }) continue
        spans += ReleaseArtistSpan(at,end,credit.substring(at,end),ref.browseId)
        for (index in at until end) covered[index] = true
    }
    if (allowNameLookup) {
        // A catalogue credit with no link can still be searched by its exact
        // name. Never guess an ID or browse a similarly named artist.
        val parts = credit.split(',')
        var offset = 0
        for (part in parts) {
            val name = part.trim()
            val start = offset + part.indexOfFirst { !it.isWhitespace() }.coerceAtLeast(0)
            val end = start + name.length
            if (name.isNotBlank() && (start until end).none { covered[it] })
                spans += ReleaseArtistSpan(start,end,name,null)
            offset += part.length+1
        }
    }
    return spans.sortedBy { it.start }
}
