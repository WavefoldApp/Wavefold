package app.wavefold.player.data

import app.wavefold.player.data.model.Song
import kotlinx.coroutines.*
import kotlin.system.measureTimeMillis

private fun song(
    id: Int, title: String = "Track", artist: String = "Artist", album: String? = "Record",
    time: String? = "3:10", release: String? = "release-1", year: String? = "2025",
    track: Int? = 1, disc: Int? = 1, albumArtist: String? = "Artist", kind: String? = "ALBUM",
    filePath: String = "/music/$id.flac",
) = Song(
    videoId = "local:$id", title = title, artist = artist, thumbnailUrl = null,
    durationText = time, albumName = album, localUri = "file://$filePath", localPath = filePath,
    localAlbumPageId = release, localReleaseDate = year, trackNumber = track, discNumber = disc,
    localAlbumArtist = albumArtist, localReleaseType = kind,
)

fun main() = runBlocking {
    val duplicates = LocalLibraryAudit.Kind.DUPLICATES
    val incomplete = LocalLibraryAudit.Kind.INCOMPLETE
    val fragmented = LocalLibraryAudit.Kind.FRAGMENTED
    val one = song(1)
    val songs = listOf(
        one, song(2, title = " TRACK ", artist = "artist"),
        song(3, title = "Track (Remix)"), song(4, year = "2026"),
        song(5, time = "3:11"), song(6, disc = 2), song(7, track = 2),
        song(8, albumArtist = "Other artist"), song(9, album = "Another album"),
        song(10, artist = "Guest"), song(11, time = null),
        one.copy(videoId = "alias"), song(12, title = "Another", release = "release-2"),
        song(13, title = "untagged", artist = "Unknown Artist", album = null, time = null, track = null, filePath = "/music/untagged.flac"),
        song(14, title = "Correct file", album = "Single", kind = "SINGLE", track = null, filePath = "/music/Correct file.flac"),
        song(15, title = "missing release id", release = null),
        song(16, title = "No local source").copy(localUri = null),
    )
    val report = LocalLibraryAudit.scan(songs)
    check(report.scanned == 16)
    check(report.pages.getValue(duplicates).total == 1)
    check(report.pages.getValue(duplicates).findings.single().rows.map { it.videoId } == listOf("local:1", "local:2"))
    check(report.pages.getValue(fragmented).total == 1)
    check(report.pages.getValue(fragmented).findings.single().rows.map { it.localAlbumPageId }.toSet() == setOf("release-1", "release-2"))
    check(report.pages.getValue(incomplete).total == 2)
    val missing = report.pages.getValue(incomplete).findings.single { it.title == "untagged" }.fields
    check(LocalLibraryAudit.Field.ARTIST in missing && LocalLibraryAudit.Field.FILENAME_TITLE in missing &&
        LocalLibraryAudit.Field.ALBUM in missing && LocalLibraryAudit.Field.DURATION in missing &&
        LocalLibraryAudit.Field.TRACK_NUMBER in missing)
    check(LocalLibraryAudit.scan(listOf(one, one.copy(videoId = "alias"))).pages.getValue(duplicates).total == 0)
    val tags = LocalLibraryAudit.scan(listOf(
        song(20, title = "Unknown Artist"), // a real track name, not the artist fallback
        song(21, title = "No release date", year = null),
        song(22, title = "Standalone", kind = "SINGLE", year = null, track = null),
        song(23, title = "Missing track number", track = 0),
    )).pages.getValue(incomplete)
    check(tags.total == 2)
    check(tags.findings.single { it.title == "No release date" }.fields == setOf(LocalLibraryAudit.Field.RELEASE_DATE))
    check(tags.findings.single { it.title == "Missing track number" }.fields == setOf(LocalLibraryAudit.Field.TRACK_NUMBER))
    println("Conservative duplicate / edition / disc / album / alias / incomplete and field-specific placeholders passed")

    val groupRows = (0 until 75).flatMap { i ->
        listOf(song(i * 2, title = "Track $i"), song(i * 2 + 1, title = "Track $i"))
    }
    val page0 = LocalLibraryAudit.scan(groupRows).pages.getValue(duplicates)
    val page1 = LocalLibraryAudit.scan(groupRows, mapOf(duplicates to 1)).pages.getValue(duplicates)
    val page2 = LocalLibraryAudit.scan(groupRows, mapOf(duplicates to 2)).pages.getValue(duplicates)
    check(page0.total == 75 && page1.total == 75 && page2.total == 75)
    check(page0.findings.size == 30 && page1.findings.size == 30 && page2.findings.size == 15)
    check((page0.findings + page1.findings + page2.findings).map { it.title }.toSet().size == 75)
    println("Exact totals, non-overlapping bounded pages passed")

    val uniqueRows = object : AbstractList<Song>() {
        override val size: Int get() = 1_000_000
        override fun get(index: Int): Song = song(index, title = "Unique $index", album = "Album $index",
            release = "release-$index")
    }
    val uniqueMs = measureTimeMillis {
        val result = LocalLibraryAudit.scan(uniqueRows)
        check(result.scanned == 1_000_000)
        check(result.pages.values.all { it.total == 0 && it.findings.isEmpty() })
    }
    println("1M unique track/album groups: ${uniqueMs}ms, zero incorrect findings")
    
    // Lazy logical catalogue exercises the grouping algorithm without retaining
    // a million heavyweight Song objects in this host test's small heap.
    for (n in listOf(10_000, 100_000, 1_000_000)) {
        val logical = object : AbstractList<Song>() {
            override val size: Int get() = n
            override fun get(index: Int): Song = song(index, title = "Track ${index/2}", album = "Record ${index/20}",
                release = "release-${index/20}")
        }
        val ms = measureTimeMillis {
            val result = LocalLibraryAudit.scan(logical)
            check(result.scanned == n)
            check(result.pages.getValue(duplicates).total == n / 2)
            check(result.pages.getValue(duplicates).findings.size == 30)
            check(result.pages.getValue(fragmented).total == 0)
            check(result.pages.getValue(incomplete).total == 0)
        }
        println("$n logical rows: ${ms}ms; bounded output and exact counts passed")
        if (n == 1_000_000) {
            val job = launch(start = CoroutineStart.UNDISPATCHED) { LocalLibraryAudit.scan(logical) }
            job.cancelAndJoin()
            check(job.isCancelled)
            println("Cancellation passed")
        }
    }
}
