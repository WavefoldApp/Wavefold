package app.wavefold.player.ui.player

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.media3.common.Player
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** Remote music-video decoder retired alongside the built-in music services. */
object MusicVideoEngine {
    val aspect:StateFlow<Float> = MutableStateFlow(1f)
    val quality:StateFlow<MusicVideoQualityUi> = MutableStateFlow(MusicVideoQualityUi())
    fun attach(controller:Player?) = Unit
    fun setQuality(height:Int?) = Unit
}
@Composable
internal fun AndroidMusicVideo(videoId:String,fit:Boolean,onRenderedChanged:(Boolean)->Unit,
    modifier:Modifier,priority:Int=1) {
    LaunchedEffect(videoId) { onRenderedChanged(false) }
}
