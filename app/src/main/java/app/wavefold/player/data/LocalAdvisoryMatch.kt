package app.wavefold.player.data

import java.text.Normalizer
import java.util.Locale
import kotlin.math.abs

/** Metadata only. Do not strip version names, such as (Clean), (Live), (Remix). */
internal object LocalAdvisoryMatch {
    data class Identity(val title: String, val artist: String, val album: String, val seconds: Int)
    data class Candidate(val identity: Identity, val track: Boolean?, val release: Boolean?, val releaseKind: String? = null, val cleaned: Boolean = false)
    data class Rating(val track: Boolean?, val release: Boolean?, val releaseKind: String? = null, val inferred: Boolean = false)
    data class Artist(val name: String, val id: Long)
    data class Album(val title: String,val artist: String,val id: Long,val explicit:Boolean?=null)
    data class Query(val term: String, val limit: Int, val attribute: String? = null)
    /** A single release lookup can classify an entire album; a large artist
     * collection can be covered by one artist-term query, then exact fallback. */
    fun fastQuery(artist: String, album: String, targets: List<Identity>): Query {
        val oneRelease = targets.map { it.album }.distinct().size == 1
        return if (oneRelease) Query(listOf(artist,album).filter { it.isNotBlank() }.distinct().joinToString(" "),100)
        else Query(artist,200,"artistTerm")
    }
    private val whitespace = Regex("\\s+")
    fun artistId(name: String, candidates: List<Artist>): Long? =
        candidates.filter { key(it.name) == key(name) && it.id > 0 }
            .map { it.id }.distinct().singleOrNull()

