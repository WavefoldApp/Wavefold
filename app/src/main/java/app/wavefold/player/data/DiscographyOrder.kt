package app.wavefold.player.data

import app.wavefold.player.data.model.Song
import java.text.Collator
import java.util.Locale

/** A release date from tags, not the date a file was copied or modified. */
internal object LocalReleaseDates {
    private val iso = Regex("""^(\d{4})(?:[-/.](\d{1,2})(?:[-/.](\d{1,2}))?)?(?:[T ].*)?$""")
    fun normalize(raw: String?): String? {
        val match = iso.matchEntire(raw?.trim()?.trimEnd('\u0000') ?: return null) ?: return null
        val year = match.groupValues[1].toInt()
        if (year !in 1000..9999) return null
        val month = match.groupValues[2].toIntOrNull()
        val day = match.groupValues[3].toIntOrNull()
        if (month != null && month !in 1..12) return null
        val leap = year % 4 == 0 && (year % 100 != 0 || year % 400 == 0)
        val days = when (month) { 2 -> if (leap) 29 else 28; 4, 6, 9, 11 -> 30; else -> 31 }
        if (day != null && day !in 1..days) return null
        return buildString {
            append(year)
            if (month != null) { append('-'); append(month.toString().padStart(2, '0')) }
            if (day != null) { append('-'); append(day.toString().padStart(2, '0')) }
        }
    }

    /** Unknown month/day goes after known dates in the same year/month,
     * rather than pretending a year-only tag means January 1. */
    fun sortKey(date: String?): String? = when (date?.length) {
        4 -> "$date-99-99"
        7 -> "$date-99"
        else -> date
    }

    /** Prefer precision in the same year, then the earliest declared date. */
    fun forRelease(dates: List<String>): String? {
        val earliest = dates.minOfOrNull { it.take(4) } ?: return null
        val candidates = dates.filter { it.startsWith(earliest) }
        val precise = candidates.maxOf { it.length }
        return candidates.filter { it.length == precise }.minOrNull()
    }
}

/**
 * Sort releases rather than individual songs. All tracks from a release stay
 * adjacent even when one file is missing a date or a featured artist differs.
 * No I/O, no decoding, and no network lookup. The caller runs on Default.
 */
