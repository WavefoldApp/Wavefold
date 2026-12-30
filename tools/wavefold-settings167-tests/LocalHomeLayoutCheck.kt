package app.wavefold.player.data.stats
import app.wavefold.player.data.model.HomeLayout
import app.wavefold.player.data.model.HomeSectionPref
import app.wavefold.player.data.model.arrange
import app.wavefold.player.data.model.editableSections

fun main(){
    val natural=LocalHomeKind.entries.map{HomeSectionPref(it.layoutKey(),it.name)}
    val legacy=HomeSectionPref("top_picks","legacy",false)
    val saved=HomeLayout(listOf(legacy,natural[2],natural[0].copy(visible=false),natural[1]))
    val keys=natural.mapTo(hashSetOf()){it.key}
    check(saved.editableSections(natural).filter{it.key in keys}.map{it.key} == listOf(natural[2].key,natural[0].key,natural[1].key))
    check(saved.arrange(natural).map{it.key} == listOf(natural[2].key,natural[1].key))
    check(HomeLayout.Default.arrange(natural)==natural)
    check(saved.arrange(natural.drop(1)).map{it.key}==listOf(natural[2].key,natural[1].key))
    check(LocalHomeKind.entries.map{it.layoutKey()}.distinct().size==3)
    val scores=listOf(LocalHomeScore("synthetic-A",20,5,2),LocalHomeScore("synthetic-B",30,8,1))
    val shelves=localHomeRanking(scores)
    check(shelves.map{it.kind}==LocalHomeKind.entries)
    check(shelves[0].ids==listOf("synthetic-A"))
    check(shelves[1].ids==listOf("synthetic-B","synthetic-A"))
    println("PASS: local Home order/hide, legacy rows filtered, absent shelves handled, rankings unchanged")
}
