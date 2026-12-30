package app.wavefold.player.ui.replay

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color as AndroidColor
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.ui.Alignment
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.wavefold.player.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.min

/** Exact social-media export dimensions. The original card is never cropped. */
internal enum class ReplayImageAspect(val width: Int, val height: Int, val slug: String, @StringRes val label: Int) {
    STORY(1080, 1920, "story", R.string.replay_export_story),
    FEED(1080, 1350, "feed", R.string.replay_export_feed),
    SQUARE(1080, 1080, "square", R.string.replay_export_square),
    LANDSCAPE(1920, 1080, "landscape", R.string.replay_export_landscape);

    val ratio: Float get() = width.toFloat() / height.toFloat()

    /** Preserve the full source within the new canvas; center it in the available space. */
    fun fit(sourceWidth: Int, sourceHeight: Int): FloatArray {
        require(sourceWidth > 0 && sourceHeight > 0)
        val scale = min(width.toFloat() / sourceWidth, height.toFloat() / sourceHeight)
        val fittedWidth = sourceWidth * scale
        val fittedHeight = sourceHeight * scale
        val left = (width - fittedWidth) / 2f
        val top = (height - fittedHeight) / 2f
        return floatArrayOf(left, top, left + fittedWidth, top + fittedHeight)
    }
}

internal enum class ReplayImageFileType(
    val extension: String, val mime: String, val compressFormat: Bitmap.CompressFormat, val quality: Int,
) {
    PNG("png", "image/png", Bitmap.CompressFormat.PNG, 100),
    JPEG("jpg", "image/jpeg", Bitmap.CompressFormat.JPEG, 94),
}

/**
 * One output bitmap at a time. Extend the original background using its edge
 * colours, rather than cropping, zooming or duplicating the text on wide canvases.
 * All dimensions are fixed in pixels, independent of the exporting phone's DPI.
 */
internal fun renderReplayImage(source: Bitmap, aspect: ReplayImageAspect): Bitmap {
    if (source.width == aspect.width && source.height == aspect.height) return source
    val output = Bitmap.createBitmap(aspect.width, aspect.height, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(output)
    val top = source.getPixel(source.width / 2, (source.height * 0.03f).toInt().coerceIn(0, source.height - 1))
    val bottom = source.getPixel(source.width / 2, (source.height * 0.97f).toInt().coerceIn(0, source.height - 1))
    fun opaque(color: Int): Int = AndroidColor.rgb(AndroidColor.red(color), AndroidColor.green(color), AndroidColor.blue(color))
    val background = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader = LinearGradient(0f, 0f, aspect.width.toFloat(), aspect.height.toFloat(),
            opaque(top), opaque(bottom), Shader.TileMode.CLAMP)
    }
    canvas.drawRect(0f, 0f, aspect.width.toFloat(), aspect.height.toFloat(), background)
    val r = aspect.fit(source.width, source.height)
    canvas.drawBitmap(source, null, RectF(r[0], r[1], r[2], r[3]), Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
    return output
}

@Composable
internal fun rememberReplayFormattedImage(source: Bitmap?, aspect: ReplayImageAspect): Bitmap? {
    var output by remember(source, aspect) { mutableStateOf<Bitmap?>(null) }
    LaunchedEffect(source, aspect) {
        if (source != null) output = withContext(Dispatchers.Default) { renderReplayImage(source, aspect) }
    }
    return output
}

@Composable
internal fun ReplayShareFormatControls(
    aspect: ReplayImageAspect,
    onAspect: (ReplayImageAspect) -> Unit,
    fileType: ReplayImageFileType,
    onFileType: (ReplayImageFileType) -> Unit,
    enabled: Boolean = true,
) {
    val colors = MaterialTheme.colorScheme
    var choosingFile by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween) {
            Text(stringResource(R.string.replay_export_aspect), color = colors.onSurfaceVariant,
                style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
            Box {
                val typeLabel = stringResource(R.string.replay_export_file_type)
                Text("${aspect.width} × ${aspect.height} · ${fileType.name} ⌄",
                    Modifier.clip(RoundedCornerShape(10.dp))
                        .clickable(enabled = enabled) { choosingFile = true }
                        .semantics { contentDescription = "$typeLabel: ${fileType.name}" }
                        .padding(vertical = 8.dp, horizontal = 4.dp),
                    style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceVariant)
                DropdownMenu(expanded = choosingFile && enabled, onDismissRequest = { choosingFile = false }) {
                    ReplayImageFileType.entries.forEach { type ->
                        DropdownMenuItem(text = { Text(type.name) }, onClick = {
                            choosingFile = false
                            onFileType(type)
                        })
                    }
                }
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            ReplayImageAspect.entries.forEach { option ->
                val ratio = when (option) {
                    ReplayImageAspect.STORY -> "9:16"
                    ReplayImageAspect.FEED -> "4:5"
                    ReplayImageAspect.SQUARE -> "1:1"
                    ReplayImageAspect.LANDSCAPE -> "16:9"
                }
                val chosen = aspect == option
                val foreground = if (chosen) colors.onPrimary else colors.onSurface
                val label = stringResource(option.label)
                Row(
                    Modifier.weight(1f).heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(if (chosen) colors.primary else colors.surface)
                        .semantics { selected = chosen; contentDescription = label }
                        .clickable(enabled = enabled, role = Role.RadioButton) { onAspect(option) }
                        .padding(horizontal = 4.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val iconWidth = minOf(17.dp, 17.dp * option.ratio)
                    Box(Modifier.width(iconWidth).aspectRatio(option.ratio)
                        .border(1.5.dp, foreground, RoundedCornerShape(2.dp)))
                    Text(ratio, Modifier.padding(start = 4.dp), color = foreground,
                        fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.labelMedium,
                        maxLines = 1)
                }
            }
        }
    }
}
