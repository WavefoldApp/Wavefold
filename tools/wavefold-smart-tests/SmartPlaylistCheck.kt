package app.wavefold.player.data

import java.util.BitSet

fun main() {
    val matcher = SmartPlaylistMatcher
    check(matcher.yearOf("2024-01-05") == 2024)
    check(matcher.yearOf("unknown") == null)
    check(matcher.normalize("  Beyoncé  ") == "beyonce")
    val rule = SmartPlaylistRules(artist = "Beyoncé", genre = "R&B",
        yearStart = 2000, yearEnd = 2024, quality = SmartQuality.LOSSLESS,
        minPlays = 2, maxPlays = 4, frequencyWindow = SmartFrequencyWindow.MONTH)
    check(rule.isValid())
    val match = matcher.compile(rule)
    check(match.mayMatch(matcher.normalize("Beyoncé & JAY-Z"), 2004, SmartListenCounts(50,3,1)))
    check(!match.mayMatch("other", 2004, SmartListenCounts(50,3,1)))
    check(!match.mayMatch("beyonce", 2025, SmartListenCounts(50,3,1)))
    check(!match.mayMatch("beyonce", 2004, SmartListenCounts(50,1,1)))
    check(!match.mayMatch("beyonce", 2004, SmartListenCounts(50,5,1)))
    check(match.requiresMetadata(2004))
    check(match.matchesMetadata(2004,null,"r&b / pop","LOSSLESS"))
    check(!match.matchesMetadata(2004,null,null,"LOSSLESS"))
    check(!match.matchesMetadata(2004,null,"r&b","HIGH"))
    check(!match.matchesMetadata(null,null,"r&b","LOSSLESS"))
    check(match.matchesMetadata(null,2011,"r&b","LOSSLESS"))
    val unplayed = matcher.compile(SmartPlaylistRules(maxPlays=0, frequencyWindow=SmartFrequencyWindow.FORTNIGHT))
    check(unplayed.mayMatch("",null,SmartListenCounts(15,3,0)))
    check(!unplayed.mayMatch("",null,SmartListenCounts(15,3,1)))
    check(!unplayed.requiresMetadata(null))
    check(!SmartPlaylistRules().isValid())
    check(!SmartPlaylistRules(yearStart=2000,yearEnd=1990).isValid())
    check(!SmartPlaylistRules(minPlays=4,maxPlays=1).isValid())
    // Selection uses a single shared catalogue and one bit per track per rule.
    val n = 1_000_000
    val library = object: AbstractList<Int>() {
        override val size = n
        override fun get(index: Int) = index
    }
    val bits = BitSet(n).apply { for (i in 0 until n step 7) set(i) }
    val selection = SmartSelection(library,bits)
    check(selection.size == 142858)
    check(selection.first() == 0 && selection.last() == 999999)
    for (i in selection.indices step 271) check(selection[i] == i * 7)
    check(selection.withIndex().all { (i,v) -> i*7 == v })
    check(selection == SmartSelection(library,bits.clone() as BitSet))
    val sparse = SmartSelection(library,BitSet(n).apply { set(0);set(65536);set(999999) })
    check(sparse.toList() == listOf(0,65536,999999))
    check(sparse[1] == 65536 && sparse[2] == 999999)
    val empty = SmartSelection(library,BitSet());check(empty.isEmpty())
    // 100 overlapping rules: compact generated indexes instead of 100 million references.
    val broad = List(100) { SmartSelection(library,BitSet(n).apply { set(0,n) }) }
    check(broad.all { it.size == n && it[975151] == 975151 })
    println("PASS: rule validation, artist/genre normalization, year/quality/frequency and missing metadata; 1M catalogue, sparse rank, 100 overlapping compact selections")
}
