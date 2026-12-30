package app.wavefold.player.data

import java.io.IOException
import java.net.Proxy
import java.net.UnknownHostException
import okhttp3.Dns
import okhttp3.Request

/** Uses the real shared clients but a fake DNS that cannot access any network. */
fun main() {
    for (base in listOf(Http.client, Http.transportClient)) {
        var dns = 0
        val client = base.newBuilder().proxy(Proxy.NO_PROXY)
            .dns(Dns { dns++; throw UnknownHostException("test DNS has no network") })
            .build()
        for (host in listOf("music.youtube.com", "rr1.googlevideo.com", "open.spotify.com", "api.spotify.com", "i.scdn.co")) {
            val failure = runCatching { client.newCall(Request.Builder().url("https://$host/").build()).execute().close() }.exceptionOrNull()
            check(failure is IOException && failure.message == "Music service no longer supported") { "$host: $failure" }
        }
        check(dns == 0) { "Blocked request reached DNS" }
        val failure = runCatching { client.newCall(Request.Builder().url("https://local-addon.example/").build()).execute().close() }.exceptionOrNull()
        check(failure is UnknownHostException && dns > 0) { "Other endpoints incorrectly blocked" }
    }
    println("PASS: real shared OkHttp clients reject retired services before fake DNS; unrelated provider reaches fake DNS")
}
