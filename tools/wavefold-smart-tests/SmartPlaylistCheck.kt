package app.wavefold.player.data
fun main() {
    check(SmartPlaylistRules(artist = "Artist").isValid())
    check(!SmartPlaylistRules().isValid())
    check(!SmartPlaylistRules(yearStart = 2000, yearEnd = 1990).isValid())
    check(!SmartPlaylistRules(minPlays = 4, maxPlays = 1).isValid())
    println("PASS: legacy rule backup validation")
}