    fun key(value: String): String = Normalizer.normalize(value.trim(), Normalizer.Form.NFKC)
        .lowercase(Locale.ROOT).replace(whitespace, " ")
    fun albumKey(value: String): String = key(value).removeSuffix(" - single").removeSuffix(" - ep").trim()
    fun seconds(text: String?): Int? {
        val values = text?.split(':')?.map { it.toIntOrNull() ?: return null } ?: return null
        if (values.size !in 2..3 || values.any { it < 0 } || values.drop(1).any { it >= 60 }) return null
        return values.fold(0L) { a, b -> a * 60 + b }.takeIf { it in 1..86400 }?.toInt()
    }
    fun identity(title: String, artist: String, album: String?, time: String?): Identity? {
        val duration = seconds(time) ?: return null
        if (title.isBlank() || artist.isBlank() || key(artist) in setOf("unknown artist","<unknown>","artista desconhecido")) return null
        return Identity(key(title), key(artist), albumKey(album.orEmpty()), duration)
    }
    fun rating(raw: String?): Boolean? = when (raw?.trim()?.lowercase(Locale.ROOT)) {
        "explicit" -> true
        "cleaned", "notexplicit", "clean" -> false
        else -> null
    }
    // Typography differs across taggers and storefronts. Normalize only
    // punctuation/whitespace equivalents, retaining all version markers.
    private fun textKey(value: String): String = key(value)
        .replace('’', '\'').replace('‘', '\'')
        .replace('“', '"').replace('”', '"')
        .replace('–', '-').replace('—', '-').replace('‑', '-')
        .replace("…", "...").replace(Regex("\\s*-\\s*"), "-")
    private fun releaseKey(value: String): String = textKey(value)
        .replace(Regex("(?i)(?:-(?:single|ep)|[ (\\[]+(?:single|ep)[)\\]]+)$"), "").trim()
    private val creditSeparator = Regex("(?i)\\s*(?:,|;|\\u0000|\\s+(?:feat\\.?|ft\\.?|featuring|&|and|x|×|with)\\s+)\\s*")
    private fun credits(value: String): List<String> = textKey(value).split(creditSeparator).filter { it.isNotBlank() }
    fun leadArtist(value: String): String = value.split(creditSeparator).firstOrNull()?.trim().orEmpty()
    private val titleFeature = Regex("(?i)\\s*[\\(\\[]\\s*(?:feat\\.?|ft\\.?|featuring)\\s+([^\\)\\]]+)\\s*[\\)\\]]$")
    private fun feature(id: Identity) = titleFeature.find(textKey(id.title.replace(ratingQualifier,"")))
    private fun combinedCredits(id: Identity): List<String> =
        (credits(id.artist) + feature(id)?.groupValues?.get(1)?.let(::credits).orEmpty()).distinct()
    // Catalogue credits often put a guest only in the separate contributor
    // fields, while downloaded files put everyone in the artist tag. Permit
    // an omitted guest only with an exact known release and duration; never
    // accept two contradictory guest lists.
    private fun compactCredit(value: String) = value.filterNot { it.isWhitespace() }
    private fun artistMatches(a: Identity,b: Identity): Boolean {
        val left=combinedCredits(a).map(::compactCredit)
        val right=combinedCredits(b).map(::compactCredit)
        if (left.isEmpty() || right.isEmpty() || left.first()!=right.first()) return false
        if (left.toSet()==right.toSet()) return true
        return a.album.isNotBlank() && b.album.isNotBlank() &&
            (left.containsAll(right) || right.containsAll(left)) && abs(a.seconds-b.seconds)<=2
    }
    private data class ReleaseTrack(val title: String,val album: String)
    private val ratingQualifier=Regex("(?i)\\s*(?:[\\(\\[]\\s*(?:explicit(?: version)?|clean(?: version| edit)?|censored|edited version)\\s*[\\)\\]]| - (?:explicit(?: version)?|clean(?: version| edit)?|censored))$")
    private fun trackKey(id: Identity) = ReleaseTrack(textKey(id.title.replace(ratingQualifier,"")).replace(titleFeature,"").trim(),
        releaseKey(id.album.replace(ratingQualifier,"")))
    fun searchTitle(value: String): String = value.replace(ratingQualifier,"").replace(titleFeature,"").trim()
    fun albumIds(title: String, artist: String, rows: List<Album>): List<Long> {
        if (title.isBlank()) return emptyList()
        val ids=rows.filter { it.id>0 && releaseKey(it.title.replace(ratingQualifier,""))==releaseKey(title.replace(ratingQualifier,"")) &&
            credits(it.artist)==credits(artist) }.map { it.id }.distinct()
        // Don't guess among many same-named versions.
        return ids.takeIf { it.size<=2 }.orEmpty()
    }
    /** Album search may return multiple reissues with the same displayed
     * name. Fetch a bounded set, prioritizing explicit originals rather than
     * rejecting the entire release. Each returned track must still pass the
     * exact title, release, credit and duration comparison. */
    fun albumIdsForLookup(title:String,artist:String,rows:List<Album>):List<Long> {
        if(title.isBlank())return emptyList()
        val qualifier=versionRating(title)
        val release=releaseKey(title.replace(ratingQualifier,""))
        val wanted=credits(artist).map(::compactCredit)
        return rows.filter { row ->
            row.id>0 && releaseKey(row.title.replace(ratingQualifier,""))==release &&
                credits(row.artist).map(::compactCredit)==wanted &&
                (qualifier==null || row.explicit==null || row.explicit==qualifier)
        }.sortedByDescending { when(it.explicit){true->2;null->1;false->0} }
            .distinctBy { it.id }.take(4).map { it.id }
    }
    private fun versionRating(value: String): Boolean? {
        val qualifier=ratingQualifier.find(value)?.value ?: return null
        return qualifier.contains("explicit",ignoreCase=true)
    }
    /** An indexed candidate set is built once per response, not for every track. */
    class Index(candidates: List<Candidate>) {
        private val indexed = candidates.groupBy { trackKey(it.identity) }
        private val byTitle = candidates.groupBy { trackKey(it.identity).title }
        fun match(local: Identity, preferOriginal: Boolean = false, exactEdition: Boolean = false): Rating? {
            val albumMissing = local.album.isBlank()
            val pool = if (albumMissing) byTitle[trackKey(local).title] else indexed[trackKey(local)]
            val qualifier = versionRating(local.title)
            val releaseQualifier = versionRating(local.album)
            fun censored(row: Candidate) = row.cleaned || versionRating(row.identity.title)==false
            val matches = pool.orEmpty().filter {
                artistMatches(it.identity,local) && abs(it.identity.seconds-local.seconds)<=(if(albumMissing) 1 else 2) &&
                    !(censored(it) && it.track==true) &&
                    (releaseQualifier==null || releaseQualifier==it.release) &&
                    when(qualifier) {
                        true -> !censored(it) && it.track==true
                        false -> it.track==false
                        null -> true
                    }
            }
            if (matches.isEmpty()) return null
            // Unknown or contradictory candidates cannot establish a rating.
            fun agree(values: List<Boolean?>): Boolean? = values.distinct().singleOrNull()
            // A clean substitute with an unqualified title does not prove
            // the user's recording is clean, even if durations agree.
            val original = matches.filter { it.track==true && !censored(it) }
            // Some catalogues label songs in their sanitized album as
            // notExplicit rather than cleaned. Only treat them as alternate
            // editions when an explicit match on the same release exists.
            fun alternateClean(row:Candidate)=censored(row) ||
                (row.track==false && row.release==false && original.any { it.release==true })
            val cleaned = matches.filter(::alternateClean)
            val useOriginal = preferOriginal && qualifier==null && releaseQualifier!=false && original.isNotEmpty() && cleaned.isNotEmpty() &&
                matches.all { it.track==true || it.track==null || alternateClean(it) }
            val selected = if (useOriginal) original else matches
            val agreed = agree(selected.map { if (censored(it) && !exactEdition && qualifier!=false && releaseQualifier!=false) null else it.track })
            val track = if (albumMissing && agreed == false && qualifier!=false && !exactEdition) null else agreed
            val release = if (albumMissing) null else agree(selected.map { it.release })
            val kind = if (albumMissing) null else selected.map { it.releaseKind }.distinct().singleOrNull()
            return Rating(track,release,kind,inferred=useOriginal).takeIf { it.track != null || it.release != null || it.releaseKind != null }
        }
        fun relevant(targets: List<Identity>): List<Candidate> =
            targets.map(::trackKey).distinct().flatMap { if (it.album.isBlank()) byTitle[it.title].orEmpty() else indexed[it].orEmpty() }.distinct()
    }
    /** Three-pass scan, independent of file count. Confirmed and unresolved
     * results are each validated at most once per process (session marker is
     * persisted so evicting a RAM entry cannot restart the lookup). */
    fun needsLookup(exists:Boolean,completed:Boolean,attempted:Boolean,onlyNew:Boolean,revalidate:Boolean):Boolean =
        when {
            attempted -> false
            revalidate -> exists && completed
            onlyNew -> !exists
            else -> !exists || !completed
        }
    /** A negative from a broad search can be the sanitized edition.
     * Check it again through the release/artist/region lookup before caching. */
    fun conclusiveEarly(rating:Rating?):Boolean = rating?.track==true ||
        (rating?.track==false && rating.release==true)
    /** Keep declared file/download tags authoritative; updated exact catalogue
     * evidence may replace stale display state from an older lookup. */
    fun resolveTrack(declared: Boolean?, catalogue: Boolean?, displayed: Boolean?): Boolean? =
        declared ?: catalogue ?: displayed
    fun match(local: Identity, candidates: List<Candidate>, preferOriginal: Boolean = false): Rating? =
        Index(candidates).match(local,preferOriginal)
}
