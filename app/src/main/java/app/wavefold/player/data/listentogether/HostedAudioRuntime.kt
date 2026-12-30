package app.wavefold.player.data.listentogether
import android.content.Context
import android.net.Uri
import java.io.File
import app.wavefold.player.data.model.Song
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Inert compatibility boundary for an upgrade from the retired private-room preview.
 * No host, client, network, decoder, scheduler or room cache is created. */
@Suppress("UNUSED_PARAMETER")
internal object HostedAudioRuntime {
    enum class StreamPhase { IDLE, MANIFEST, BUFFERING, READY, FAILED }

    data class Ui(val enabled:Boolean=false,val host:Boolean=false,
        val sessionEpoch:Long=0,val uploading:Int?=null,val downloading:Boolean=false,val pendingTitle:String?=null,
        val activeTitle:String?=null,val sent:Boolean=false,val failed:Boolean=false,
        val ready:Int=0,val participants:Int=0, val batchDone:Int=0, val batchTotal:Int=0,
        val queue:List<HostedAudioWire.QueueEntry> = emptyList(), val permissions:HostedAudioWire.Permissions=HostedAudioWire.Permissions(),
        val roomTitle:String="",val activeArtist:String="",val activeArtwork:Uri?=null,
        val phase:StreamPhase=StreamPhase.IDLE,val playing:Boolean=false,val retryGeneration:Long=0L,val directAudio:Boolean=false, val lyricsRevision:Long=0L,val activeId:String?=null)
    val ui=MutableStateFlow(Ui()).asStateFlow()
    fun cleanupStale(context:Context) {
        runCatching { File(context.cacheDir,"wavefold-private-audio").deleteRecursively() }
    }
    fun requestGuestControl(action:HostedAudioWire.ControlAction,target:String?=null,to:String?=null,position:Long=0L)=false
    fun libraryUri(song:Song):Uri?=null
    fun availableSlots()=0
    fun chooseLibrary(context:Context,songs:List<Song>,shareAuthorized:Boolean,sessionEpoch:Long)=Unit
    fun next()=Unit
    fun jump(id:String)=Unit
    fun reorder(fromId:String,toId:String)=Unit
    fun clearUpcoming()=Unit
    fun remove(id:String)=Unit
    fun toggleHostPlayback()=Unit
    fun guestEmbeddedLyrics(mediaId:String):String?=null
}
