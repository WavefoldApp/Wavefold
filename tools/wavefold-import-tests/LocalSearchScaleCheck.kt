package app.wavefold.player.data

import app.wavefold.player.data.model.Song
import kotlinx.coroutines.*
import kotlin.system.measureNanoTime

private fun rows(n: Int): List<Song> = List(n) { i ->
    Song(
        videoId = "id-$i",
        title = if (i % 1000 == 7) "Álbum raro $i" else "Track $i",
        artist = when (i % 997) { 2 -> "Álbum feat. Teste"; else -> "Artist ${i % 101}" },
        albumName = if (i % 1001 == 9) "Álbum especial" else "Release ${i / 10}",
        thumbnailUrl = null,
    )
}
private fun millis(ns: Long) = "%.2f".format(java.util.Locale.ROOT, ns / 1_000_000.0)
fun main() = runBlocking {
    for (n in listOf(10_000, 100_000, 1_000_000)) {
        val source = rows(n)
        var first = emptyList<Song>()
        var narrow = emptyList<Song>()
        val a = measureNanoTime { first = source.filterLocalSongs("álbum") }
        val b = measureNanoTime { narrow = source.filterLocalSongs("álbum raro") }
        val c = measureNanoTime { check(source.filterLocalSongs("álbum raro") === narrow) }
        check(first == source.filter { it.matchesSearch("álbum") })
        check(narrow == source.filter { it.matchesSearch("álbum raro") })
        check(source.filterLocalSongs("álbum") === first)
        check(source.filterLocalSongs("") === source)
        val replacement = source.take(10).map { it.copy(artist = "Nova pasta") }
        check(replacement.filterLocalSongs("Nova") == replacement)
        check(replacement.filterLocalSongs("álbum") == replacement.filter { it.matchesSearch("álbum") })
        val milestones = LocalProgressMilestones()
        val published = (1..n).filter(milestones::reached)
        check(published.first() == 256 && published.last() <= n)
        check(published.sumOf { it.toLong() } < 2L * n)
        println("n=$n coldMs=${millis(a)} prefixMs=${millis(b)} cacheMs=${millis(c)} hits=${first.size}/${narrow.size} progress=${published.joinToString(",")}")
    }
    // Exercise the exact public entry point used by Library Search and the
    // device folder, not merely a hand-constructed fallback scorer.
    val names = listOf(
        Song(videoId = "jo", title = "João", artist = "Maria", thumbnailUrl = null),
        Song(videoId = "ty", title = "Tyler", artist = "Tyler, the Creator", thumbnailUrl = null),
        Song(videoId = "tl", title = "Tyle", artist = "Other", thumbnailUrl = null),
    )
    check(names.filterLocalSongs("Joao").single().videoId == "jo")
    check(names.filterLocalSongs("Tlye").single().videoId == "tl")
    check(names.filterLocalSongs("Tlyer").single().videoId == "ty")
    check(names.filterLocalSongs("Tyler").single().videoId == "ty")
    // Test the real query engine's cancellation, not a simulated elapsed timer.
    var visited = 0
    val gate = CompletableDeferred<Unit>()
    val cancellation = LocalSnapshotSearch<Int>(matches = { v, _ ->
        if (++visited == 1024) gate.complete(Unit)
        if (v % 128 == 0) Thread.sleep(1)
        false
    })
    val job = launch(Dispatchers.Default) { cancellation.search((0..999_999).toList(), "x") }
    gate.await(); job.cancelAndJoin()
    check(visited < 1_000_000)
    println("PASS: exact title/artist/album equivalence, prefix/return queries, snapshot isolation, geometric progress and cancellation at $visited rows")
}
