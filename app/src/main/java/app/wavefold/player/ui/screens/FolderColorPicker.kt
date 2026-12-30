package app.wavefold.player.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.wavefold.player.R
import app.wavefold.player.data.FolderColors
import app.wavefold.player.ui.components.WavefoldFormField
import app.wavefold.player.ui.components.PillSegmentedControl
import app.wavefold.player.ui.player.ThinSlider
import app.wavefold.player.ui.icons.SfIcons
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.setProgress

private fun color(rgb: Int) = Color(rgb or 0xFF000000.toInt())

@Composable
internal fun FolderColorPicker(token: String, onChange: (String) -> Unit) {
    val spec = remember(token) { FolderColors.parse(token) ?: FolderColors.legacy.getValue("blue") }
    var gradient by remember { mutableStateOf(spec.gradient) }
    var custom by remember { mutableStateOf(false) }
    var endpoint by remember { mutableIntStateOf(0) }
    fun update(newSpec: FolderColors) = onChange(newSpec.token())
    Text(stringResource(R.string.wavefold_folder_color), style = MaterialTheme.typography.labelLarge)
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp))
        .background(MaterialTheme.colorScheme.surfaceVariant).padding(18.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Canvas(Modifier.size(132.dp).clip(RoundedCornerShape(18.dp))) {
            drawIntoCanvas { FolderColorArtwork.draw(it.nativeCanvas, size.width, spec) }
        }
        Text(stringResource(R.string.wavefold_folder_color_preview), style = MaterialTheme.typography.titleSmall)
        Text(if (gradient) "#${FolderColors.hex(spec.start)} → #${FolderColors.hex(spec.end)}" else "#${FolderColors.hex(spec.start)}",
            color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
    }
    PillSegmentedControl(
        options = listOf(stringResource(R.string.wavefold_folder_solid), stringResource(R.string.wavefold_folder_gradient)),
        selectedIndex = if (gradient) 1 else 0,
        onSelect = { mode ->
            gradient = mode == 1; endpoint = 0
            if (!gradient) update(FolderColors(spec.start))
            else if (!spec.gradient) update(FolderColors(spec.start, if (spec.start != 0x89BCD9) 0x89BCD9 else 0xD68EA9))
        })
    val palette = if (gradient) FolderColors.gradients else FolderColors.solids
    palette.chunked(4).forEach { row ->
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            row.forEach { preset ->
                val isSelected = spec.start == preset.start && spec.end == preset.end && spec.direction == preset.direction
                val label = if (preset.gradient) "#${FolderColors.hex(preset.start)} → #${FolderColors.hex(preset.end)}" else "#${FolderColors.hex(preset.start)}"
                val shape = RoundedCornerShape(12.dp)
                Box(Modifier.weight(1f).height(42.dp).clip(shape)
                    .background(Brush.linearGradient(listOf(color(preset.start), color(preset.end))))
                    .then(if (isSelected) Modifier.border(2.dp, MaterialTheme.colorScheme.onSurface, shape) else Modifier)
                    .clickable { update(preset) }.semantics { contentDescription = label; selected = isSelected },
                    contentAlignment = Alignment.Center) {
                    if (isSelected) Surface(shape = RoundedCornerShape(50), color = MaterialTheme.colorScheme.surface) {
                        Text("✓", modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp), color = MaterialTheme.colorScheme.onSurface)
                    }
                }
            }
        }
        Spacer(Modifier.height(4.dp))
    }
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(MaterialTheme.colorScheme.surfaceVariant)
        .clickable { custom = !custom }.padding(16.dp), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Icon(SfIcons.Draw, null, modifier = Modifier.size(22.dp), tint = MaterialTheme.colorScheme.onSurface)
        Text(stringResource(if (custom) R.string.wavefold_folder_color_hide_custom else R.string.wavefold_folder_color_custom),
            style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        Icon(if (custom) SfIcons.Check else SfIcons.ChevronRight, null, modifier = Modifier.size(18.dp),
            tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    if (custom) {
        if (gradient) {
            PillSegmentedControl(options = listOf(stringResource(R.string.wavefold_folder_color_start),
                stringResource(R.string.wavefold_folder_color_end)), selectedIndex = endpoint, onSelect = { endpoint = it })
        }
        val rgb = if (gradient && endpoint == 1) spec.end else spec.start
        key(endpoint, gradient) {
            CustomFolderRgb(rgb) { edited ->
                update(when {
                    !gradient -> FolderColors(edited)
                    endpoint == 0 -> FolderColors(edited, spec.end, spec.direction)
                    else -> FolderColors(spec.start, edited, spec.direction)
                })
            }
        }
        if (gradient) {
            Text(stringResource(R.string.wavefold_folder_gradient_direction), style = MaterialTheme.typography.labelLarge)
            val symbols = listOf("↘", "→", "↓", "↙")
            PillSegmentedControl(options = symbols, selectedIndex = FolderColors.directions.indexOf(spec.direction),
                onSelect = { update(spec.copy(direction = FolderColors.directions[it])) })
        }
    }
}

@Composable
private fun CustomFolderRgb(rgb: Int, onChange: (Int) -> Unit) {
    var hex by remember { mutableStateOf(FolderColors.hex(rgb)) }
    val hsv = remember { FloatArray(3).also { android.graphics.Color.colorToHSV(rgb or 0xFF000000.toInt(), it) } }
    var hue by remember { mutableFloatStateOf(hsv[0]) }
    var saturation by remember { mutableFloatStateOf(hsv[1]) }
    var brightness by remember { mutableFloatStateOf(hsv[2]) }
    LaunchedEffect(rgb) {
        hex = FolderColors.hex(rgb)
        val next = FloatArray(3)
        android.graphics.Color.colorToHSV(rgb or 0xFF000000.toInt(), next)
        // Hue is not defined for neutral shades; preserve the user's choice.
        if (next[1] > 0.005f && next[2] > 0.005f) hue = next[0]
        if (next[2] > 0.005f) saturation = next[1]
        brightness = next[2]
    }
    fun emit() = onChange(android.graphics.Color.HSVToColor(floatArrayOf(hue.coerceIn(0f, 359.99f), saturation, brightness)) and 0xFFFFFF)
    WavefoldFormField(hex, { value ->
        hex = value.removePrefix("#").filter { it in "0123456789abcdefABCDEF" }.take(6).uppercase(java.util.Locale.ROOT)
        FolderColors.parseHex(hex)?.let { onChange(it) }
    }, label = stringResource(R.string.wavefold_folder_hex), modifier = Modifier.fillMaxWidth())
    FolderChannelSlider(stringResource(R.string.wavefold_folder_hue), hue / 359.99f, "${hue.toInt()}°",
        spectrum = true) { hue = it * 359.99f; emit() }
    FolderChannelSlider(stringResource(R.string.wavefold_folder_saturation), saturation, "${(saturation * 100).toInt()}%") { saturation = it; emit() }
    FolderChannelSlider(stringResource(R.string.wavefold_folder_brightness), brightness, "${(brightness * 100).toInt()}%") { brightness = it; emit() }
}

@Composable
private fun FolderChannelSlider(label: String, value: Float, formatted: String, spectrum: Boolean = false, change: (Float) -> Unit) {
    val theme = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, style = MaterialTheme.typography.labelMedium)
        Text(formatted, style = MaterialTheme.typography.labelMedium, color = theme.onSurfaceVariant)
    }
    if (spectrum) Box(Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(8.dp)).background(
        Brush.horizontalGradient(listOf(Color.Red, Color.Yellow, Color.Green, Color.Cyan, Color.Blue, Color.Magenta, Color.Red))))
    ThinSlider(value = value.coerceIn(0f, 1f), onValueChange = change,
        activeColor = theme.onSurface, inactiveColor = theme.onSurface.copy(alpha = 0.22f),
        modifier = Modifier.fillMaxWidth().semantics {
            contentDescription = label
            progressBarRangeInfo = ProgressBarRangeInfo(value.coerceIn(0f, 1f), 0f..1f)
            setProgress { next -> change(next.coerceIn(0f, 1f)); true }
        })
}
