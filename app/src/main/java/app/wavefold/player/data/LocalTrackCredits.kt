package app.wavefold.player.data

import java.text.Normalizer
import java.util.Locale
import kotlin.math.abs

/** Only explicitly credited track artists. Never promote writers, producers,
 * album artists, sample performers or background instrumentation to a feat. */
internal object LocalTrackCredits {
    data class Target(val title:String,val artist:String,val album:String?,val seconds:Int)
    data class Candidate(val title:String,val albums:List<String>,val seconds:Int,val credits:List<String>,
                         val releaseKinds:List<Pair<String,LocalReleaseKind>> = emptyList(), val structured:Boolean=false)
    private val feat=Regex("(?i)\\s*(?:[\\(\\[]\\s*(?:feat\\.?|ft\\.?|featuring)\\s+([^\\)\\]]+)[\\)\\]]|\\s+-\\s+(?:feat\\.?|ft\\.?|featuring)\\s+(.+))$")
    private val creditSplit=Regex("(?i)\\s*(?:,|;|\\u0000|\\s+(?:feat\\.?|ft\\.?|featuring)\\s+)\\s*")
    private val featureSplit=Regex("\\s*(?:,|;|\\s+&\\s+)\\s*")
    private val edition=Regex("(?i)\\s*(?:[\\(\\[]\\s*(?:explicit|clean|censored|album version)\\s*[\\)\\]]| - (?:explicit|clean|censored))$")
    private fun norm(value:String)=Normalizer.normalize(value.trim(),Normalizer.Form.NFKC)
        .lowercase(Locale.ROOT).replace(Regex("\\s+")," ").replace('’','\'')
    private fun folded(value:String)=norm(value).filterNot { it.isWhitespace() }
    internal fun displayKey(value:String)=norm(value)
    private val collab = Regex("(?i)\\s+(?:&|and|x|×|with)\\s+")
    // Remix credits corroborate names already present in ARTIST; never
    // add a remixer merely because they are named in the title.
    private val remixCredit = Regex("""(?i)[(\[]\s*([^()\[\]]+?)\s+(?:remix|edit|rework)\s*[)\]]$""")
    private fun remixNames(title:String):Set<String> =
        remixCredit.find(title)?.groupValues?.getOrNull(1)?.split(featureSplit)
            ?.map(::displayKey)?.toSet().orEmpty()

    /** Commas normally delimit artists. Preserve the rare punctuation-bearing
     * name only if an exact structured artist identity says so, or the album
     * artist corroborates a name with an article after the comma (e.g. a stage
     * name formatted as "Name, The ..."). Ampersands and "x"/"with" are
     * ambiguous and split only with actual independent credit evidence. */
    private val commaName = Regex("(?i)^[^,]+,\\s*(?:the|a|an)\\s+[^,]+$")
    fun displayNames(title:String,artist:String,known:Set<String> = emptySet(),albumArtist:String?=null,
                     structured:List<String> = emptyList()):List<String> {
        val explicit = artistList(artist) + featureNames(title)
        val identities=structured.map(String::trim).filter(String::isNotBlank).distinctBy(::displayKey)
        val identityKeys=identities.map(::displayKey).toSet()
        val protected = identities.filter { artistList(it).size>1 }
        val primary=albumArtist?.trim()?.takeIf { commaName.matches(it) }
        val primaryParts=primary?.let(::artistList).orEmpty().map(::displayKey)
        val independent=explicit.map(::displayKey).toSet()
        val names=ArrayList<String>()
        // Reassemble a comma-containing structured artist from consecutive
        // tokens; otherwise retain each independently delimited credit.
        var i=0
        while(i<explicit.size) {
            val exact=protected.firstOrNull { name ->
                val parts=artistList(name).map(::displayKey)
                explicit.drop(i).take(parts.size).map(::displayKey)==parts
            }
            val primaryMatch=primary!=null && explicit.drop(i).take(primaryParts.size).map(::displayKey)==primaryParts &&
                !primaryParts.all { it in known || it in identityKeys }
            when {
                exact!=null -> { names.add(exact); i+=artistList(exact).size }
                primaryMatch -> { names.add(primary); i+=primaryParts.size }
                else -> names.add(explicit[i++])
            }
        }
        val albumEvidence=albumArtist?.takeUnless { commaName.matches(it) }?.let(::artistList)
            .orEmpty().filter { !collab.containsMatchIn(it) }.map(::displayKey)
        val evidence=independent+identityKeys+known+remixNames(title)+albumEvidence
        val split=names.flatMap { name ->
            val members=collab.split(name).map(String::trim)
            if(members.size>1 && displayKey(name) !in identityKeys &&
                (members.all { displayKey(it) in evidence } ||
                 members.any { member -> displayKey(member) in independent || albumArtist?.let(::displayKey)==displayKey(member) })) members
            else listOf(name)
        }
        // A structured list can add an omitted contributor without changing
        // the source tag. Never replace a locally stated independent artist.
        return (split+identities).distinctBy(::displayKey)
    }
    fun independentNames(title:String,artist:String,albumArtist:String?=null,structured:List<String> = emptyList()):List<String> =
        displayNames(title,artist,albumArtist=albumArtist,structured=structured)
            .filter { !collab.containsMatchIn(it) || structured.any { name -> displayKey(name)==displayKey(it) } }
            .distinctBy(::displayKey)

