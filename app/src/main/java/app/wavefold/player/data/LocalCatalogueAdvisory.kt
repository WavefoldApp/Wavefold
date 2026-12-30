package app.wavefold.player.data

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.SystemClock
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ProcessLifecycleOwner
import app.wavefold.player.data.model.Song
import app.wavefold.player.data.settings.AppSettings
import kotlinx.coroutines.delay
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import okhttp3.Call
import okhttp3.Callback
import okhttp3.Response
import java.io.IOException
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.security.MessageDigest
import java.util.Locale
import java.util.concurrent.TimeUnit

/**
 * Optional public catalogue metadata search. No preview, artwork, audio, local
 * path, account token or listening history is sent or downloaded. Positive
 * and negative results are cached on-device with a hashed metadata key.
 */
internal object LocalCatalogueAdvisory {
    private const val CACHE = "wavefold_catalogue_advisory_v2"
    private const val LEGACY_CACHE = "wavefold_catalogue_advisory_v1"
    // Apple publishes an approximate 20 calls/min limit. Keep below it.
    private const val GAP_MS = 3100L
    private val gate = Mutex()
    private var lastRequest = 0L
    @Volatile private var retryAfter = 0L
    private val artistGates = Array(16) { Mutex() }
    private val client = OkHttpClient.Builder().callTimeout(8, TimeUnit.SECONDS)
        .connectTimeout(4, TimeUnit.SECONDS).readTimeout(5, TimeUnit.SECONDS)
        .followRedirects(false).followSslRedirects(false).build()
    private val _updates = MutableStateFlow(0)
    val updates = _updates.asStateFlow()

    private fun identity(song: Song): LocalAdvisoryMatch.Identity? =
        song.localUri?.takeIf { it.startsWith("file://") || it.startsWith("content://") }
            ?.let { LocalAdvisoryMatch.identity(song.title,song.localFileArtist?:song.artist,song.albumName,song.durationText) }

    private fun store(context: Context) = LocalMetadataDatabase.of(context).also {
        it.migratePreferences(context,CACHE,listOf(CACHE,LEGACY_CACHE))
    }
    private val session = java.util.UUID.randomUUID().toString()
    private val inFlight = java.util.concurrent.ConcurrentHashMap.newKeySet<String>()
    private val hex = "0123456789abcdef"
    private fun key(id: LocalAdvisoryMatch.Identity): String {
        val bytes = MessageDigest.getInstance("SHA-256").digest(id.toString().toByteArray(Charsets.UTF_8))
        return buildString(bytes.size * 2) {
            for (byte in bytes) {
                val value = byte.toInt() and 255
                append(hex[value shr 4]); append(hex[value and 15])
            }
        }
    }

