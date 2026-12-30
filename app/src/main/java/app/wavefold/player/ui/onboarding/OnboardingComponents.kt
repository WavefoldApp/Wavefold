package app.wavefold.player.ui.onboarding

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource as androidPainterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.wavefold.player.R
import app.wavefold.player.sharedui.resources.Res
import app.wavefold.player.sharedui.resources.ic_logo
import app.wavefold.player.ui.icons.WavefoldIcons
import app.wavefold.player.ui.theme.AccentRed
import org.jetbrains.compose.resources.painterResource

/** Indicator follows the numeric step at the end of the header, including RTL. */
@Composable
internal fun OnboardingProgress(step: Int, onBack: (() -> Unit)?, firstPage: Boolean) {
    val colors = MaterialTheme.colorScheme
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    Row(
        Modifier.fillMaxWidth().heightIn(min = 76.dp).padding(top = 10.dp, bottom = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (firstPage) {
            Spacer(Modifier.size(44.dp))
        } else {
            Box(Modifier.size(44.dp).clip(RoundedCornerShape(14.dp))
                .clickable(enabled = onBack != null, role = Role.Button) { onBack?.invoke() },
                contentAlignment = Alignment.Center) {
                Icon(WavefoldIcons.ChevronRight, stringResource(R.string.onboarding_back),
                    modifier = Modifier.size(24.dp).graphicsLayer { scaleX = if (rtl) 1f else -1f },
                    tint = colors.onBackground)
            }
        }
        Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringResource(R.string.onboarding_step_count, step, 3), color = colors.onSurfaceVariant,
                style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
            Row(Modifier.clearAndSetSemantics {}, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                (1..3).forEach { index ->
                    Box(Modifier.width(if (index == step) 20.dp else 6.dp).height(4.dp)
                        .clip(CircleShape).background(if (index == step) AccentRed else colors.outlineVariant))
                }
            }
        }
    }
}

@Composable
internal fun OnboardingHeading(title: String, description: String) {
    val colors = MaterialTheme.colorScheme
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(title, style = MaterialTheme.typography.displaySmall.copy(fontSize = 36.sp,
            lineHeight = 40.sp, letterSpacing = (-1.2).sp, fontWeight = FontWeight.ExtraBold),
            color = colors.onBackground)
        Text(description, color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
    }
}

/** Static, small native shapes: no mesh loop, image loading or blur. */
@Composable
internal fun OnboardingBrandArtwork() {
    val colors = MaterialTheme.colorScheme
    Box(Modifier.fillMaxWidth().height(208.dp).clearAndSetSemantics {}, contentAlignment = Alignment.Center) {
        Box(Modifier.size(142.dp).graphicsLayer { rotationZ = -12f; translationX = -38.dp.toPx() }
            .clip(RoundedCornerShape(24.dp)).background(colors.surfaceContainerHighest),
            contentAlignment = Alignment.Center) {
            Box(Modifier.size(92.dp).border(2.dp, colors.outlineVariant, CircleShape),
                contentAlignment = Alignment.Center) {
                Box(Modifier.size(62.dp).border(2.dp, colors.outlineVariant, CircleShape),
                    contentAlignment = Alignment.Center) {
                    Box(Modifier.size(18.dp).clip(CircleShape).background(colors.onSurfaceVariant))
                }
            }
        }
        Box(Modifier.size(142.dp).graphicsLayer { rotationZ = 13f; translationX = 38.dp.toPx() }
            .clip(RoundedCornerShape(24.dp)).background(colors.surfaceVariant),
            contentAlignment = Alignment.Center) {
            Icon(WavefoldIcons.MusicNote, null, Modifier.size(68.dp), tint = colors.outline)
        }
        Box(Modifier.size(164.dp).clip(RoundedCornerShape(24.dp)).background(AccentRed),
            contentAlignment = Alignment.Center) {
            Image(painterResource(Res.drawable.ic_logo), null, Modifier.size(width = 110.dp, height = 96.dp),
                colorFilter = ColorFilter.tint(Color.White))
        }
    }
}

