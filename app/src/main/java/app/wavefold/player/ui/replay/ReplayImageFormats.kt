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
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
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
) {
    Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
        Text(stringResource(R.string.replay_export_aspect), color = MaterialTheme.colorScheme.onBackground,
            style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
        ReplayImageAspect.entries.chunked(2).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { option ->
                    ExportChoice(stringResource(option.label), aspect == option, Modifier.weight(1f)) { onAspect(option) }
                }
            }
        }
        Text(stringResource(R.string.replay_export_file_type), color = MaterialTheme.colorScheme.onBackground,
            style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ReplayImageFileType.entries.forEach { option ->
                ExportChoice(option.name, fileType == option, Modifier.weight(1f)) { onFileType(option) }
            }
        }
    }
}

@Composable
private fun ExportChoice(label: String, chosen: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Text(
        text = label,
        modifier = modifier.clip(RoundedCornerShape(16.dp))
            .background(if (chosen) colors.primary else colors.surfaceVariant)
            .semantics { selected = chosen }
            .clickable(role = Role.RadioButton, onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 9.dp),
        color = if (chosen) colors.onPrimary else colors.onSurface,
        textAlign = TextAlign.Center,
        fontWeight = if (chosen) FontWeight.Bold else FontWeight.Medium,
        style = MaterialTheme.typography.labelMedium,
    )
}