    private data class Entry(val rating: LocalAdvisoryMatch.Rating?, val completedVersion: Boolean, val attemptedSession: Boolean)
    private val memory = object : LinkedHashMap<LocalAdvisoryMatch.Identity, Entry?>(256,0.75f,true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<LocalAdvisoryMatch.Identity,Entry?>?) = size > 16384
    }
    private data class ArtistCatalogue(val expires: Long, val rows: List<LocalAdvisoryMatch.Candidate>)
    // Sharded gates avoid duplicate lookups for the same artist while
    // allowing the playing track to interleave with unrelated lookups.
    private val artistCatalogues = object : LinkedHashMap<String,ArtistCatalogue>(16,0.75f,true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String,ArtistCatalogue>?) = size > 64
    }
    private fun entry(context: Context, id: LocalAdvisoryMatch.Identity): Entry? {
        synchronized(memory) {
            if (memory.containsKey(id)) return memory[id]
        }
        val parts = runCatching { store(context).get(CACHE,key(id)) }.getOrNull()?.split(':')
        fun decode(s: String): Boolean? = when (s) { "1" -> true; "0" -> false; else -> null }
        val result = if (parts != null && parts.size in 3..5 && parts[0].toLongOrNull() != null) {
            val rawMode = parts.getOrNull(3).orEmpty()
            val mode = rawMode.substringBefore('@')
            val rating = LocalAdvisoryMatch.Rating(decode(parts[1]),decode(parts[2]),LocalReleaseKind.stored(parts.getOrNull(4))?.name,mode in setOf("probable7","probable8","probable9"))
                .takeIf { it.track != null || it.release != null || it.releaseKind != null }
            // Confirmed ratings remain usable offline. A new process
            // revalidates them after new and unresolved identities, while
            // the persisted session marker prevents repeated requests.
            Entry(rating, rating?.track == true || (rating?.track != null && mode in setOf("full9","probable9")),
                rawMode.substringAfter('@',"")==session)
        } else null
        synchronized(memory) {
            if (memory.containsKey(id)) return memory[id]
            memory[id] = result
            return result
        }
    }
    private const val EXACT = "wavefold_catalogue_exact_track_v1"
    private fun exactKey(id: LocalAdvisoryMatch.Identity, trackId: Long) = "${key(id)}:$trackId"
    private fun exactEntry(context: Context,id: LocalAdvisoryMatch.Identity,trackId: Long): Entry? {
        val raw=runCatching { LocalMetadataDatabase.of(context).get(EXACT,exactKey(id,trackId)) }.getOrNull() ?: return null
        val parts=raw.split(':')
        if (parts.size!=4) return null
        fun decode(raw:String):Boolean?=when(raw){"1"->true;"0"->false;else->null}
        val rating=LocalAdvisoryMatch.Rating(decode(parts[0]),decode(parts[1]),LocalReleaseKind.stored(parts[3])?.name)
            .takeIf { it.track!=null || it.release!=null || it.releaseKind!=null }
        return Entry(rating, rating?.track!=null, parts[2].substringAfter('@',"")==session)
    }
    private fun writeExact(context:Context,id:LocalAdvisoryMatch.Identity,trackId:Long,rating:LocalAdvisoryMatch.Rating?) {
        fun b(v:Boolean?)=when(v){true->"1";false->"0";null->"?"}
        val prior=exactEntry(context,id,trackId)?.rating
        val resolved=if(rating?.track!=null) rating else prior ?: rating
        val mode=if(resolved?.track!=null)"confirmed@$session" else "pending@$session"
        runCatching { LocalMetadataDatabase.of(context).put(EXACT,mapOf(exactKey(id,trackId) to
            "${b(resolved?.track)}:${b(resolved?.release)}:$mode:${resolved?.releaseKind.orEmpty()}")) }
        if(resolved!=prior) _updates.update { it+1 }
    }
    fun cached(context: Context, song: Song, trackId:Long?=null): LocalAdvisoryMatch.Rating? =
        identity(song)?.let { if(trackId==null) entry(context,it)?.rating else exactEntry(context,it,trackId)?.rating }

    /** Read only the existing release-kind projection; never classify or
     * fetch content advisories. Match the same legacy/exact cache keys. */
    internal fun cachedReleaseKinds(context: Context, songs: List<Song>, tags: List<ExplicitAudioTags.FileTags?>): List<String?> {
        val lookups = songs.mapIndexed { index, song ->
            if (song.localReleaseType != null) null else identity(song)?.let { id ->
                val exact = tags[index]?.catalogueTrackId
                if (exact != null) EXACT to exactKey(id, exact) else CACHE to key(id)
            }
        }
        val regular = lookups.filterNotNull().filter { it.first == CACHE }.map { it.second }
        val exact = lookups.filterNotNull().filter { it.first == EXACT }.map { it.second }
        val old = if (regular.isEmpty()) emptyMap() else runCatching { store(context).getMany(CACHE, regular) }.getOrDefault(emptyMap())
        val pinned = if (exact.isEmpty()) emptyMap() else runCatching { LocalMetadataDatabase.of(context).getMany(EXACT, exact) }.getOrDefault(emptyMap())
        return lookups.map { lookup ->
            val raw = lookup?.let { (space, hash) ->
                if (space == CACHE) old[hash]?.split(':')?.takeIf { it.size in 3..5 && it[0].toLongOrNull() != null }?.getOrNull(4)
                else pinned[hash]?.split(':')?.takeIf { it.size == 4 }?.get(3)
            }
            LocalReleaseKind.stored(raw)?.name
        }
    }

    fun applyCached(context: Context, song: Song, declared: Boolean? = null, trackId: Long? = null): Song {
        val rating = cached(context,song,trackId)
        // An edition-specific identifier takes precedence over an earlier
        // probable original classification shared by identical metadata.
        if (rating==null) return if(trackId!=null && song.isExplicit!=declared)
            song.copy(isExplicit=declared,localReleaseExplicit=null) else song
        val track = LocalAdvisoryMatch.resolveTrack(declared,rating.track,if(trackId==null) song.isExplicit else null)
        val release = rating.release ?: song.localReleaseExplicit
        val kind = song.localReleaseType ?: rating.releaseKind
        return if (track == song.isExplicit && release == song.localReleaseExplicit && kind == song.localReleaseType) song
            else song.copy(isExplicit = track,localReleaseExplicit = release,localReleaseType = kind)
    }

    @Synchronized
    private fun write(context: Context, matches: Map<LocalAdvisoryMatch.Identity,LocalAdvisoryMatch.Rating?>, batch: Boolean = false) {
        if (matches.isEmpty()) return
        val now = System.currentTimeMillis()
        fun b(value: Boolean?) = when (value) { true -> "1"; false -> "0"; null -> "?" }
        val values = LinkedHashMap<String,String>()
        val updated = LinkedHashMap<LocalAdvisoryMatch.Identity,Entry>()
        var changed=false
        matches.forEach { (id,newRating) ->
            val oldEntry = entry(context,id)
            val old = oldEntry?.rating
            val verified=if(LocalAdvisoryMatch.conclusiveEarly(newRating))newRating?.track else null
            // Preserve a previously established rating when this run has
            // only incomplete results. A conclusive original-release match
            // may correct old cached metadata; a broad clean result cannot.
            val rating = LocalAdvisoryMatch.Rating(verified ?: old?.track?.takeIf { oldEntry?.completedVersion==true },
                if(verified!=null || oldEntry?.completedVersion!=true) newRating?.release ?: old?.release else old?.release,
                newRating?.releaseKind ?: old?.releaseKind,
                if(verified!=null)newRating?.inferred==true else old?.inferred==true)
                .takeIf { it.track != null || it.release != null || it.releaseKind != null }
            val confirmed = LocalAdvisoryMatch.conclusiveEarly(newRating) || oldEntry?.completedVersion == true
            val mode = if (confirmed) (if(rating?.inferred==true)"probable9@$session" else "full9@$session") else "pending9@$session"
            changed=changed || old!=rating
            values[key(id)] = "${if (confirmed) Long.MAX_VALUE else now}:${b(rating?.track)}:${b(rating?.release)}:$mode:${rating?.releaseKind.orEmpty()}"
            updated[id] = Entry(rating,confirmed,true)
        }
        runCatching { store(context).put(CACHE,values) }
        synchronized(memory) { memory.putAll(updated) }
        if (changed) _updates.update { it+1 }
    }

    internal fun retryDelayMs(context: Context): Long? {
        if (!eligible(context)) return null
        return (retryAfter - SystemClock.elapsedRealtime()).takeIf { it > 0 }
    }
    internal fun online(context: Context): Boolean = runCatching {
        val cm = context.getSystemService(ConnectivityManager::class.java)
        cm?.getNetworkCapabilities(cm.activeNetwork)?.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED) == true
    }.getOrDefault(false)
    private fun eligible(context: Context): Boolean = AppSettings.onlineTrackMetadata.value &&
        ProcessLifecycleOwner.get().lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED) && online(context)
    internal fun connectionChanges(context:Context): kotlinx.coroutines.flow.Flow<Boolean> =
        kotlinx.coroutines.flow.callbackFlow {
            val manager=context.getSystemService(ConnectivityManager::class.java)
            trySend(online(context))
            val callback=object:ConnectivityManager.NetworkCallback() {
                override fun onCapabilitiesChanged(network:android.net.Network,caps:NetworkCapabilities) {
                    trySend(online(context))
                }
                override fun onLost(network:android.net.Network) { trySend(online(context)) }
            }
            val registered=runCatching { manager?.registerDefaultNetworkCallback(callback);manager!=null }.getOrDefault(false)
            awaitClose { if(registered) runCatching { manager?.unregisterNetworkCallback(callback) } }
        }
    /** Single throttled request. No audio/artwork URLs are used. */
    private fun catalogueCountry() = Locale.getDefault().country.takeIf { it.length == 2 } ?: "US"
    private fun alternativeCountry() = if (catalogueCountry().equals("US",true)) "BR" else "US"
    private suspend fun request(context: Context, route: String, parameters: Map<String,String>): List<JSONObject>? = gate.withLock {
        if (!eligible(context) || SystemClock.elapsedRealtime() < retryAfter) return@withLock null
        val wait = GAP_MS - (SystemClock.elapsedRealtime() - lastRequest)
        if (wait > 0) delay(wait)
        if (!eligible(context) || SystemClock.elapsedRealtime() < retryAfter) return@withLock null
        lastRequest = SystemClock.elapsedRealtime()
        val country = parameters["country"] ?: catalogueCountry()
        val url = "https://itunes.apple.com/$route".toHttpUrl().newBuilder()
            .addQueryParameter("country",country).apply {
                for ((name,value) in parameters) if (name != "country") addQueryParameter(name,value.take(240))
            }.build()
        val call = client.newCall(Request.Builder().url(url).header("Accept","application/json").build())
        val response = suspendCancellableCoroutine<Pair<Int,List<JSONObject>?>> { continuation ->
            continuation.invokeOnCancellation { call.cancel() }
            call.enqueue(object : Callback {
                override fun onFailure(call: Call, e: IOException) {
                    if (continuation.isActive) continuation.resume(0 to null)
                }
                override fun onResponse(call: Call, response: Response) {
                    response.use { result ->
                        val rows = runCatching {
                            if (!result.isSuccessful) return@runCatching null
                            val body = result.body ?: return@runCatching null
                            val source = body.source()
                            if (source.request(2_000_001L)) return@runCatching null
                            val array = JSONObject(source.readUtf8()).optJSONArray("results") ?: return@runCatching null
                            buildList<JSONObject> {
                                for (i in 0 until array.length()) array.optJSONObject(i)?.let { add(it) }
                            }
                        }.getOrNull()
                        if (continuation.isActive) continuation.resume(result.code to rows)
                    }
                }
            })
        }
        if (response.second == null) retryAfter = SystemClock.elapsedRealtime() +
            (if (response.first == 429) 120_000L else 30_000L)
        response.second
    }

    private fun candidates(rows: List<JSONObject>): List<LocalAdvisoryMatch.Candidate> = buildList {
        for (row in rows) {
            if (row.optString("kind") != "song") continue
            val duration = row.optLong("trackTimeMillis",0)
            if (duration !in 1000..86_400_000L) continue
            val seconds = ((duration + 500) / 1000).toInt()
            val id = LocalAdvisoryMatch.identity(row.optString("trackName"), row.optString("artistName"),
                row.optString("collectionName"), "${seconds/60}:${seconds%60}") ?: continue
            val kind = LocalReleaseKind.fromTitle(row.optString("collectionName"))
                ?: LocalReleaseKind.ALBUM.takeIf { row.optInt("trackCount",0) >= 7 }
            add(LocalAdvisoryMatch.Candidate(id,LocalAdvisoryMatch.rating(row.optString("trackExplicitness")),
                LocalAdvisoryMatch.rating(row.optString("collectionExplicitness")),kind?.name,
                row.optString("trackExplicitness").equals("cleaned",true)))
        }
    }

    /** Metadata-only credit fallback, sharing the same public Apple gate. */
    internal suspend fun lookupCreditsByAlbum(context:Context,lead:String,album:String):List<LocalTrackCredits.Candidate>? {
        val rows=request(context,"search",mapOf("term" to "$lead $album","media" to "music","entity" to "song",
            "explicit" to "Yes","limit" to "100")) ?: return null
        return rows.mapNotNull { row->
            if(row.optString("kind")!="song")return@mapNotNull null
            val time=row.optLong("trackTimeMillis",0)
            if(time !in 1000..86_400_000)return@mapNotNull null
            val title=row.optString("trackName");val artist=row.optString("artistName")
            val release=row.optString("collectionName")
            if(title.isBlank() || artist.isBlank() || release.isBlank())return@mapNotNull null
            LocalTrackCredits.Candidate(title,listOf(release),((time+500)/1000).toInt(),
                LocalTrackCredits.catalogueCredits(title,artist,lead))
        }
    }

    private class Budget(private val maximum: Int) {
        private var used = 0
        fun take(): Boolean = if (used >= maximum) false else { used++; true }
    }

    private suspend fun artistSongs(context: Context, name: String, budget: Budget): List<LocalAdvisoryMatch.Candidate>? {
        val key = LocalAdvisoryMatch.key(name)
        return artistGates[(key.hashCode() and Int.MAX_VALUE) % artistGates.size].withLock {
        synchronized(artistCatalogues) { artistCatalogues[key] }?.takeIf { it.expires >= SystemClock.elapsedRealtime() }?.let { return@withLock it.rows }
        if (!budget.take()) return@withLock null
        val artists = request(context,"search",mapOf("term" to name,"media" to "music","entity" to "musicArtist",
            "attribute" to "artistTerm","limit" to "25")) ?: return@withLock null
        val artistId = LocalAdvisoryMatch.artistId(name,artists.map {
            LocalAdvisoryMatch.Artist(it.optString("artistName"),it.optLong("artistId",0))
        })
        val result = if (artistId == null) emptyList() else {
            if (!budget.take()) return@withLock null
            candidates(request(context,"lookup",mapOf("id" to artistId.toString(),"entity" to "song",
                "limit" to "200")) ?: return@withLock null)
        }
        synchronized(artistCatalogues) {
            artistCatalogues[key] = ArtistCatalogue(SystemClock.elapsedRealtime() + 30 * 60_000,result)
        }
        result
        }
    }

    private data class ArtistReleases(val expires:Long,val rows:List<LocalAdvisoryMatch.Album>)
    private val releaseCatalogues=object:LinkedHashMap<Pair<String,String>,ArtistReleases>(16,0.75f,true) {
        override fun removeEldestEntry(eldest:MutableMap.MutableEntry<Pair<String,String>,ArtistReleases>?)=size>64
    }
    private fun albumCandidates(rows:List<JSONObject>):List<LocalAdvisoryMatch.Album> = rows.mapNotNull { row ->
        val id=row.optLong("collectionId",0)
        if(id<=0)return@mapNotNull null
        LocalAdvisoryMatch.Album(row.optString("collectionName"),row.optString("artistName"),id,
            LocalAdvisoryMatch.rating(row.optString("collectionExplicitness")))
    }
    /** Apple's search may return only the censored release in both BR and US,
     * while the documented artist-ID album lookup returns BOTH editions.
     * Keep that metadata cache per artist/storefront, not per track. */
    private suspend fun artistReleases(context:Context,artist:String,seed:List<JSONObject>,
        country:String,budget:Budget):List<LocalAdvisoryMatch.Album>? {
        val key=LocalAdvisoryMatch.key(artist) to country
        val shard=artistGates[(key.hashCode() and Int.MAX_VALUE)%artistGates.size]
        return shard.withLock {
            synchronized(releaseCatalogues) { releaseCatalogues[key] }?.takeIf {
                it.expires>=SystemClock.elapsedRealtime()
            }?.let { return@withLock it.rows }
            fun id(rows:List<JSONObject>) = LocalAdvisoryMatch.artistId(artist,rows.map {
                LocalAdvisoryMatch.Artist(it.optString("artistName"),it.optLong("artistId",0))
            })
            val artistId=id(seed) ?: run {
                if(!budget.take()) return@withLock null
                val response=request(context,"search",mapOf("term" to artist,"media" to "music",
                    "entity" to "musicArtist","attribute" to "artistTerm","limit" to "25","country" to country)) ?: return@withLock null
                id(response)
            }
            val result=if(artistId==null) emptyList() else {
                if(!budget.take()) return@withLock null
                albumCandidates(request(context,"lookup",mapOf("id" to artistId.toString(),"entity" to "album",
                    "country" to country,"explicit" to "Yes","limit" to "200")) ?: return@withLock null)
            }
            synchronized(releaseCatalogues) { releaseCatalogues[key]=ArtistReleases(SystemClock.elapsedRealtime()+30*60_000,result) }
            result
        }
    }

    /**
     * Walk every selected identity in bounded batches. Each release uses a
     * targeted search, the artist-ID discography and exact release lookups.
     * Only confirmed evidence is published; inconclusive results retry on a
     * later process, without removing previously confirmed badges.
     */
    suspend fun enrich(context: Context, songs: List<Song>, maxRequests: Int = Int.MAX_VALUE, playing: Boolean = false, onlyNew: Boolean = false, revalidate:Boolean=false, quickOnly:Boolean=false) {
        if (!eligible(context)) return
        val budget = Budget(maxRequests)
        val searches = object : LinkedHashMap<Map<String,String>,List<JSONObject>>(16,0.75f,true) {
            override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Map<String,String>,List<JSONObject>>?) = size > 12
        }
        suspend fun search(parameters: Map<String,String>): List<JSONObject>? {
            searches[parameters]?.let { return it }
            if (!budget.take()) return null
            return request(context,"search",parameters)?.also { searches[parameters] = it }
        }
        fun pending(id: LocalAdvisoryMatch.Identity): Boolean {
            val cached = entry(context,id)
            return LocalAdvisoryMatch.needsLookup(cached!=null,cached?.completedVersion==true,
                cached?.attemptedSession==true,onlyNew,revalidate)
        }
        data class Target(val id: LocalAdvisoryMatch.Identity, val song: Song, val exactId:Long?=null)
        fun lookupName(song: Song): String = song.localAlbumArtist
            ?.takeIf { it.isNotBlank() && LocalAdvisoryMatch.key(it) !in setOf("various artists","vários artistas") }
            ?.takeIf { it.isNotBlank() }
            ?: LocalAdvisoryMatch.leadArtist(song.artist).ifBlank { song.artist }
        val claimed = ArrayList<String>()
        try {
        val targets = songs.asSequence().mapNotNull { song ->
            val id = identity(song) ?: return@mapNotNull null
            if (LocalMediaRepository.cachedDeclaredRating(context,song)!=null) return@mapNotNull null
            var exactId=LocalMediaRepository.cachedCatalogueTrackId(context,song)
            if(exactId==null && pending(id) && !quickOnly) exactId=LocalMediaRepository.exactCatalogueTrackId(context,song)
            if (LocalMediaRepository.cachedDeclaredRating(context,song)!=null) return@mapNotNull null
            val needs=if(exactId!=null) {
                val exact=exactEntry(context,id,exactId)
                LocalAdvisoryMatch.needsLookup(exact!=null,exact?.completedVersion==true,
                    exact?.attemptedSession==true,onlyNew,revalidate)
            } else pending(id)
            val claim="${key(id)}:${exactId?.toString().orEmpty()}"
            if (needs && (!playing || inFlight.add(claim))) {
                if(playing) claimed.add(claim)
                Target(id,song,exactId)
            } else null
        }.distinctBy { it.id to it.exactId }.toList()
        // Exact embedded track IDs are resolved in bounded batches and stored
        // separately. They can never override another local file's edition.
        for (batch in targets.filter { it.exactId!=null }.chunked(50)) {
            if (!eligible(context) || !budget.take()) return
            val ids=batch.mapNotNull { it.exactId }.distinct()
            val primary=request(context,"lookup",mapOf("id" to ids.joinToString(","))) ?: return
            val present=primary.map { it.optLong("trackId",0) }.toSet()
            val missingIds=ids.filterNot { it in present }
            val rows=if(missingIds.isNotEmpty() && budget.take())
                primary+request(context,"lookup",mapOf("id" to missingIds.joinToString(","),"country" to alternativeCountry())).orEmpty()
            else primary
            for (target in batch) {
                val exact=target.exactId ?: continue
                val evidence=candidates(rows.filter { it.optLong("trackId",0)==exact })
                val rating=LocalAdvisoryMatch.Index(evidence).match(target.id,exactEdition=true)
                writeExact(context,target.id,exact,rating)
            }
        }
        // Resolve one release at a time, not all artists before the first
        // difficult release. Avoid starvation on large libraries. An artist
        // lookup's "top songs" is not a complete discography.
        val groups = targets.filter { it.exactId == null }.groupBy {
            LocalAdvisoryMatch.key(lookupName(it.song)) to it.id.album
        }.values
        fun publish(targets: List<Target>, rows: List<LocalAdvisoryMatch.Candidate>, final: Boolean = false): List<Target> {
            val index = LocalAdvisoryMatch.Index(rows)
            val matches = targets.associate { it.id to index.match(it.id,preferOriginal=true) }
            val saved = if (final) matches else matches.filterValues(LocalAdvisoryMatch::conclusiveEarly)
            write(context,saved,batch=!playing)
            return targets.filter { !LocalAdvisoryMatch.conclusiveEarly(matches[it.id]) }
        }
        for (group in groups) {
            if (!eligible(context)) return
            val work = group.filter { pending(it.id) }
            if(work.isEmpty()) continue
            val first = work.first().song
            val album=first.albumName.orEmpty()
            val lead=lookupName(first)
            val trackLead=LocalAdvisoryMatch.leadArtist(first.localFileArtist?:first.artist).ifBlank { lead }
            val firstTerm=if(album.isBlank() || work.size==1) "$trackLead ${LocalAdvisoryMatch.searchTitle(first.title)}"
                else "$lead $album"
            val base=mapOf("media" to "music","entity" to "song","explicit" to "Yes","limit" to "100")
            val quick=search(base+("term" to firstTerm)) ?: return
            var evidence=candidates(quick)
            var remaining=publish(work,evidence)
            if(remaining.isEmpty() || quickOnly) continue

            // A search can return a sanitized edition even when explicit=Yes.
            // Locate the release IDs and retrieve all tracks, preferring
            // explicit releases. Also use the alternate storefront; the
            // catalogue differs by country.
            if(album.isNotBlank()) {
                val albumParams=mapOf("term" to "$lead $album","media" to "music","entity" to "album",
                    "explicit" to "Yes","limit" to "100")
                val seen=mutableSetOf<Pair<Long,String?>>()
                suspend fun fetchAlbums(rows:List<LocalAdvisoryMatch.Album>,country:String?=null): Boolean {
                    val ids=LocalAdvisoryMatch.albumIdsForLookup(album,lead,rows)
                    for(id in ids) {
                        if(!seen.add(id to country)) continue
                        if(!budget.take()) return false
                        val parameters=mapOf("id" to id.toString(),"entity" to "song","limit" to "200")
                        val tracks=request(context,"lookup",if(country==null)parameters else parameters+("country" to country)) ?: return false
                        evidence=(evidence+candidates(tracks)).distinct()
                        remaining=publish(remaining,evidence)
                        if(remaining.isEmpty()) break
                    }
                    return true
                }
                // Confirmed on real metadata: US artist-ID discography exposes
                // originals omitted by keyword search in BOTH storefronts.
                val discography=artistReleases(context,lead,quick,"US",budget) ?: return
                if(!fetchAlbums(discography,"US")) return
                if(remaining.isNotEmpty() && catalogueCountry()!="US") {
                    val local=artistReleases(context,lead,quick,catalogueCountry(),budget) ?: return
                    if(!fetchAlbums(local,catalogueCountry())) return
                }
                if(remaining.isNotEmpty()) {
                    val found=search(albumParams) ?: return
                    if(!fetchAlbums(albumCandidates(found))) return
                }
                if(remaining.isNotEmpty()) {
                    val alternate=search(albumParams+("country" to alternativeCountry())) ?: return
                    if(!fetchAlbums(albumCandidates(alternate),alternativeCountry())) return
                }
            }
            if(remaining.isEmpty()) continue
            // Query the actual track before spending requests on an artist's
            // top 200. Preserve version labels, and consider credited guests.
            for(target in remaining) {
                if(!eligible(context)) return
                if(!pending(target.id)) continue
                val track=target.song
                val name=LocalAdvisoryMatch.leadArtist(track.localFileArtist?:track.artist).ifBlank {lead}
                val title=LocalAdvisoryMatch.searchTitle(track.title)
                val params=base+("term" to "$name $title")
                var rows=evidence
                for(query in listOf(params,params+("country" to alternativeCountry()),
                    base+mapOf("term" to title,"attribute" to "songTerm"))) {
                    val match=LocalAdvisoryMatch.Index(rows).match(target.id,preferOriginal=true)
                    if(LocalAdvisoryMatch.conclusiveEarly(match)) break
                    val response=search(query) ?: return
                    rows=(rows+candidates(response)).distinct()
                }
                if(!LocalAdvisoryMatch.conclusiveEarly(LocalAdvisoryMatch.Index(rows).match(target.id,preferOriginal=true))) {
                    val byArtist=artistSongs(context,name,budget) ?: return
                    rows=(rows+byArtist).distinct()
                }
                publish(listOf(target),rows,final=true)
            }
        }
        } finally {
            claimed.forEach { inFlight.remove(it) }
        }
    }
}
