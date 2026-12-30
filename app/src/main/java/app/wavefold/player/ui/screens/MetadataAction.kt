package app.wavefold.player.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp

@Composable internal fun MetadataAction(title:String,enabled:Boolean,primary:Boolean,modifier:Modifier=Modifier,onClick:()->Unit){
    val c=MaterialTheme.colorScheme
    Box(modifier.fillMaxWidth().heightIn(min=48.dp).clip(RoundedCornerShape(16.dp))
        .background(if(primary&&enabled)c.primary else c.surfaceContainerHighest)
        .clickable(enabled=enabled,role=Role.Button,onClick=onClick).padding(12.dp),contentAlignment=Alignment.Center){
        Text(title,color=if(!enabled)c.onSurfaceVariant else if(primary)c.onPrimary else c.onSurface,style=MaterialTheme.typography.labelLarge)
    }
}
