package app.wavefold.player.data

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ProcessLifecycleOwner
import app.wavefold.player.data.model.Song
import app.wavefold.player.data.model.ArtistRef
import app.wavefold.player.data.settings.AppSettings
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONArray
import org.json.JSONObject
import java.security.MessageDigest
import java.util.Locale

/** Separate per-file credited-performer index, never changes album ownership. */
internal object LocalTrackCreditRepository {
    private const val SPACE="wavefold_track_credits_v1"
    private val _updates=MutableStateFlow(0)
    val updates=_updates.asStateFlow()
    private val gate=Mutex()
    private val memory=object:LinkedHashMap<String,Entry?>(256,0.75f,true) {
        override fun removeEldestEntry(eldest:MutableMap.MutableEntry<String,Entry?>?)=size>8192
    }
    private data class Entry(val extras:List<String>,val retryAt:Long,val releaseKind:LocalReleaseKind?=null,val releaseKindChecked:Boolean=false,val artistNames:List<String> = emptyList(),val identitiesChecked:Boolean=false)
    private val digest=ThreadLocal.withInitial { MessageDigest.getInstance("SHA-256") }
    private val hex="0123456789abcdef"
    private fun key(song:Song):String? {
        val uri=song.localUri ?: return null
        val raw=listOf(uri,song.localDateModifiedSeconds.toString(),song.title,song.localFileArtist?:song.artist,
            song.albumName.orEmpty(),song.durationText.orEmpty()).joinToString("\u0000")
        val bytes=digest.get()!!.digest(raw.toByteArray())
        return buildString(64) { for(b in bytes) { val n=b.toInt() and 255;append(hex[n shr 4]);append(hex[n and 15]) } }
    }
    private fun load(context:Context,key:String):Entry? {
        synchronized(memory){if(memory.containsKey(key))return memory[key]}
        val result=runCatching { LocalMetadataDatabase.of(context).get(SPACE,key)?.let(::decode) }.getOrNull()
        synchronized(memory){memory[key]=result}
        return result
    }
    private fun decode(raw: String): Entry? = runCatching {
        val row = JSONObject(raw)
        val a = row.optJSONArray("extras")
        val names = (0 until (a?.length() ?: 0)).mapNotNull { index -> a?.optString(index)?.takeIf(String::isNotBlank) }
        val credits=row.optJSONArray("artistNames")
        val identities=(0 until (credits?.length() ?: 0)).mapNotNull { credits?.optString(it)?.takeIf(String::isNotBlank) }
        val kind = LocalReleaseKind.stored(row.optString("releaseKind"))
        // Recheck previously inconclusive results once with the revised resolver;
        // keep confirmed credits and classifications instead of wiping the cache.
        val checked = kind != null || row.optInt("releaseKindRevision") >= 2
        Entry(names, row.optLong("retryAt", 0),kind,checked,identities,row.has("artistNames"))
    }.getOrNull()

    /** Bounded read-ahead so projecting a library is not one query per track. */
    internal fun prefetch(context: Context, songs: List<Song>) {
        val keys = songs.mapNotNull(::key).distinct()
        val missing = synchronized(memory) { keys.filterNot(memory::containsKey) }
        if (missing.isEmpty()) return
        val rows = runCatching { LocalMetadataDatabase.of(context).getMany(SPACE, missing) }.getOrNull() ?: return
        synchronized(memory) {
            for (hash in missing) if (!memory.containsKey(hash)) memory[hash] = rows[hash]?.let(::decode)
        }
    }

    private fun save(context:Context,entries:Map<String,Entry>, changedSongs:List<Song>) {
        val values=entries.mapValues { (_,e)->JSONObject().put("extras",JSONArray(e.extras)).put("retryAt",e.retryAt).put("releaseKind",e.releaseKind?.name ?: JSONObject.NULL).put("releaseKindRevision",2).put("artistNames",JSONArray(e.artistNames)).toString() }
        runCatching{LocalMetadataDatabase.of(context).put(SPACE,values)}
        synchronized(memory){memory.putAll(entries)}
        if(changedSongs.isNotEmpty()) {
            LocalMediaRepository.noteChangedMetadata(changedSongs)
            _updates.value++
        }
    }
    fun applyCached(context:Context,song:Song):Song =
        applyCachedWithDeclared(context,song,LocalMediaRepository.duplicateArtistTag(context,song),LocalMediaRepository.cachedStructuredArtistNames(context,song))

