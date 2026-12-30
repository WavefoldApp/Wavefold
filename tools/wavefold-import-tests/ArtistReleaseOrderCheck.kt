package app.wavefold.player.data

import app.wavefold.player.data.model.ShelfItem

fun main() {
    fun card(name:String,subtitle:String,id:String="MPRE-$name")=ShelfItem(name,subtitle,null,null,id)
    val cards=listOf(
        card("old","Album · 2010"),
        card("unknown","An artist"),
        card("new","EP · 2026-12-01"),
        card("same-year","Single · 2026-03-08"),
        card("year-only","2026"),
        card("equal-a","Album · 2024"),
        card("equal-b","Album · 2024"),
        card("bad date","Album · 2026-02-30")
    )
    check(ArtistReleaseOrder.newestFirst(cards).map { it.title } ==
        listOf("new","same-year","year-only","equal-a","equal-b","old","unknown","bad date"))
    check(ArtistReleaseOrder.isRelease(card("a","", "VLOLAK-1")))
    check(ArtistReleaseOrder.isRelease(card("b","", "OLAK-2")))
    check(!ArtistReleaseOrder.isRelease(card("other","Playlist","VLPL-1")))
    check(ArtistReleaseOrder.dateFromSubtitle("Album · 2023/4/9")=="2023-04-09")
    println("PASS: online release sorting newest-first, full dates, year-only, stable ties and unknowns last")
}
