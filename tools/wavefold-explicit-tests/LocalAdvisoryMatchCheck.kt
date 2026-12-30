package app.wavefold.player.data
fun main() {
    val id = LocalAdvisoryMatch.identity("A Track", "An Artist", "Album", "3:10")!!
    fun c(title:String="A Track",artist:String="An Artist",album:String="Album - EP",time:String="3:11",track:Boolean?=true,release:Boolean?=true)=
        LocalAdvisoryMatch.Candidate(LocalAdvisoryMatch.identity(title,artist,album,time)!!,track,release)
    fun checkMatch(rows: List<LocalAdvisoryMatch.Candidate>, track:Boolean?, release:Boolean?) {
        val result=LocalAdvisoryMatch.match(id,rows)
        check(result?.track==track && result?.release==release)
    }
    checkMatch(listOf(c()),true,true)
    checkMatch(listOf(c(track=false,release=true)),false,true)
    checkMatch(listOf(c(artist="Other")),null,null)
    checkMatch(listOf(c(album="Other Album")),null,null)
    checkMatch(listOf(c(title="A Track (Clean)")),null,null)
    checkMatch(listOf(c(time="3:20")),null,null)
    checkMatch(listOf(c(),c(track=false,release=false)),null,null)
    checkMatch(listOf(c(),c(track=null)),null,true)
    checkMatch(listOf(c(track=false),c(track=false)),false,true)
    val missingAlbum=LocalAdvisoryMatch.identity("A Track","An Artist",null,"3:10")!!
    check(LocalAdvisoryMatch.match(missingAlbum,listOf(c()))==LocalAdvisoryMatch.Rating(true,null))
    check(LocalAdvisoryMatch.match(missingAlbum,listOf(c(track=false)))==null)
    check(LocalAdvisoryMatch.match(missingAlbum,listOf(c(),c(album="Different",track=false)))==null)
    check(LocalAdvisoryMatch.match(missingAlbum,listOf(c(time="3:12")))==null)
    check(LocalAdvisoryMatch.match(id,listOf(c(track=false).copy(cleaned=true)))?.track==null)
    check(LocalAdvisoryMatch.match(id,listOf(c(),c(track=false).copy(cleaned=true)))?.track==null)
    check(LocalAdvisoryMatch.albumIds("Album","An Artist",listOf(
        LocalAdvisoryMatch.Album("Album - EP","An Artist",4),
        LocalAdvisoryMatch.Album("Different","An Artist",5),
        LocalAdvisoryMatch.Album("Album","Other",6)))==listOf(4L))
    check(LocalAdvisoryMatch.albumIds("Album","An Artist",(1L..3L).map { LocalAdvisoryMatch.Album("Album","An Artist",it) }).isEmpty())
    check(LocalAdvisoryMatch.searchTitle("Track (feat. Artist)")=="Track")
    check(LocalAdvisoryMatch.searchTitle("Track (Live)")=="Track (Live)")
    check(LocalAdvisoryMatch.rating("explicit")==true && LocalAdvisoryMatch.rating("cleaned")==false &&
        LocalAdvisoryMatch.rating("notExplicit")==false && LocalAdvisoryMatch.rating("unknown")==null)
    check(LocalAdvisoryMatch.seconds("1:02:03")==3723 && LocalAdvisoryMatch.seconds("3:61")==null)
    val sample = LocalAdvisoryMatch.identity("DANCE... (Edit)","Slayyyter","DANCE... (Edit)","3:56")!!
    val artist = LocalAdvisoryMatch.Artist("Slayyyter",1424342162)
    check(LocalAdvisoryMatch.artistId("slayyyter",listOf(artist)) == 1424342162L)
    check(LocalAdvisoryMatch.artistId("Slayyyter",listOf(artist,LocalAdvisoryMatch.Artist("Slayyyter",123))) == null)
    check(LocalAdvisoryMatch.artistId("Slayyyter",listOf(LocalAdvisoryMatch.Artist("Slayyyter Cover Band",123))) == null)
    val exact = LocalAdvisoryMatch.Candidate(LocalAdvisoryMatch.identity("DANCE... (Edit)","Slayyyter","DANCE... (Edit) - Single","3:56")!!,true,true)
    val other = LocalAdvisoryMatch.Candidate(LocalAdvisoryMatch.identity("DANCE...","Slayyyter","WOR\$T GIRL IN AMERICA","4:47")!!,true,true)
    check(LocalAdvisoryMatch.match(sample,listOf(other,exact)) == LocalAdvisoryMatch.Rating(true,true))
    check(LocalAdvisoryMatch.match(sample,listOf(other)) == null)
    check(LocalAdvisoryMatch.match(sample,listOf(exact,exact.copy(track=false)))?.track == null)
    // Typographic differences and equivalent feature-credit placement.
    val film = LocalAdvisoryMatch.identity("Don't Go – Live", "A, B", "Record (EP)", "3:10")!!
    val filmMatch = LocalAdvisoryMatch.Candidate(LocalAdvisoryMatch.identity("Don’t Go - Live (feat. B)", "A", "Record - EP","3:11")!!,true,true)
    check(LocalAdvisoryMatch.match(film,listOf(filmMatch))?.track == true)
    check(LocalAdvisoryMatch.match(film,listOf(filmMatch.copy(identity=filmMatch.identity.copy(title="Don’t Go - Live (Clean) (feat. B)")))) == null)
    check(LocalAdvisoryMatch.match(film,listOf(filmMatch,filmMatch.copy(track=false)))?.track == null)
    check(LocalAdvisoryMatch.match(film,listOf(filmMatch.copy(identity=filmMatch.identity.copy(artist="C")))) == null)
    check(LocalAdvisoryMatch.resolveTrack(false,true,null)==false)
    check(LocalAdvisoryMatch.resolveTrack(true,false,false)==true)
    check(LocalAdvisoryMatch.resolveTrack(null,true,false)==true)
    check(LocalAdvisoryMatch.resolveTrack(null,null,true)==true)
    check(LocalAdvisoryMatch.resolveTrack(null,null,null)==null)
    check(LocalAdvisoryMatch.leadArtist("A feat. B")=="A")
    check(LocalAdvisoryMatch.albumIdsForLookup("Album","An Artist",listOf(
        LocalAdvisoryMatch.Album("Album","An Artist",1,false),
        LocalAdvisoryMatch.Album("Album","An Artist",2,null),
        LocalAdvisoryMatch.Album("Album","An Artist",3,true),
        LocalAdvisoryMatch.Album("Album","An Artist",4,false),
        LocalAdvisoryMatch.Album("Album","Other",5,true))) == listOf(3L,2L,1L,4L))
    val collab = LocalAdvisoryMatch.identity("Track","A x B","Album","3:10")!!
    val collabMatch = LocalAdvisoryMatch.Candidate(LocalAdvisoryMatch.identity("Track (feat. B)","A","Album","3:11")!!,true,true)
    check(LocalAdvisoryMatch.match(collab,listOf(collabMatch))?.track==true)
    // Exercise the exact eligibility function used by the catalogue on a
    // million cached/new/unknown records, without allocating music files or
    // hitting an external API. Each eligible track is visited only once.
    val cachedState=ByteArray(1_000_000) { (it%3).toByte() }
    val attempted=BooleanArray(cachedState.size)
    val count=IntArray(3)
    for(phase in 0..2) for(i in cachedState.indices) {
        if(LocalAdvisoryMatch.needsLookup(cachedState[i]!=0.toByte(),cachedState[i]==2.toByte(),
            attempted[i],phase==0,phase==2)) {
            check(!attempted[i]);attempted[i]=true;count[phase]++
        }
    }
    check(count.contentEquals(intArrayOf(333334,333333,333333)))
    check(attempted.all { it })
    println("PASS: all 1,000,000 new, unresolved and confirmed entries selected once in three scan passes")
    val begin=System.nanoTime()
    val large=(0 until 10000).map { i ->
        val identity=LocalAdvisoryMatch.identity("Song $i","Artist ${i/100}","Album ${i/10}","3:56")!!
        LocalAdvisoryMatch.Candidate(identity,i%2==0,i%2==0)
    }
    val grouped=large.groupBy { it.identity.artist }
    check(grouped.size==100)
    check(grouped.values.sumOf { group -> LocalAdvisoryMatch.Index(group).let { index -> group.count { index.match(it.identity)?.track==it.track } } }==10000)
    println("PASS: metadata matching and stale-rating regression checks; 10,000 grouped metadata matches in ${(System.nanoTime()-begin)/1000000} ms on host.")

}