    internal fun applyCachedWithDeclared(context:Context,song:Song,duplicateArtistByline:String?,embeddedArtists:List<String> = emptyList()):Song {
        if(song.localUri==null)return song
        val entry=key(song)?.let{load(context,it)}
        val catalogueKind = entry?.releaseKind?.name
        var tagged = if (song.localCatalogueReleaseType != catalogueKind) song.copy(localCatalogueReleaseType = catalogueKind) else song
        val effectiveKind = LocalReleaseKind.effective(tagged)?.name
        if (effectiveKind != tagged.localReleaseType) tagged = tagged.copy(localReleaseType = effectiveKind)
        val manual=LocalArtistTagWriter.manuallyEditedArtist(context,song)
        // Structured per-artist file values take precedence; exact catalogue
        // evidence is optional and must never override a manual artist edit.
        val names=embeddedArtists.ifEmpty { if(manual) emptyList() else entry?.artistNames.orEmpty() }
        if(names.isNotEmpty() && song.artists.isEmpty())tagged=tagged.copy(artists=names.map { ArtistRef(it) })
        if(manual)return tagged.copy(artist=song.localFileArtist?:song.artist)
        val observed=song.localFileArtist?:song.artist
        val original=duplicateArtistByline?.takeIf {
            LocalTrackCredits.containsCredits(it,observed)
        } ?: observed
        val extra=entry?.extras.orEmpty()
        val corrected=LocalTrackCredits.correctedByline(song.title,original,extra) ?: original
        val byline=LocalTrackCredits.displayByline(song.title,corrected,extra,song.localAlbumArtist,tagged.artists.map{it.name})
        return if(byline==song.artist && song.localFileArtist==original) tagged
        else if(byline==song.artist && original==observed) tagged
        else tagged.copy(artist=byline,localFileArtist=original)
    }
    private fun eligible(context:Context):Boolean {
        if(!AppSettings.onlineTrackMetadata.value ||
            !ProcessLifecycleOwner.get().lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED))return false
        return runCatching {
            val cm=context.getSystemService(ConnectivityManager::class.java)
            cm?.getNetworkCapabilities(cm.activeNetwork)?.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)==true
        }.getOrDefault(false)
    }
    private fun quoted(value:String)="\""+value.replace("\\","\\\\").replace("\"","\\\"")+"\""
    internal fun candidates(json:String):List<LocalTrackCredits.Candidate> {
        val rows=runCatching{JSONObject(json).optJSONArray("recordings")}.getOrNull()?:return emptyList()
        return (0 until rows.length()).mapNotNull { i->
            val row=rows.optJSONObject(i)?:return@mapNotNull null
            val title=row.optString("title")
            val length=row.optLong("length",0)
            if(title.isBlank() || length !in 1000..86_400_000)return@mapNotNull null
            val artists=row.optJSONArray("artist-credit")?:return@mapNotNull null
            val credits=(0 until artists.length()).mapNotNull{artists.optJSONObject(it)?.let { credit->credit.optString("name").takeIf(String::isNotBlank) ?: credit.optJSONObject("artist")?.optString("name")?.takeIf(String::isNotBlank) }}
            val releases=row.optJSONArray("releases")
            val titles=(0 until (releases?.length()?:0)).mapNotNull{releases?.optJSONObject(it)?.optString("title")?.takeIf(String::isNotBlank)}
            val kinds=(0 until (releases?.length()?:0)).mapNotNull { index ->
                val release=releases?.optJSONObject(index) ?: return@mapNotNull null
                val name=release.optString("title").takeIf(String::isNotBlank) ?: return@mapNotNull null
                val kind=LocalReleaseKind.fromTag(release.optJSONObject("release-group")?.optString("primary-type"))
                    ?: return@mapNotNull null
                name to kind
            }
            if(credits.isEmpty())null else LocalTrackCredits.Candidate(title,titles,((length+500)/1000).toInt(),credits,kinds,structured=true)
        }
    }

    suspend fun writeKnown(context:Context,songs:List<Song>) {
        if(!AppSettings.autoWriteTrackCredits.value ||
            !ProcessLifecycleOwner.get().lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) return
        for(song in songs) {
            currentCoroutineContext().ensureActive()
            if(!AppSettings.autoWriteTrackCredits.value ||
                !ProcessLifecycleOwner.get().lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED))return
            LocalArtistTagWriter.recoverIfNeeded(context,song)
            LocalMediaRepository.duplicateArtistTag(context,song,inspect=true)
            val updated=applyCached(context,song)
            val original=updated.localFileArtist?:song.localFileArtist?:song.artist
            if(LocalTrackCredits.realCorrection(original,updated.artist))
                LocalArtistTagWriter.tryWrite(context,song.copy(localFileArtist=original),updated.artist)
        }
    }

    private val albumResults=object:LinkedHashMap<String,List<LocalTrackCredits.Candidate>>(16,0.75f,true) {
        override fun removeEldestEntry(eldest:MutableMap.MutableEntry<String,List<LocalTrackCredits.Candidate>>?)=size>48
    }

    /** Bounded album searches; cached results and confirmed file credits never
     * need revalidation during scrolling. No network work outside foreground. */
    suspend fun enrich(context:Context,songs:List<Song>)=gate.withLock {
        if(!eligible(context))return@withLock
        data class Work(val song:Song,val hash:String,val target:LocalTrackCredits.Target,
                        val cached:Entry?,val updateCredits:Boolean)
        val now=System.currentTimeMillis()
        val groups=songs.mapNotNull { song->
            val manual=LocalArtistTagWriter.manuallyEditedArtist(context,song)
            val hash=key(song)?:return@mapNotNull null
            val cached=load(context,hash)
            val updateCredits=!manual && (cached==null || cached.retryAt<=now)
            val updateKind=song.localDeclaredReleaseType==null && LocalReleaseKind.fromTitle(song.albumName)==null && cached?.releaseKindChecked!=true
            val ambiguous=(song.localFileArtist?:song.artist).let { ',' in it || '&' in it || ';' in it || " x " in it.lowercase(Locale.ROOT) }
            val updateIdentities=!manual && ambiguous && song.artists.isEmpty() && cached?.identitiesChecked!=true
            if(!updateCredits && !updateKind && !updateIdentities)return@mapNotNull null
            val original=song.localFileArtist?:song.artist
            val album=song.albumName?.takeIf(String::isNotBlank)?:return@mapNotNull null
            val seconds=LocalAdvisoryMatch.seconds(song.durationText)?:return@mapNotNull null
            Work(song,hash,LocalTrackCredits.Target(song.title,original,album,seconds),cached,updateCredits)
        }.distinctBy{it.hash}.groupBy{LocalTrackCredits.lead(it.target.artist).lowercase(Locale.ROOT) to it.target.album.orEmpty().lowercase(Locale.ROOT)}
        for(group in groups.values) {
            currentCoroutineContext().ensureActive()
            if(!eligible(context))return@withLock
            val first=group.first().target
            val album=first.album.orEmpty()
            val lead=LocalTrackCredits.lead(first.artist)
            if(lead.isBlank())continue
            val query="release:${quoted(album)} AND artist:${quoted(lead)}"
            val rows=albumResults[query] ?: run {
                val musicBrainz=MusicBrainzMetadataClient.search("recording",query,100)?.let(::candidates)
                val primary=musicBrainz.orEmpty()
                val needsFallback=group.any { it.updateCredits && LocalTrackCredits.match(it.target,primary)==null }
                val alternative=if(needsFallback)LocalCatalogueAdvisory.lookupCreditsByAlbum(context,lead,album) else null
                if(musicBrainz==null && alternative==null)return@withLock
                val result=(primary+alternative.orEmpty()).distinct()
                albumResults[query]=result
                result
            }
            val found=LinkedHashMap<String,Entry>()
            for(work in group) {
                currentCoroutineContext().ensureActive()
                val names=if(work.updateCredits) LocalTrackCredits.match(work.target,rows) else null
                val kind=LocalTrackCredits.releaseKind(work.target,rows) ?: work.cached?.releaseKind
                val retryAt=when {
                    !work.updateCredits -> work.cached?.retryAt ?: Long.MAX_VALUE
                    names!=null -> Long.MAX_VALUE
                    else -> now+7L*24*60*60*1000
                }
                val identities=LocalTrackCredits.structuredCredits(work.target,rows) ?: work.cached?.artistNames.orEmpty()
                found[work.hash]=Entry(names ?: work.cached?.extras.orEmpty(),retryAt,kind,true,identities,true)
            }
            // Make affected track identities available before the revision
            // notification wakes the UI projection collector.
            save(context,found,group.filter { found[it.hash]?.let { entry -> entry.extras.isNotEmpty() || entry.releaseKind!=null || entry.artistNames.isNotEmpty() } == true }.map { it.song })
            if(AppSettings.autoWriteTrackCredits.value) for(work in group) {
                if(!eligible(context))return@withLock
                if(!work.updateCredits || LocalArtistTagWriter.manuallyEditedArtist(context,work.song))continue
                val corrected=applyCached(context,work.song)
                val original=corrected.localFileArtist?:work.song.localFileArtist?:work.song.artist
                if(LocalTrackCredits.realCorrection(original,corrected.artist))
                    LocalArtistTagWriter.tryWrite(context,work.song.copy(localFileArtist=original),corrected.artist)
            }
        }
    }
}
