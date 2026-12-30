package app.wavefold.player.data.innertube

import java.io.IOException

/**
 * Compatibility boundary for retired online playback IDs. Local and addon media
 * are resolved by their own sources, not here. No transport, cache, JS engine or
 * authentication is initialized. Existing downloaded files remain readable.
 */
object StreamResolver {
    private const val RETIRED = "Music service no longer supported"
    suspend fun resolve(videoId:String):String = throw PermanentlyUnplayableException(RETIRED)
    suspend fun resolveForDownload(videoId:String,maxKbps:Int,requireM4a:Boolean=false):Stream =
        throw PermanentlyUnplayableException(RETIRED)
    fun forgetResolved() = Unit
    fun onSessionChanged() = Unit
    fun onPlaybackRefused(url:String,responseCode:Int) = Unit
    fun mediaHeadersFor(url:String):Map<String,String> = emptyMap()
    fun loudnessDbFor(videoId:String):Double? = null
    suspend fun signatureTimestamp(videoId:String):Int? = null
    suspend fun contentLength(videoId:String):Long? = null
    class PermanentlyUnplayableException(reason:String):IOException(reason)
    // Keep the local file container descriptor for old download records.
    class Stream(val url:String,val kbps:Int,val mimeType:String,val loudnessDb:Double?=null) {
        val downloadExtension:String get()=if("mp4" in mimeType || "m4a" in mimeType)"m4a" else "webm"
        val downloadMimeType:String get()=if(downloadExtension=="m4a")"audio/mp4" else "audio/webm"
    }
}
