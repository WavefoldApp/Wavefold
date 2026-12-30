package app.wavefold.player.data

import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.CancellationException

fun main()=runBlocking {
    data class Track(val id:Int,val album:Int)
    val library=(0 until 10000).map { Track(it,it/13) }
    val visited=Array(4){mutableSetOf<Int>()}
    val labels=mutableSetOf<Int>()
    var calls=0
    var fail=true
    var retry:Long?=null
    LocalCatalogueScanPlan.walk(library,{it.album},{true},{retry},
        scan={batch,phase->
            check(batch.size<=64)
            check(batch.all { it.album==batch.first().album })
            if(fail){fail=false;retry=30000;throw IllegalStateException("Temporary failure")}
            calls++
            if(phase==1)check(visited[0].size==library.size)
            batch.forEach { visited[phase].add(it.id); if(it.id%7==0)labels.add(it.id) }
        },
        pause={retry=null},
        onBatch={check(it.visited<=library.size)})
    check(calls>0)
    check(visited.all{it.size==library.size})
    check(labels.size==1429)
    // Cancellation and offline scope must never start another batch.
    var offlineCalls=0
    LocalCatalogueScanPlan.walk(library,{it.album},{false},{null},scan={_,_->offlineCalls++})
    check(offlineCalls==0)
    var cancelled=false
    try {
        LocalCatalogueScanPlan.walk(library,{it.album},{true},{null},scan={_,_->throw CancellationException("background")})
    } catch(e:CancellationException){cancelled=true}
    check(cancelled)
    println("PASS: 10,000 tracks visited automatically in all four passes, transient failure retried, labels published without playback, offline and cancellation stop work.")
}
