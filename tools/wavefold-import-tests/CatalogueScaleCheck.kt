package app.wavefold.player.data

import app.wavefold.player.data.model.Song
import java.lang.management.ManagementFactory
import java.util.Locale
import kotlin.system.measureTimeMillis

/**
 * Synthetic metadata only, no media or network. Bounded matching measures
 * the per-response resolver; full sort measures the real list algorithm.
 * Run matching with -Xmx192m; run sort separately with -Xmx768m.
 */
fun main(args: Array<String>) {
    val n = args.getOrNull(1)?.toInt() ?: 10_000
    val mode = args.firstOrNull() ?: "match"
    require(n in 10_000..1_000_000)
    val elapsed = measureTimeMillis {
        if (mode == "match") {
            var confirmed = 0
            var batches = 0
            // A real remote response is capped at 200 rows; use that same
            // scale rather than constructing a million-record response.
            for (start in 0 until n step 200) {
                val rows = (start until minOf(n,start+200)).map { i ->
                    val id = LocalAdvisoryMatch.identity("Track $i", "Artist ${i/200}", "Release ${i/10}", "3:42")!!
                    LocalAdvisoryMatch.Candidate(id,i%3==0,i%3==0)
                }
                val index = LocalAdvisoryMatch.Index(rows)
                for (row in rows) {
                    val hit = index.match(row.identity)
                    check(hit?.track == row.track)
                    confirmed++
                }
                batches++
            }
            check(confirmed == n)
            println("matched=$confirmed batches=$batches maxResponseRows=200")
        } else {
            val input = ArrayList<Song>(n)
            // Reverse order simulates a large unsorted import.
            for (i in n-1 downTo 0) {
                val r=i/10
                input.add(Song("id$i","Track $i","Artist ${i/100}",null,albumName="Release $r",
                    localAlbumPageId="release:$r",localReleaseDate=(2000+r%25).toString(),trackNumber=i%10+1))
            }
            val result=input.sortedByDiscography(Locale.forLanguageTag("pt-BR"))
            check(result.size==n)
            for (i in result.indices step 10) {
                val id=result[i].localAlbumPageId
                for (j in 0..9) check(result[i+j].localAlbumPageId==id && result[i+j].trackNumber==j+1)
            }
            val seen=BooleanArray(n)
            for (s in result) {
                val id=s.videoId.removePrefix("id").toInt()
                check(!seen[id]);seen[id]=true
            }
            check(seen.all { it })
            println("sorted=${result.size} noDuplicates=true releasesContiguous=true tracksOrdered=true")
        }
    }
    val heap = ManagementFactory.getMemoryMXBean().heapMemoryUsage
    println("mode=$mode n=$n elapsedMs=$elapsed heapUsedMiB=${heap.used/1048576} heapCommittedMiB=${heap.committed/1048576} heapMaxMiB=${heap.max/1048576}")
}
