package com.music.bitchord.data

import android.os.SystemClock
import com.music.bitchord.BuildConfig
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import okhttp3.Call
import okhttp3.Callback
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import java.io.IOException
import java.util.concurrent.TimeUnit

/** Shared pacing for the inherited MusicBrainz metadata client and local
 * track-credit enrichment. Metadata only; public read-only requests. */
internal object MusicBrainzMetadataClient {
    private val gate=Mutex()
    private var last=0L
    private var retryAfter=0L
    private val client=OkHttpClient.Builder().callTimeout(8,TimeUnit.SECONDS)
        .connectTimeout(4,TimeUnit.SECONDS).readTimeout(5,TimeUnit.SECONDS)
        .followRedirects(false).followSslRedirects(false).build()
    // Identify the actual fork as well as the upstream public project.
    private val userAgent="Wavefold/${BuildConfig.VERSION_NAME} (BitChord-derived metadata client; https://github.com/TeamBitChord/BitChord)"
    suspend fun search(entity:String,query:String,limit:Int):String? = gate.withLock {
        if(entity !in setOf("recording","artist")) return@withLock null
        if(SystemClock.elapsedRealtime()<retryAfter) return@withLock null
        val wait=1500-(SystemClock.elapsedRealtime()-last)
        if(wait>0)delay(wait)
        if(SystemClock.elapsedRealtime()<retryAfter)return@withLock null
        last=SystemClock.elapsedRealtime()
        val url="https://musicbrainz.org/ws/2/$entity/".toHttpUrl().newBuilder()
            .addQueryParameter("fmt","json").addQueryParameter("limit",limit.coerceIn(1,100).toString())
            .addQueryParameter("query",query.take(400)).build()
        val call=client.newCall(Request.Builder().url(url).header("User-Agent",userAgent).header("Accept","application/json").build())
        val result=suspendCancellableCoroutine<Pair<Int,String?>> { cont ->
            cont.invokeOnCancellation { call.cancel() }
            call.enqueue(object:Callback {
                override fun onFailure(call:Call,e:IOException){if(cont.isActive)cont.resume(0 to null)}
                override fun onResponse(call:Call,response:Response){
                    response.use { r ->
                        val body=runCatching { if(!r.isSuccessful)null else r.body?.source()?.let {
                            if(it.request(2_000_001L))null else it.readUtf8()
                        }}.getOrNull()
                        if(cont.isActive)cont.resume(r.code to body)
                    }
                }
            })
        }
        if(result.second==null) retryAfter=SystemClock.elapsedRealtime()+(if(result.first in setOf(429,503))120_000L else 30_000L)
        result.second
    }
}