@Composable
internal fun OnboardingNameField(value: String, onValueChange: (String) -> Unit, onDone: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val label = stringResource(R.string.onboarding_name_prompt)
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(label, color = colors.onBackground, style = MaterialTheme.typography.titleMedium)
        BasicTextField(
            value = value, onValueChange = onValueChange, singleLine = true,
            modifier = Modifier.fillMaxWidth(), textStyle = MaterialTheme.typography.titleLarge.copy(
                color = colors.onSurface, fontWeight = FontWeight.SemiBold),
            cursorBrush = SolidColor(AccentRed),
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words,
                autoCorrectEnabled = false, imeAction = ImeAction.Next),
            keyboardActions = KeyboardActions(onNext = { onDone() }),
            decorationBox = { field ->
                Box(Modifier.fillMaxWidth().heightIn(min = 62.dp).clip(RoundedCornerShape(16.dp))
                    .background(colors.surfaceContainer).border(1.dp, colors.outlineVariant, RoundedCornerShape(16.dp))
                    .padding(horizontal = 16.dp, vertical = 14.dp), contentAlignment = Alignment.CenterStart) {
                    if (value.isEmpty()) Text(stringResource(R.string.onboarding_name_hint),
                        color = colors.onSurfaceVariant, style = MaterialTheme.typography.titleLarge)
                    field()
                }
            },
        )
    }
}

@Composable
internal fun OnboardingLibraryCard(selected: String?, onChoose: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val action = stringResource(if (selected == null) R.string.onboarding_music_folder_choose else R.string.onboarding_music_folder_change)
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(colors.surfaceContainer)
            .border(1.dp, colors.outlineVariant, RoundedCornerShape(20.dp))
            .clickable(role = Role.Button, onClickLabel = action, onClick = onChoose).padding(14.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically,
    ) {
        // The canonical Local Music cover, shared with the Library's default artwork.
        Image(androidPainterResource(R.drawable.wavefold_local_music_cover), null,
            Modifier.size(108.dp).clip(RoundedCornerShape(16.dp)))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(7.dp)) {
            Text(stringResource(R.string.local_music), style = MaterialTheme.typography.titleMedium, color = colors.onSurface,
                fontWeight = FontWeight.Bold)
            if (selected != null) Text(stringResource(R.string.onboarding_music_folder_selected, selected),
                color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(action, Modifier.weight(1f, fill = false), color = colors.primary, fontWeight = FontWeight.Bold,
                    style = MaterialTheme.typography.labelLarge)
                Icon(WavefoldIcons.ChevronRight, null, Modifier.size(18.dp), tint = colors.primary)
            }
        }
    }
}

@Composable
internal fun OnboardingPrivacyCard() {
    val colors = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(colors.surfaceContainer)
        .padding(16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Rounded.Lock, null, Modifier.size(25.dp), tint = colors.onSurfaceVariant)
        Text(stringResource(R.string.onboarding_local_privacy), Modifier.weight(1f),
            color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
internal fun OnboardingAction(label: String, onClick: () -> Unit, primary: Boolean = true, enabled: Boolean = true) {
    val colors = MaterialTheme.colorScheme
    val background = if (primary) colors.onBackground else colors.surfaceContainer
    val ink = if (primary) colors.background else colors.onSurfaceVariant
    Box(
        Modifier.fillMaxWidth().heightIn(min = 54.dp).clip(RoundedCornerShape(17.dp))
            .background(background.copy(alpha = if (enabled) 1f else .4f))
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick).padding(horizontal = 20.dp, vertical = 14.dp),
        contentAlignment = Alignment.Center,
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            if (primary) Spacer(Modifier.size(18.dp))
            Text(label, Modifier.weight(1f), color = ink, style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
            if (primary) Icon(WavefoldIcons.ChevronRight, null, Modifier.size(18.dp), tint = ink)
        }
    }
}
