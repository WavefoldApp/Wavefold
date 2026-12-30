package app.wavefold.player.data

import app.wavefold.player.data.model.Song
import kotlinx.coroutines.*
import java.io.ByteArrayInputStream
import java.io.InputStream
import java.nio.file.Files
import kotlin.io.path.writeBytes

private fun item(i: Int, path: String = "/synthetic/$i.wav") = Song(
    videoId="id-$i", title="Track", artist="Artist", thumbnailUrl=null,
    localUri="file://$path", localPath=path)
fun main() = runBlocking {
    val dir=Files.createTempDirectory("wavefold-filecompare")
    try {
        // Arbitrary synthetic bytes, including distinct full-file tails.
        val a=dir.resolve("original.wav")
        val b=dir.resolve("copy.wav")
        val c=dir.resolve("remaster.wav")
        val missing=dir.resolve("removed.wav")
        a.writeBytes(ByteArray(131_073) { (it % 251).toByte() })
        b.writeBytes(Files.readAllBytes(a))
        c.writeBytes(Files.readAllBytes(a).also { it[it.lastIndex] = (it.last()+1).toByte() })
        missing.writeBytes(byteArrayOf(1,2,3))
        val examples=listOf(item(1,a.toString()), item(2,b.toString()), item(3,c.toString()), item(4,missing.toString()))
        Files.delete(missing)
        val open:(Song)->InputStream?={ song -> Files.newInputStream(java.nio.file.Path.of(song.localPath!!)) }
        val stamp:(Song)->LocalFileComparison.Stamp?={ song ->
            val p=java.nio.file.Path.of(song.localPath!!)
            if (!Files.isRegularFile(p)) null else LocalFileComparison.Stamp(Files.size(p), Files.getLastModifiedTime(p).toMillis())
        }
        val states=LocalFileComparison.State.entries
        val result=LocalFileComparison.compare(examples,open,stamp)
        check(result.map { it.state } == listOf(states[0],states[0],states[1],states[2]))
        check(result[0].group==result[1].group)
        val one=LocalFileComparison.compare(listOf(examples[0],examples[3]),open,stamp)
        check(one[0].state==LocalFileComparison.State.UNCONFIRMED)
        var calls=0
        val changed=LocalFileComparison.compare(listOf(examples[0],examples[1]),open) { _ ->
            LocalFileComparison.Stamp(131_073, (++calls).toLong())
        }
        check(changed.all { it.state==LocalFileComparison.State.UNAVAILABLE })
        val empty=LocalFileComparison.compare(listOf(item(1),item(2)), { ByteArrayInputStream(ByteArray(0)) })
        check(empty.all { it.state==LocalFileComparison.State.UNAVAILABLE })
        val alias=LocalFileComparison.compare(listOf(examples[0],examples[0].copy(videoId="alias")),open,stamp)
        check(alias.none { it.state==LocalFileComparison.State.IDENTICAL })
        var read=0; var closed=false
        val started=CompletableDeferred<Unit>()
        val cancelled=launch(Dispatchers.Default) {
            LocalFileComparison.compare(listOf(item(1)), {
                object: InputStream() {
                    override fun read():Int=0
                    override fun read(buffer:ByteArray,offset:Int,length:Int):Int {
                        if (++read==3) started.complete(Unit)
                        Thread.sleep(1)
                        return length
                    }
                    override fun close(){closed=true}
                }
            })
        }
        started.await(); cancelled.cancelAndJoin()
        check(cancelled.isCancelled && closed)
        val over=runCatching { LocalFileComparison.compare((0..6).map { item(it) }, { ByteArrayInputStream(byteArrayOf(1)) }) }
        check(over.isFailure)
        println("Identical full-file hash vs remaster, same size/different tail, deleted/changed/empty, same path alias, unconfirmed, bounded examples and cancellation/stream closing passed")
    } finally { dir.toFile().deleteRecursively() }
}