internal fun List<Song>.sortedByDiscography(locale: Locale = Locale.getDefault()): List<Song> {
    if (size < 2) return this
    val alphabet = Collator.getInstance(locale).apply { strength = Collator.PRIMARY }
    fun text(s: String?): String? = s?.trim()?.takeUnless {
        it.isBlank() || it.equals("<unknown>", true)
    }
    fun artistText(s: String?): String? = text(s)?.takeUnless { it.equals("Unknown Artist", true) }
    fun key(s: String?) = text(s)?.let(LocalTrackCredits::displayKey).orEmpty()
    data class Key(val identity: String, val artist: String = "", val album: String = "")
    data class Release(val artist: String?, val artistKey: String, val album: String, val date: String?, val songs: List<Song>, val id: String) {
        val dateKey = LocalReleaseDates.sortKey(date)
    }
    val groups = LinkedHashMap<Key, MutableList<Song>>()
    // Prefer the actual on-disk credit. The display byline can contain
    // contributors inferred from a title; those must not determine the sort.
    fun leadCredit(value: String?, song: Song): String? {
        val credit = artistText(value) ?: return null
        if (credit.none { it == ',' || it == ';' || it == '\u0000' || it == '&' } &&
            !credit.contains(" feat", true) && !credit.contains(" ft", true) &&
            !credit.contains(" featuring", true) && !credit.contains(" x ", true) &&
            !credit.contains(" with ", true) && !credit.contains(" and ", true)) return credit
        return LocalTrackCredits.displayNames("", credit,
            albumArtist = song.localAlbumArtist,
            structured = song.artists.map { it.name })
            .firstNotNullOfOrNull(::artistText)
    }
    fun trackArtist(song: Song): String? =
        leadCredit(song.localFileArtist, song) ?: leadCredit(song.artist, song)
            ?: song.artists.firstNotNullOfOrNull { artistText(it.name) }
    fun primary(song: Song): String? =
        leadCredit(song.localAlbumArtist, song) ?: trackArtist(song)
    fun kind(song: Song): LocalReleaseKind? = LocalReleaseKind.authoritative(song)
        ?: LocalReleaseKind.fromTrackCount(song.title, song.albumName, song.localReleaseTotalTracks,
            song.trackNumber, song.discNumber, song.localReleaseTotalDiscs, song.durationText)
    for (song in this) {
        val identity = text(song.localAlbumPageId) ?: text(song.albumId)
        val album = text(song.albumName)
        val group = when {
            // Include the declared title: Android may coalesce distinct
            // release names/editions under one MediaStore album id.
            identity != null && album != null -> Key("release:$identity",album=key(album))
            album != null -> Key("tags", key(primary(song)), key(album))
            // Untitled stand-alone tracks keep their own release identity.
            // Never infer an EP or single from a partially imported album.
            else -> Key("standalone:${song.videoId}", key(primary(song)))
        }
        groups.getOrPut(group) { ArrayList() }.add(song)
    }
    val trackOrder = Comparator<Song> { a, b ->
        compareValues(a.trackNumber == null, b.trackNumber == null).takeIf { it != 0 }
            ?: compareValues(a.discNumber ?: 1, b.discNumber ?: 1).takeIf { it != 0 }
            ?: compareValues(a.trackNumber ?: Int.MAX_VALUE, b.trackNumber ?: Int.MAX_VALUE).takeIf { it != 0 }
            ?: alphabet.compare(a.title, b.title).takeIf { it != 0 }
            ?: a.videoId.compareTo(b.videoId)
    }
    // These arrays belong to the grouping operation; sort them in place.
    // No second per-release track array is retained during a large sort.
    val normalizedDates = object : LinkedHashMap<String,String?>(256,0.75f,true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String,String?>?) = size > 4096
    }
    fun date(raw: String?): String? = raw?.let { normalizedDates.getOrPut(it) { LocalReleaseDates.normalize(it) } }
    fun datesCompatible(a:String,b:String):Boolean =
        a==b || (a.length<b.length && b.startsWith("$a-")) || (b.length<a.length && a.startsWith("$b-"))
    // Android IDs alone are not proof of common ownership. In particular
    // eponymous singles from different artists can share the same album ID.
    // Preserve complete albums (including guests) when ownership is clear.
    fun ownerPartitions(rows: MutableList<Song>): List<Pair<String, MutableList<Song>>> {
        if (rows.size < 2) return listOf("" to rows)
        val declaredRows = rows.filter { artistText(it.localAlbumArtist) != null }
            .distinctBy { key(it.localAlbumArtist) }
        val declared = declaredRows.mapNotNull { artistText(it.localAlbumArtist) }
        if (declared.size == 1 && rows.none {
            artistText(it.localAlbumArtist) == null && kind(it) == LocalReleaseKind.SINGLE &&
                trackArtist(it)?.let { name -> key(name) != key(leadCredit(declared.single(), it)) } == true
        }) return listOf("" to rows)
        val leads = if (declared.isEmpty()) rows.mapNotNull(::trackArtist).distinctBy(::key) else emptyList()
        if (declared.isEmpty() && leads.size < 2) return listOf("" to rows)
        if (declared.isEmpty() && rows.none { kind(it) == LocalReleaseKind.SINGLE }) {
            // A consistent main artist may have guest-only tracks on an album.
            // Distinct track positions without conflicting owner tags support
            // that interpretation; duplicate positions do not.
            val positions = rows.mapNotNull { row -> row.trackNumber?.let { (row.discNumber ?: 1) to it } }
            val majority = LocalAlbumCredit.resolve(rows)
            if (majority != null && positions.size == rows.size && positions.distinct().size == rows.size)
                return listOf("" to rows)
        }
        val ownersByLead = declaredRows.groupBy { key(leadCredit(it.localAlbumArtist, it)) }
        val byOwner = LinkedHashMap<String, MutableList<Song>>()
        for (song in rows) {
            val tag = artistText(song.localAlbumArtist)
            val lead = if (tag == null) trackArtist(song) else null
            val compatible = ownersByLead[key(lead)]?.singleOrNull()?.localAlbumArtist
            val owner = tag ?: compatible ?: lead
            val id = key(owner)
            byOwner.getOrPut(id) { ArrayList() }.add(song)
        }
        return byOwner.map { (owner, tracks) -> owner to tracks }
    }

    // A single Android album ID can cover an eponymous single, EP, and
    // album. Keep every declared type distinct; a row with no type can join
    // only an unambiguous release by its date (or the only known type).
    // Different dates alone are not enough to split an album/EP: individual
    // track tags may contain a prior single release date.
    fun partitions(rows:MutableList<Song>):List<Pair<String,MutableList<Song>>> {
        if(rows.size<2)return listOf("" to rows)
        val kinds=rows.mapNotNull(::kind).distinct()
        val kindGroups=if(kinds.size<2) listOf(LocalReleaseKind.classifyRelease(rows).name to rows) else {
            val byType=LinkedHashMap<LocalReleaseKind,MutableList<Song>>()
            val unknown=ArrayList<Song>()
            rows.forEach{song->kind(song)?.let{byType.getOrPut(it){ArrayList()}.add(song)}?:unknown.add(song)}
            val datesByKind=byType.mapValues{(_,items)->LocalReleaseDates.forRelease(items.mapNotNull{date(it.localReleaseDate)})}
            val unresolved=ArrayList<Song>()
            unknown.forEach{ song ->
                val day=date(song.localReleaseDate)
                val compatible=if(day==null)emptyList() else datesByKind.filterValues{it!=null&&datesCompatible(it,day)}.keys.toList()
                val target=compatible.singleOrNull()
                if(target!=null)byType.getValue(target).add(song) else unresolved.add(song)
            }
            byType.map{(k,v)->k.name to v}+if(unresolved.isEmpty())emptyList() else listOf("unknown" to unresolved)
        }
        return kindGroups.flatMap{(type,items)->
            // A release tagged SINGLE can be reissued with the same title.
            // Prefer full dates, associating year-only/missing dates only
            // when unique. A multitrack single with one declared date stays
            // intact and plays in its own disc/track order.
            if(type!=LocalReleaseKind.SINGLE.name || items.size<2) return@flatMap listOf(type to items)
            // Different track release dates do not split a complete,
            // position-tagged multi-track single (e.g. an advance track).
            val totals = items.mapNotNull { it.localReleaseTotalTracks }.distinct()
            val total = totals.singleOrNull()
            if (total != null && total > 1 && items.size == total &&
                items.all { (it.discNumber ?: 1) == 1 } &&
                items.mapNotNull { it.trackNumber }.toSet() == (1..total).toSet())
                return@flatMap listOf(type to items)
            val available=items.mapNotNull{date(it.localReleaseDate)}.toSet()
            val prefixes=HashSet<String>()
            fun parents(d:String):List<String> = when(d.length){
                10->listOf(d.take(4),d.take(7))
                7->listOf(d.take(4))
                else->emptyList()
            }
            available.forEach{prefixes.addAll(parents(it))}
            val precise=available.filterNot(prefixes::contains)
            if(precise.size<2)return@flatMap listOf(type to items)
            val unique=HashMap<String,String?>()
            for(d in precise) {
                unique[d]=d
                for(prefix in parents(d)) {
                    if(!unique.containsKey(prefix))unique[prefix]=d
                    else if(unique[prefix]!=d)unique[prefix]=null
                }
            }
            val byDate=LinkedHashMap<String,MutableList<Song>>()
            items.forEach{song->
                val declared=date(song.localReleaseDate)
                val release=declared?.let{unique[it]?:it}.orEmpty()
                byDate.getOrPut(release){ArrayList()}.add(song)
            }
            byDate.map{(day,group)->"$type:$day" to group}
        }
    }
    val releases=ArrayList<Release>(groups.size)
    for((id,rows) in groups){
        for ((owner, ownedRows) in ownerPartitions(rows)) {
            for((partition,ordered) in partitions(ownedRows)){
                if(ordered.size>1)ordered.sortWith(trackOrder)
                val lead=ordered.first()
                val credit=if (ordered.size == 1) null else LocalAlbumCredit.resolve(ordered)?.display
                val artist=leadCredit(credit,lead) ?: primary(lead)
                releases.add(Release(artist,key(artist),text(lead.albumName)?:lead.title,
                    LocalReleaseDates.forRelease(ordered.mapNotNull{date(it.localReleaseDate)}),ordered,"$id:$owner:$partition"))
            }
        }
    }
    return releases.sortedWith(Comparator { a, b ->
        compareValues(a.artist == null, b.artist == null).takeIf { it != 0 }
            ?: alphabet.compare(a.artist.orEmpty(), b.artist.orEmpty()).takeIf { it != 0 }
            // Equivalent collation spellings (case, composed Unicode,
            // accent variants) must not put later singles before early
            // releases. Keep artist identity as a deterministic tie-breaker,
            // not a separate chronological run; do not merge their records.
            ?: compareValues(a.date == null, b.date == null).takeIf { it != 0 }
            ?: compareValues(a.dateKey, b.dateKey).takeIf { it != 0 }
            ?: alphabet.compare(a.album, b.album).takeIf { it != 0 }
            ?: a.artistKey.compareTo(b.artistKey).takeIf { it != 0 }
            ?: a.id.compareTo(b.id)
    }).flatMapTo(ArrayList(size)) { it.songs }
}
