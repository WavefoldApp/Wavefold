package app.wavefold.player.data
import app.wavefold.player.data.model.Song
import kotlinx.coroutines.*
import kotlin.system.measureTimeMillis

private fun song(id:Int,title:String,artist:String="Artist",album:String?=null)=
    Song(videoId="id-$id",title=title,artist=artist,albumName=album,thumbnailUrl=null)
fun main() = runBlocking {
    val engine=LocalSnapshotSearch<Song>(
        matches={ s,q -> s.title.contains(q,true)||s.artist.contains(q,true)||s.albumName?.contains(q,true)==true },
        fallback={ q -> LocalTypoQuery.create(q)?.let { prepared -> { s -> prepared.score(s) } } })
    val rows=listOf(song(1,"João"),song(2,"Tyler", "Tyler, the Creator"),song(3,"Tyle"),song(4,"Blue",album="Álbum raro"),
        song(5,"2019"), song(6,"Track 2020"))
    check(engine.search(rows,"Joao").map{it.videoId}==listOf("id-1"))
    check(engine.search(rows,"JOÃO").map{it.videoId}==listOf("id-1"))
    check(engine.search(rows,"Tlye").map{it.videoId}==listOf("id-3"))
    check(engine.search(rows,"Tlyer").map{it.videoId}==listOf("id-2"))
    check(engine.search(rows,"Tyler").map{it.videoId}==listOf("id-2"))
    check(engine.search(rows,"Tyelr the Creator").map{it.videoId}==listOf("id-2"))
    check(engine.search(rows,"albm raro").map{it.videoId}==listOf("id-4"))
    check(engine.search(rows,"2018").isEmpty())
    check(engine.search(rows,"Tya").isEmpty())
    val literal=rows+song(7,"Joao")
    check(engine.search(literal,"Joao").map{it.videoId}==listOf("id-7"))
    check(engine.search(rows,"Joao").map{it.videoId}==listOf("id-1"))
    check(engine.search(rows,"")===rows)
    val cap=List(1000){song(it,"Tyler")}
    check(engine.search(cap,"Tlyer").size==256)
    for(n in listOf(10_000,100_000,1_000_000)){
        val source=object:AbstractList<Song>(){
            override val size=n
            override fun get(index:Int):Song=if(index==n-1)song(index,"João rara") else song(index,"Track $index","Other ${index%501}","Record ${index/10}")
        }
        val ms=measureTimeMillis {
            check(engine.search(source,"Joao rara").single().videoId=="id-${n-1}")
        }
        val cached=measureTimeMillis {
            check(engine.search(source,"Joao rara").single().videoId=="id-${n-1}")
        }
        println("$n logical rows, sparse folded fallback: ${ms}ms, cached ${cached}ms")
    }
    var fallbackVisits=0
    val gate=CompletableDeferred<Unit>()
    val cancelEngine=LocalSnapshotSearch<Int>(matches={_,_->false}, fallback={ { _:Int ->
        if (++fallbackVisits==512)gate.complete(Unit)
        if(fallbackVisits%128==0)Thread.sleep(2)
        0
    } })
    val job=launch(Dispatchers.Default){cancelEngine.search((0..99_999).toList(),"Tlyer")}
    gate.await();job.cancelAndJoin();check(fallbackVisits<100_000)
    println("João/Joao, transposition and Tyler phrase, numeric guard, short token guard, exact-first and snapshot isolation, result cap and cancellation passed")
}