    fun displayByline(title:String,artist:String,extras:List<String> = emptyList(),albumArtist:String?=null,structured:List<String> = emptyList()):String {
        return displayNames(title,(listOf(artist)+extras).joinToString(", "),albumArtist=albumArtist,structured=structured)
            .joinToString(", ").ifBlank { artist }
    }
    private fun titleKey(value:String)=norm(value.replace(edition,"").replace(feat,""))
    private fun albumKey(value:String)=norm(value.replace(edition,"")).removeSuffix(" - single").removeSuffix(" - ep")
    fun lead(value:String)=value.split(creditSplit).firstOrNull()?.trim().orEmpty()
    internal fun artistList(value:String)=value.split(creditSplit).map(String::trim).filter(String::isNotBlank)
    private fun featureNames(title:String)=feat.find(title)?.groupValues?.drop(1)?.firstOrNull(String::isNotBlank)
        ?.split(featureSplit)?.map(String::trim)?.filter(String::isNotBlank).orEmpty()
    fun local(title:String,artist:String):List<String> = (artistList(artist)+featureNames(title)).distinctBy(::folded)

    /** Preserve the original spelling/order/separators unless a real change
     * is required. Only exact normalized names are collapsed, never fuzzy
     * aliases or distinct artists with similar spellings. */
    fun duplicateByline(artist:String):String? {
        val names=artistList(artist)
        val unique=names.distinctBy(::norm)
        return if(names.size>unique.size && unique.isNotEmpty()) unique.joinToString(", ") else null
    }

    fun containsCredits(full:String, observed:String):Boolean =
        artistList(observed).map(::norm).all { it in artistList(full).map(::norm) }

    fun correctedByline(title:String,artist:String,extras:List<String> = emptyList()):String? {
        val original=artistList(artist)
        if(original.isEmpty())return null
        val unique=original.distinctBy(::norm)
        val added=(featureNames(title)+extras).filter { extra -> unique.none {
            norm(it)==norm(extra) || collab.split(it).any { part -> norm(part)==norm(extra) }
        } }.distinctBy(::norm)
        return if(unique.size==original.size && added.isEmpty()) null
        else (unique+added).joinToString(", ")
    }

    fun localByline(title:String,artist:String):String? = correctedByline(title,artist)

    /** Last line of defense for on-disk changes. No formatting-only edits,
     * removals of unique names, or writes of repeated credits. */
    fun realCorrection(before:String,after:String):Boolean {
        val old=artistList(before).map(::norm)
        val new=artistList(after).map(::norm)
        return old.isNotEmpty() && new.isNotEmpty() && new.size==new.distinct().size &&
            new.containsAll(old) && (old.size!=old.distinct().size || new.toSet()!=old.toSet())
    }

