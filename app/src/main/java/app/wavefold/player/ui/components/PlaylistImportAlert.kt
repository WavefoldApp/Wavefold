package app.wavefold.player.ui.components

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import app.wavefold.player.data.LocalMediaRepository
import app.wavefold.player.data.YtMusicRepository
import app.wavefold.player.data.model.Song
import dev.chrisbanes.haze.HazeState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

internal fun matchLocalPlaylist(text:String, library:List<Song>):List<Song> {
    fun norm(s:String)=s.trim().lowercase(Locale.ROOT)
    fun name(s:String)=norm(s.substringAfterLast('/').substringAfterLast('\\').substringBeforeLast('.'))
    val byName=library.groupBy{ name(it.localPath ?: it.localUri ?: it.videoId) }
    val byTitle=library.groupBy{norm(it.title)}
    fun csv(line:String):List<String> {
        val out=mutableListOf<String>();val b=StringBuilder();var quote=false;var i=0
        while(i<line.length){val c=line[i++];when{
            c=='"' && quote && i<line.length && line[i]=='"' -> {b.append('"');i++}
            c=='"' -> quote=!quote
            c==',' && !quote -> {out.add(b.toString());b.clear()}
            else -> b.append(c)
        }};if(quote)return emptyList()
        out.add(b.toString());return out
    }
    return text.lineSequence().map{it.trim().trimStart('\uFEFF')}.filter{it.isNotEmpty()&&!it.startsWith('#')}
        .take(20000).mapNotNull { line ->
            val cells=csv(line)
            if(cells.isEmpty())null
            else {
                val raw=cells[0]
                val matches=library.filter{it.localPath==raw || it.localUri==raw || it.videoId==raw}
                matches.singleOrNull() ?: byName[name(raw)]?.singleOrNull()
                    ?: byTitle[norm(raw)]?.filter{cells.size<2 || cells[1].isBlank() || norm(it.artist)==norm(cells[1])}?.singleOrNull()
            }
        }.distinctBy{it.videoId}.toList()
}
@Composable
fun PlaylistImportAlert(hazeState:HazeState,youtubeEnabled:Boolean,onImported:(String,List<Song>)->Unit,onDismiss:()->Unit) {
    val context=LocalContext.current
    val pt=Locale.getDefault().language=="pt"
    val scope=rememberCoroutineScope()
    var link by remember{mutableStateOf("")}
    var busy by remember{mutableStateOf(false)}
    var issue by remember{mutableStateOf(false)}
    val picker=rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if(uri==null)return@rememberLauncherForActivityResult
        busy=true;issue=false
        scope.launch {
            try {
                val songs=withContext(Dispatchers.IO) {
                    val bytes=context.contentResolver.openInputStream(uri)?.use { input ->
                        val out=java.io.ByteArrayOutputStream();val buf=ByteArray(8192)
                        while(true){val n=input.read(buf);if(n<0)break;check(out.size()+n<=2*1024*1024);out.write(buf,0,n)}
                        out.toByteArray()
                    } ?: error("No file")
                    matchLocalPlaylist(bytes.decodeToString(),LocalMediaRepository.getLocalMusic(context))
                }
                if(songs.isEmpty())issue=true else onImported(if(pt)"Playlist importada" else "Imported playlist",songs)
            }catch(e:kotlinx.coroutines.CancellationException){throw e}catch(_:Exception){issue=true}finally{busy=false}
        }
    }
    AlertDialog(onDismissRequest=onDismiss,title={Text(if(pt)"Importar playlist" else "Import playlist")},text={
        Column(verticalArrangement=Arrangement.spacedBy(12.dp)) {
            OutlinedButton(onClick={picker.launch(arrayOf("text/*","application/x-mpegurl","audio/x-mpegurl","application/octet-stream"))},enabled=!busy,modifier=Modifier.fillMaxWidth()){
                Text("M3U / M3U8 / CSV")
            }
            if(youtubeEnabled) WavefoldFormField(value=link,onValueChange={link=it.take(500)},label="YouTube Music",modifier=Modifier.fillMaxWidth())
            if(busy)LinearProgressIndicator(Modifier.fillMaxWidth())
            if(issue)Text(if(pt)"Não encontrei faixas disponíveis." else "No available tracks found.",color=MaterialTheme.colorScheme.error)
        }
    },confirmButton={
        if(youtubeEnabled)TextButton(enabled=!busy&&link.isNotBlank(),onClick={
            busy=true;issue=false
            scope.launch {
                try {
                    val uri=Uri.parse(link.trim())
                    require(uri.scheme=="https" && uri.host in setOf("music.youtube.com","www.youtube.com","youtube.com"))
                    val id=uri.getQueryParameter("list")?:error("missing playlist")
                    require(id.matches(Regex("[A-Za-z0-9_-]{4,128}")))
                    val songs=YtMusicRepository.allSongs("VL"+id).getOrThrow()
                    if(songs.isEmpty())issue=true else onImported(if(pt)"Playlist importada" else "Imported playlist",songs)
                }catch(e:kotlinx.coroutines.CancellationException){throw e}catch(_:Exception){issue=true}finally{busy=false}
            }
        }){Text(if(pt)"Importar link" else "Import link")}
    },dismissButton={TextButton(onClick=onDismiss){Text(if(pt)"Cancelar" else "Cancel")}})
}
