package app.wavefold.player.data

import kotlinx.coroutines.*
import kotlin.system.measureTimeMillis

fun main() = runBlocking {
    check(DeviceCollectionCards.isBuiltIn("local:all"))
    check(DeviceCollectionCards.isBuiltIn("local:downloads"))
    check(!DeviceCollectionCards.isBuiltIn("local:playlist:3"))
    check(!DeviceCollectionCards.isBuiltIn("local:cache"))
    check(!DeviceCollectionCards.isBuiltIn(null))
    check(DeviceCollectionCards.uniqueDownloadCount(emptyMap()) == 0)
    check(DeviceCollectionCards.uniqueDownloadCount(mapOf(
        "track" to "content://media/audio/1", "video_alias" to "content://media/audio/1",
        "another" to "file:///Music/2.flac", "blank" to ""
    )) == 2)
    val sizes = listOf(10_000, 100_000, 1_000_000)
    for (size in sizes) {
        val entries = (0 until size).associate { it.toString() to "content://media/audio/${it/2}" }
        val ms = measureTimeMillis { check(DeviceCollectionCards.uniqueDownloadCount(entries) == size/2) }
        println("PASS: $size saved index entries deduplicated in ${ms}ms")
    }
    val cancelled = Job().also { it.cancel() }
    val failed = runCatching { withContext(cancelled) { DeviceCollectionCards.uniqueDownloadCount(mapOf("1" to "file:///test")) } }
    check(failed.exceptionOrNull() is CancellationException)
    println("PASS: correct empty/aliased counts and cancellation")
}
