package app.wavefold.player.data

fun main() {
    check(!RetiredMusicServices.youtubeAvailable && !RetiredMusicServices.spotifyAvailable)
    val blocked = listOf("music.youtube.com", "m.youtube.com", "youtube.com", "youtu.be",
        "youtubei.googleapis.com", "rr1.googlevideo.com", "i.ytimg.com", "yt3.ggpht.com",
        "yt3.googleusercontent.com", "api.spotify.com", "open.spotify.com", "accounts.spotify.com",
        "i.scdn.co", "anything.spotifycdn.com", "spotify.link", "SPOTIFY.COM.")
    check(blocked.all(RetiredMusicServices::blocks))
    val allowed = listOf("localhost", "192.168.1.2", "api.listenbrainz.org", "ws.audioscrobbler.com",
        "drive.google.com", "example.com", "notspotify.com", "spotify.com.example.org",
        "my-add-on.example.org")
    check(allowed.none(RetiredMusicServices::blocks))
    println("Retired providers: hostname/alias/subdomain gates, immutable removal, other services allowed")
}
