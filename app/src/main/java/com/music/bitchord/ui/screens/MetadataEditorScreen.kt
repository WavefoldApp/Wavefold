package com.music.bitchord.ui.screens

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.music.bitchord.R
import com.music.bitchord.data.LocalArtistTagWriter
import com.music.bitchord.data.LocalMetadataEdit
import com.music.bitchord.data.model.Song
import com.music.bitchord.ui.components.WavefoldFormField
import com.music.bitchord.ui.components.IosSwitch
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.ensureActive
import kotlin.coroutines.coroutineContext
import coil3.compose.AsyncImage
import androidx.compose.ui.layout.ContentScale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Separate Wavefold page. No changes are made until Save (or Save a copy). */
@Composable
internal fun MetadataEditorScreen(song: Song, contentPadding: PaddingValues, onSaved: () -> Unit) {
    val context=LocalContext.current
    val app=context.applicationContext
    val scope=rememberCoroutineScope()
    val colors=MaterialTheme.colorScheme
    var snapshot by remember(song.localUri){ mutableStateOf<LocalMetadataEdit.Snapshot?>(null) }
    var failure by remember(song.localUri) { mutableStateOf<LocalArtistTagWriter.MetadataRead?>(null) }
    var draft by rememberSaveable(song.localUri){ mutableStateOf<ArrayList<String>?>(null) }
    var loading by remember { mutableStateOf(true) }
    var busy by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf<LocalArtistTagWriter.ManualResult?>(null) }
    var revision by remember { mutableIntStateOf(0) }
    var savedCopy by remember { mutableStateOf(false) }
    val fields=LocalMetadataEdit.Field.entries
    fun values():Map<LocalMetadataEdit.Field,String> = fields.associateWith{draft?.getOrNull(it.ordinal).orEmpty()}
    fun save() {
        val original=snapshot?:return
        if(busy)return
        busy=true;status=null;savedCopy=false
        val edited=values()
        scope.launch {
            val result=withContext(Dispatchers.IO){ LocalArtistTagWriter.writeMetadata(app,song,original,edited) }
            status=result
            busy=false
            if(result==LocalArtistTagWriter.ManualResult.SAVED) {
                draft=null;onSaved();revision++
            }
        }
    }
    val requestWrite=rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { result ->
        if(result.resultCode==Activity.RESULT_OK)save()
        else status=LocalArtistTagWriter.ManualResult.PERMISSION
    }
    val createCopy=rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val uri=result.data?.data
        val original=snapshot
        if(result.resultCode==Activity.RESULT_OK && uri!=null && original!=null && !busy){
            busy=true;status=null;savedCopy=true;val edited=values()
            scope.launch {
                status=withContext(Dispatchers.IO){ LocalArtistTagWriter.exportMetadataCopy(app,song,original,edited,uri) }
                busy=false
                // Original stays unchanged. Keep draft and show the copy result.
                if(status==LocalArtistTagWriter.ManualResult.SAVED) onSaved()
            }
        }
    }
    LaunchedEffect(song.localUri,revision){
        loading=true
        val result=withContext(Dispatchers.IO){LocalArtistTagWriter.metadataRead(app,song)}
        snapshot=result.snapshot;failure=result.takeIf{it.snapshot==null}
        if(draft==null)draft=snapshot?.let{ initial -> ArrayList(fields.map{initial.values[it].orEmpty()})}
        loading=false
    }
    val current=snapshot
    val dirty=current!=null&&values().any{(field,v)->field in current.supported&&v!=current.values[field].orEmpty()}
    val valid=values().filterKeys{it==LocalMetadataEdit.Field.TRACK||it==LocalMetadataEdit.Field.DISC}.all{(_,v)->
        v.isBlank() || v.matches(Regex("[1-9][0-9]{0,4}(/[1-9][0-9]{0,4})?")) && v.split('/').all{it.toIntOrNull()?.let{n->n in 1..65535}==true}
    }
    val validDate= current?.format!=LocalMetadataEdit.Format.ID3 || values()[LocalMetadataEdit.Field.DATE].orEmpty().length<=32
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(contentPadding).padding(horizontal=20.dp,vertical=8.dp),
        verticalArrangement=Arrangement.spacedBy(16.dp)){
        Text(stringResource(R.string.metadata_editor),color=colors.onBackground,style=MaterialTheme.typography.headlineSmall)
        Row(Modifier.fillMaxWidth().background(colors.surfaceContainer,RoundedCornerShape(22.dp)).padding(14.dp),
            horizontalArrangement=Arrangement.spacedBy(14.dp),verticalAlignment=Alignment.CenterVertically){
            AsyncImage(model=song.thumbnailUrl,contentDescription=null,contentScale=ContentScale.Crop,
                modifier=Modifier.size(66.dp).clip(RoundedCornerShape(12.dp)).background(colors.surfaceContainerHighest))
            Column(Modifier.weight(1f)){
                Text(song.title,color=colors.onSurface,style=MaterialTheme.typography.titleMedium,maxLines=2,overflow=TextOverflow.Ellipsis)
                Text(song.artist,style=MaterialTheme.typography.bodyMedium,color=colors.onSurfaceVariant,maxLines=2,overflow=TextOverflow.Ellipsis)
                Text(song.localPath?.substringAfterLast('/')?:Uri.parse(song.localUri.orEmpty()).lastPathSegment.orEmpty(),
                    style=MaterialTheme.typography.labelSmall,color=colors.onSurfaceVariant,maxLines=1,overflow=TextOverflow.Ellipsis)
            }
        }
        Text(stringResource(R.string.metadata_editor_intro),style=MaterialTheme.typography.bodyMedium,color=colors.onSurfaceVariant)
        if(loading||busy)Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)){
            CircularProgressIndicator(Modifier.size(24.dp),strokeWidth=2.dp)
            Text(stringResource(if(loading)R.string.metadata_editor_loading else R.string.metadata_editor_saving),color=colors.onSurface)
        }
        if(!loading&&current==null){
            val why=failure?.status
            Text(stringResource(when(why){
                LocalArtistTagWriter.ReadStatus.ACCESS->R.string.metadata_editor_read_permission
                LocalArtistTagWriter.ReadStatus.RECOVERY->R.string.metadata_editor_failed
                else->R.string.metadata_editor_unsupported
            }),color=colors.onSurfaceVariant)
            if(failure?.display?.isNotEmpty()==true){
                Column(Modifier.fillMaxWidth().background(colors.surfaceContainer,RoundedCornerShape(22.dp)).padding(16.dp),
                    verticalArrangement=Arrangement.spacedBy(12.dp)){
                    Text(stringResource(R.string.metadata_editor_read_only),color=colors.onSurface,style=MaterialTheme.typography.titleMedium)
                    failure?.display?.forEach{(f,v)->
                        if(v.isNotBlank()){
                            Text(stringResource(label(f)),color=colors.onSurfaceVariant,style=MaterialTheme.typography.labelMedium)
                            Text(v,color=colors.onSurface,style=MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            }
            MetadataAction(stringResource(R.string.wavefold_audit_refresh),!busy,false){revision++}
        }
        if(current!=null&&draft!=null){
            Column(Modifier.fillMaxWidth().background(colors.surfaceContainer,RoundedCornerShape(22.dp)).padding(16.dp),
                verticalArrangement=Arrangement.spacedBy(12.dp)){
                @Composable fun field(f:LocalMetadataEdit.Field, modifier:Modifier=Modifier){
                    WavefoldFormField(draft?.getOrNull(f.ordinal).orEmpty(),{v->
                        draft=ArrayList(draft!!).also{it[f.ordinal]=v.take(1024)};status=null
                    },stringResource(label(f)),modifier,enabled=!busy&&!loading&&f in current.supported)
                }
                field(LocalMetadataEdit.Field.TITLE);field(LocalMetadataEdit.Field.ARTIST)
                field(LocalMetadataEdit.Field.ALBUM);field(LocalMetadataEdit.Field.ALBUM_ARTIST)
                field(LocalMetadataEdit.Field.GENRE);field(LocalMetadataEdit.Field.DATE)
                Row(horizontalArrangement=Arrangement.spacedBy(10.dp)){
                    field(LocalMetadataEdit.Field.TRACK,Modifier.weight(1f));field(LocalMetadataEdit.Field.DISC,Modifier.weight(1f))
                }
            }
            if(!valid||!validDate)Text(stringResource(R.string.metadata_editor_invalid),color=colors.error)
            val canSave=dirty&&valid&&validDate&&!busy&&!loading
            MetadataAction(stringResource(R.string.save),canSave,true){save()}
            if(status==LocalArtistTagWriter.ManualResult.PERMISSION&&Build.VERSION.SDK_INT>=30){
                val uri=Uri.parse(song.localUri.orEmpty())
                if(uri.scheme=="content"&&uri.authority=="media")
                    MetadataAction(stringResource(R.string.metadata_editor_permission),canSave,false){
                        runCatching{
                            val request=MediaStore.createWriteRequest(context.contentResolver,listOf(uri))
                            requestWrite.launch(IntentSenderRequest.Builder(request.intentSender).build())
                        }.onFailure{status=LocalArtistTagWriter.ManualResult.PERMISSION}
                    }
            }
            if(current.canExport){
                MetadataAction(stringResource(R.string.metadata_editor_copy),canSave,false){
                    val ext=if(current.format==LocalMetadataEdit.Format.FLAC)"flac" else "mp3"
                    val name=(values()[LocalMetadataEdit.Field.TITLE].orEmpty().ifBlank{song.title})
                        .replace(Regex("[/\\\\]"),"_").take(100)
                    createCopy.launch(Intent(Intent.ACTION_CREATE_DOCUMENT).apply{
                        addCategory(Intent.CATEGORY_OPENABLE)
                        type=if(ext=="flac")"audio/flac" else "audio/mpeg"
                        putExtra(Intent.EXTRA_TITLE,"$name.$ext")
                    })
                }
            }
            if(status==LocalArtistTagWriter.ManualResult.CHANGED)
                MetadataAction(stringResource(R.string.wavefold_audit_refresh),!busy,false){draft=null;status=null;revision++}
        }
        status?.let { result ->
            val id=when(result){
                LocalArtistTagWriter.ManualResult.SAVED->if(savedCopy)R.string.metadata_editor_copy_done else R.string.metadata_editor_done
                LocalArtistTagWriter.ManualResult.UNCHANGED->R.string.metadata_editor_done
                LocalArtistTagWriter.ManualResult.PERMISSION->R.string.metadata_editor_no_permission
                LocalArtistTagWriter.ManualResult.CHANGED->R.string.metadata_editor_changed
                LocalArtistTagWriter.ManualResult.NEED_COPY->R.string.metadata_editor_need_copy
                LocalArtistTagWriter.ManualResult.UNSUPPORTED->R.string.metadata_editor_no_space
                LocalArtistTagWriter.ManualResult.FAILED->R.string.metadata_editor_failed
            }
            Text(stringResource(id),color=if(result==LocalArtistTagWriter.ManualResult.SAVED||result==LocalArtistTagWriter.ManualResult.UNCHANGED)colors.onSurface else colors.error)
        }
    }
}
private fun label(f:LocalMetadataEdit.Field)=when(f){
    LocalMetadataEdit.Field.TITLE->R.string.metadata_editor_title
    LocalMetadataEdit.Field.ARTIST->R.string.metadata_editor_artist
    LocalMetadataEdit.Field.ALBUM->R.string.song_info_album
    LocalMetadataEdit.Field.ALBUM_ARTIST->R.string.metadata_editor_album_artist
    LocalMetadataEdit.Field.GENRE->R.string.smart_playlist_genre
    LocalMetadataEdit.Field.DATE->R.string.song_info_release_date
    LocalMetadataEdit.Field.TRACK->R.string.sort_track_number
    LocalMetadataEdit.Field.DISC->R.string.metadata_editor_disc
}
@Composable private fun MetadataAction(title:String,enabled:Boolean,primary:Boolean,onClick:()->Unit){
    val c=MaterialTheme.colorScheme
    Box(Modifier.fillMaxWidth().heightIn(min=48.dp).clip(RoundedCornerShape(16.dp))
        .background(if(primary&&enabled)c.primary else c.surfaceContainerHighest)
        .clickable(enabled=enabled,role=Role.Button,onClick=onClick).padding(12.dp),contentAlignment=Alignment.Center){
        Text(title,color=if(!enabled)c.onSurfaceVariant else if(primary)c.onPrimary else c.onSurface,style=MaterialTheme.typography.labelLarge)
    }
}


/** The selected scope is immutable while an exact read-only preview is shown.
 * Files are written individually with bounded buffers and journal recovery.
 * Only an explicit confirmation below the preview initiates any new writes. */
@Composable
internal fun BatchMetadataEditorScreen(songs:List<Song>,scopeTitle:String,contentPadding:PaddingValues,onSaved:(List<Song>)->Unit) {
    val app=LocalContext.current.applicationContext
    val context=LocalContext.current
    val scope=rememberCoroutineScope()
    val colors=MaterialTheme.colorScheme
    val tracks=remember(songs){songs.filter{it.localUri!=null}.distinctBy{it.localUri}}
    val fields=LocalMetadataEdit.batchFields.toList()
    var selected by remember{mutableStateOf(setOf<LocalMetadataEdit.Field>())}
    var draft by remember {mutableStateOf(mapOf<LocalMetadataEdit.Field,String>())}
    var planned by remember{mutableStateOf<List<LocalArtistTagWriter.BatchPreview>?>(null)}
    var confirmedValues by remember{mutableStateOf(emptyMap<LocalMetadataEdit.Field,String>())}
    var busy by remember{mutableStateOf(false)}
    var progress by remember{mutableIntStateOf(0)}
    var total by remember{mutableIntStateOf(0)}
    var results by remember{mutableStateOf<Map<LocalArtistTagWriter.BatchPreview,LocalArtistTagWriter.ManualResult>?>(null)}
    var granting by remember{mutableStateOf(false)}
    var retryPending by remember{mutableStateOf<List<LocalArtistTagWriter.BatchPreview>>(emptyList())}
    val valid=selected.isNotEmpty()&&selected.all{f->
        val v=draft[f].orEmpty().trim()
        v.isNotEmpty()&&v.length<=1024&&!v.contains('\u0000')&&when(f){
            LocalMetadataEdit.Field.DATE->v.matches(Regex("[0-9]{4}"))
            LocalMetadataEdit.Field.DISC->v.matches(Regex("[1-9][0-9]{0,4}(/[1-9][0-9]{0,4})?"))&&v.split('/').all{it.toIntOrNull()?.let{n->n in 1..65535}==true}
            else->true
        }
    }
    fun clearPlan(){planned=null;results=null;confirmedValues=emptyMap()}
    fun execute(items:List<LocalArtistTagWriter.BatchPreview>){
        if(items.isEmpty()||busy)return
        busy=true;progress=0;total=items.size
        val values=confirmedValues.toMap()
        val initial=results.orEmpty().toMutableMap()
        scope.launch {
            val saved=ArrayList<Song>()
            try {
                items.forEachIndexed{index,item->
                    coroutineContext.ensureActive()
                    // Finish the journal transaction before cancellation can
                    // abandon a file that has already been changed.
                    withContext(Dispatchers.IO+NonCancellable){
                        val result=LocalArtistTagWriter.writeBatchMetadata(app,item,values)
                        initial[item]=result
                        if(result==LocalArtistTagWriter.ManualResult.SAVED)saved.add(item.song)
                    }
                    if(index%8==0||index+1==items.size)progress=index+1
                }
            } finally {
                // A user leaving the page cancels future writes, but already
                // saved tracks must still reach the repository and view model.
                withContext(NonCancellable){
                    if(saved.isNotEmpty()){
                        withContext(Dispatchers.IO){LocalArtistTagWriter.publishBatchMetadata(app,saved)}
                        onSaved(saved.toList())
                    }
                    results=initial.toMap();busy=false
                }
            }
        }
    }
    val requestWrite=rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()){result->
        val pending=retryPending;retryPending=emptyList();granting=false
        if(result.resultCode==Activity.RESULT_OK)execute(pending)
    }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(contentPadding).padding(horizontal=20.dp,vertical=8.dp),
        verticalArrangement=Arrangement.spacedBy(16.dp)){
        Text(stringResource(R.string.metadata_batch_title),color=colors.onBackground,style=MaterialTheme.typography.headlineSmall)
        Column(Modifier.fillMaxWidth().background(colors.surfaceContainer,RoundedCornerShape(22.dp)).padding(16.dp),
            verticalArrangement=Arrangement.spacedBy(6.dp)){
            Text(scopeTitle,color=colors.onSurface,style=MaterialTheme.typography.titleMedium)
            Text(stringResource(R.string.metadata_batch_scope,tracks.size),color=colors.onSurfaceVariant)
            Text(stringResource(R.string.metadata_batch_intro),color=colors.onSurfaceVariant,style=MaterialTheme.typography.bodyMedium)
        }
        val editable=!busy&&!granting
        Column(Modifier.fillMaxWidth().background(colors.surfaceContainer,RoundedCornerShape(22.dp)).padding(16.dp),
            verticalArrangement=Arrangement.spacedBy(12.dp)){
            fields.forEach{f->
                val enabled=f in selected
                Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
                    Text(stringResource(label(f)),color=colors.onSurface,modifier=Modifier.weight(1f))
                    IosSwitch(enabled,{checked->
                        selected=if(checked)selected+f else selected-f
                        clearPlan()
                    },enabled=editable)
                }
                if(enabled)WavefoldFormField(draft[f].orEmpty(),{v->draft=draft+(f to v.take(1024));clearPlan()},
                    stringResource(label(f)),enabled=editable)
            }
        }
        if(selected.isNotEmpty()&&!valid)Text(stringResource(R.string.metadata_batch_invalid),color=colors.onSurfaceVariant)
        MetadataAction(stringResource(R.string.metadata_batch_preview),valid&&tracks.isNotEmpty()&&editable,true){
            val values=selected.associateWith{draft[it].orEmpty().trim()}
            busy=true;progress=0;total=tracks.size;planned=null;results=null;confirmedValues=values
            scope.launch {
                val inspected=ArrayList<LocalArtistTagWriter.BatchPreview>()
                try {
                    tracks.forEachIndexed{index,song->
                        inspected.add(withContext(Dispatchers.IO){LocalArtistTagWriter.previewBatchMetadata(app,song,values)})
                        if(index%8==0||index+1==tracks.size)progress=index+1
                    }
                    planned=inspected.toList()
                }finally{busy=false}
            }
        }
        if(busy)Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)){
            CircularProgressIndicator(Modifier.size(24.dp),strokeWidth=2.dp)
            Text(stringResource(R.string.metadata_batch_progress,progress,total),color=colors.onSurface)
        }
        planned?.let{preview->
            val ready=preview.filter{it.status==LocalArtistTagWriter.BatchStatus.READY}
            val unchanged=preview.count{it.status==LocalArtistTagWriter.BatchStatus.UNCHANGED}
            val copy=preview.count{it.status==LocalArtistTagWriter.BatchStatus.NEED_COPY}
            val inaccessible=preview.count{it.status==LocalArtistTagWriter.BatchStatus.ACCESS}
            val unsupported=preview.count{it.status==LocalArtistTagWriter.BatchStatus.UNSUPPORTED||it.status==LocalArtistTagWriter.BatchStatus.FAILED}
            val outcome=results
            Column(Modifier.fillMaxWidth().background(colors.surfaceContainer,RoundedCornerShape(22.dp)).padding(16.dp),
                verticalArrangement=Arrangement.spacedBy(8.dp)){
                Text(stringResource(R.string.metadata_batch_preview),color=colors.onSurface,style=MaterialTheme.typography.titleMedium)
                confirmedValues.forEach{(field,value)->
                    Text(stringResource(label(field))+": "+value,color=colors.onSurface,style=MaterialTheme.typography.bodyMedium)
                }
                Text(stringResource(R.string.metadata_batch_counts,ready.size,unchanged,copy,inaccessible,unsupported),color=colors.onSurfaceVariant)
                if(copy>0)Text(stringResource(R.string.metadata_batch_copy_hint),color=colors.onSurfaceVariant)
                if(inaccessible>0)Text(stringResource(R.string.metadata_editor_read_permission),color=colors.onSurfaceVariant)
                if(outcome==null){
                    Text(stringResource(R.string.metadata_batch_confirm),color=colors.onSurfaceVariant)
                    MetadataAction(stringResource(R.string.metadata_batch_save,ready.size),ready.isNotEmpty()&&editable,true){execute(ready)}
                }else{
                    val saved=outcome.values.count{it==LocalArtistTagWriter.ManualResult.SAVED}
                    val denied=outcome.filterValues{it==LocalArtistTagWriter.ManualResult.PERMISSION}.keys.toList()
                    val failed=outcome.values.count{it!=LocalArtistTagWriter.ManualResult.SAVED&&it!=LocalArtistTagWriter.ManualResult.UNCHANGED&&it!=LocalArtistTagWriter.ManualResult.PERMISSION}
                    Text(stringResource(R.string.metadata_batch_results,saved,denied.size,failed),color=colors.onSurface)
                    val requestable=denied.filter{val uri=Uri.parse(it.song.localUri.orEmpty());uri.scheme=="content"&&uri.authority=="media"}.take(100)
                    if(requestable.isNotEmpty()&&Build.VERSION.SDK_INT>=30)
                        MetadataAction(stringResource(R.string.metadata_batch_permission,requestable.size),editable,false){
                            runCatching {
                                val request=MediaStore.createWriteRequest(context.contentResolver,requestable.map{Uri.parse(it.song.localUri.orEmpty())})
                                retryPending=requestable;granting=true
                                requestWrite.launch(IntentSenderRequest.Builder(request.intentSender).build())
                            }.onFailure{retryPending=emptyList();granting=false}
                        }
                    if(denied.isNotEmpty()){
                        Text(stringResource(R.string.metadata_editor_no_permission),color=colors.onSurfaceVariant)
                        MetadataAction(stringResource(R.string.metadata_batch_retry,denied.size),editable,false){execute(denied)}
                    }
                }
            }
        }
    }
}
