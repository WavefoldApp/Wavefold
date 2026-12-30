package app.wavefold.player.data

/** Regression fixture from public iTunes metadata (no audio or lyrics).
 * GNX lookup 1781270319 / 1781316864; PIXELATED KISSES 1838036375 /
 * 1838036580; Not Like Us 1744776162 / 1781353928. */
fun main() {
    fun id(title:String,artist:String,album:String,time:String)=LocalAdvisoryMatch.identity(title,artist,album,time)!!
    data class Case(val local:LocalAdvisoryMatch.Identity,val remote:LocalAdvisoryMatch.Identity,val explicit:Boolean)
    val cases=listOf(
        Case(id("PIXELATED KISSES","Joji","PIXELATED KISSES","1:50"),id("PIXELATED KISSES","Joji","PIXELATED KISSES - Single","1:50"),true),
        Case(id("squabble up","Kendrick Lamar","GNX","2:38"),id("squabble up","Kendrick Lamar","GNX","2:38"),true),
        Case(id("luther","Kendrick Lamar, SZA","GNX","2:57"),id("luther","Kendrick Lamar","GNX","2:58"),false),
        Case(id("tv off","Kendrick Lamar, Lefty Gunplay","GNX","3:40"),id("tv off (feat. Lefty Gunplay)","Kendrick Lamar","GNX","3:41"),true),
        Case(id("peekaboo","Kendrick Lamar, AzChike","GNX","2:35"),id("peekaboo (feat. AZ Chike)","Kendrick Lamar","GNX","2:36"),true),
        Case(id("gloria","Kendrick Lamar, SZA","GNX","4:47"),id("gloria","Kendrick Lamar","GNX","4:48"),true),
        Case(id("Not Like Us","Kendrick Lamar","Not Like Us","4:34"),id("Not Like Us","Kendrick Lamar","Not Like Us - Single","4:34"),true)
    )
    for (c in cases) {
        val original=LocalAdvisoryMatch.Candidate(c.remote,c.explicit,true,"ALBUM")
        val clean=LocalAdvisoryMatch.Candidate(c.remote,false,false,"ALBUM",cleaned=c.explicit)
        check(LocalAdvisoryMatch.match(c.local,listOf(original))?.track==c.explicit) { c }
        val presumed=LocalAdvisoryMatch.match(c.local,listOf(original,clean),preferOriginal=true)
        check(presumed?.track==c.explicit) { c }
        check(presumed?.inferred==c.explicit) { c }
        check(LocalAdvisoryMatch.match(c.local,listOf(original,clean))?.track==if(c.explicit)null else false)
        if (c.explicit) {
            val incorrectlyUnmarkedClean=clean.copy(cleaned=false)
            check(!LocalAdvisoryMatch.conclusiveEarly(LocalAdvisoryMatch.match(c.local,listOf(incorrectlyUnmarkedClean))))
            check(LocalAdvisoryMatch.match(c.local,listOf(original,incorrectlyUnmarkedClean),true)?.track==true)
            check(LocalAdvisoryMatch.match(c.local,listOf(original,incorrectlyUnmarkedClean),true)?.inferred==true)
            check(LocalAdvisoryMatch.match(c.local,listOf(original,incorrectlyUnmarkedClean),false)?.track==null)
            check(LocalAdvisoryMatch.match(c.local.copy(title=c.local.title+" (clean)"),listOf(original,clean),true)?.track==false)
            check(LocalAdvisoryMatch.Index(listOf(clean)).match(c.local,exactEdition=true)?.track==false)
            check(LocalAdvisoryMatch.Index(listOf(original)).match(c.local,exactEdition=true)?.inferred==false)
            check(LocalAdvisoryMatch.match(c.local.copy(title=c.local.title+" (explicit)"),listOf(original,clean))?.track==true)
        }
    }
    val luther=cases[2]
    check(LocalAdvisoryMatch.match(luther.local.copy(album="gnx (explicit)"),listOf(LocalAdvisoryMatch.Candidate(luther.remote,false,true)))?.track==false)
    val tv=cases[3]
    val bad=LocalAdvisoryMatch.Candidate(id("tv off (feat. Other Artist)","Kendrick Lamar","GNX","3:41"),true,true)
    check(LocalAdvisoryMatch.match(tv.local,listOf(bad),true)==null)
    check(LocalAdvisoryMatch.resolveTrack(false,true,true)==false)
    println("PASS: 7 real catalogue metadata cases; clean/original distinction, luther, missing guest and AzChike spacing")
}
