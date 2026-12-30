package app.wavefold.player.playback
fun main() {
    for (rating in listOf(null, false, true)) {
        for (title in listOf(null, "", "Track", "[E] Track", "🄴 Track")) {
            check(notificationAdvisoryTitle(title, rating) == title)
        }
    }
    println("PASS: media notification titles unchanged for every rating")
}