    fun catalogueCredits(title:String, artist:String, knownLead:String):List<String> {
        val parsed=artistList(artist)
        val lead=parsed.firstOrNull().orEmpty()
        val split=if(norm(lead).startsWith(norm(knownLead)+" & ")) {
            listOf(knownLead)+lead.substring(knownLead.length).trim().removePrefix("&").trim().split(featureSplit)+parsed.drop(1)
        } else parsed
        return (split+featureNames(title)).map(String::trim).filter(String::isNotBlank).distinctBy(::folded)
    }

    /** A search row may identify a genuine group name containing commas or
     * ampersands, or multiple artists. Only accept exact track, release,
     * duration AND full local byline corroboration. Conflicting identities
     * cannot decide this punctuation question. */
    fun structuredCredits(target:Target,rows:List<Candidate>):List<String>? {
        val album=target.album?.takeIf(String::isNotBlank) ?: return null
        val original=target.artist.trim().takeIf(String::isNotBlank) ?: return null
        // Flexible delimiters compare a flat byline, then retain the actual
        // discrete artist-credit names from the result, never invent names.
        fun flattened(value:String)=norm(value).replace(Regex("(?i)\\s*(?:,|;|&|×|\\b(?:and|with|x|feat\\.?|ft\\.?|featuring)\\b)\\s*"),"|").trim('|')
        val identity=flattened(original)
        val matches=rows.asSequence().filter { row ->
            row.structured && row.credits.isNotEmpty() && titleKey(row.title)==titleKey(target.title) &&
                abs(row.seconds-target.seconds)<=2 && row.albums.any { albumKey(it)==albumKey(album) } &&
                flattened(row.credits.joinToString(", "))==identity
        }.map { it.credits.distinctBy(::displayKey) }.distinctBy { list->list.map(::displayKey) }.toList()
        return matches.singleOrNull()
    }

    /** Reuse recording search results. Only exact release title, track title,
     * duration and credited performer matches may supply a primary release type.
     * Same-title release groups with contradictory types remain unknown. */
    fun releaseKind(target:Target, rows:List<Candidate>):LocalReleaseKind? {
        val album=target.album?.takeIf(String::isNotBlank) ?: return null
        val names=local(target.title,target.artist).map(::folded)
        if(names.isEmpty() || names.first()==folded("Unknown Artist")) return null
        val types=rows.asSequence().filter { row ->
            row.credits.isNotEmpty() && titleKey(row.title)==titleKey(target.title) &&
                abs(row.seconds-target.seconds)<=2 && folded(row.credits.first())==names.first() &&
                row.credits.map(::folded).containsAll(names)
        }.flatMap { it.releaseKinds.asSequence() }
            .filter { norm(it.first)==norm(album) }.map { it.second }.distinct().toList()
        return types.singleOrNull()
    }

    /** The exact title/release/duration and lead must match. Existing artists
     * are never removed. Sparse candidate credits are omissions, not a reason
     * to replace a locally credited name; contradictory guest lists abstain. */
    fun match(target:Target, rows:List<Candidate>):List<String>? {
        val local=local(target.title,target.artist)
        if(local.isEmpty() || local.first().equals("Unknown Artist",true)) return null
        val release=target.album?.takeIf { it.isNotBlank() } ?: return null
        val eligible=rows.filter { row ->
            row.credits.isNotEmpty() && titleKey(row.title)==titleKey(target.title) &&
                abs(row.seconds-target.seconds)<=2 &&
                row.albums.any { albumKey(it)==albumKey(release) } &&
                folded(row.credits.first())==folded(local.first())
        }
        if(eligible.isEmpty()) return null
        val localKeys=local.map(::folded).toSet()
        val complete=eligible.filter { row -> row.credits.map(::folded).containsAll(localKeys) }
        // If all candidates contradict an existing joint credit, preserve it.
        if(complete.isEmpty()) return null
        val extras=complete.map { row -> row.credits.filter { folded(it) !in localKeys } }
            .filter { it.isNotEmpty() }
        if(extras.isEmpty()) return emptyList()
        val normalized=extras.map { list -> list.map(::folded).toSet() }.distinct()
        if(normalized.size!=1) return null
        return extras.first().distinctBy(::folded)
    }
}
