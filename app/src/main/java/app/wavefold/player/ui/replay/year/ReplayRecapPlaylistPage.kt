package app.wavefold.player.ui.replay.year

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.pluralStringResource
import app.wavefold.player.data.stats.RecapEditionArtwork
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.wavefold.player.R
import app.wavefold.player.data.LocalPlaylistCovers

/** The last page is untimed. Sharing opens the completed summary; no story tap zones. */
@Composable
internal fun ReplayRecapPlaylistPage(
    year: Int,
    trackCount: Int,
    label: String?,
    message: String?,
    onSave: (() -> Unit)?,
    onShare: (() -> Unit)?,
    onBack: () -> Unit,
    onClose: () -> Unit,
) {
    val context = LocalContext.current
    val artwork = remember(context, year) {
        runCatching { LocalPlaylistCovers.recapBitmap(context, year).asImageBitmap() }.getOrNull()
    }
    val title = stringResource(R.string.wavefold_recap_title, year)
    val theme = remember(year) { RecapEditionArtwork.forYear(year) }
    Box(Modifier.fillMaxSize().background(Color(theme.dark)).statusBarsPadding().navigationBarsPadding()) {
        RecapEditionBackdrop(year, Modifier.matchParentSize())
        Column(
            Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.wavefold_recap_previous), tint = Color.White)
                }
                Text(title, color = Color.White, style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f), textAlign = TextAlign.Center)
                IconButton(onClick = onClose) {
                    Icon(Icons.Rounded.Close, stringResource(R.string.close_replay), tint = Color.White)
                }
            }
            BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
                val coverSize = minOf(248.dp, (maxWidth - 64.dp).coerceAtLeast(96.dp), (maxHeight * 0.46f).coerceAtLeast(96.dp))
                Column(
                    Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 28.dp, vertical = 16.dp),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(stringResource(R.string.wavefold_recap_edition_finish_title, year),
                        color = Color.White, style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.ExtraBold, textAlign = TextAlign.Center)
                    Spacer(Modifier.height(18.dp))
                    val coverModifier = Modifier.size(coverSize).clip(RoundedCornerShape(20.dp))
                    if (artwork != null) Image(artwork, title, coverModifier)
                    else RecapEditionIdentityCard(year, coverModifier)
                    Spacer(Modifier.height(24.dp))
                    Text(title, color = Color.White, style = MaterialTheme.typography.headlineLarge,
                        fontWeight = FontWeight.ExtraBold, textAlign = TextAlign.Center)
                    if (trackCount > 0) {
                        Spacer(Modifier.height(4.dp))
                        Text(pluralStringResource(R.plurals.song_count_plural, trackCount, trackCount),
                            color = Color(theme.accent), style = MaterialTheme.typography.titleMedium)
                    }
                    Spacer(Modifier.height(10.dp))
                    Text(stringResource(if (label == null) R.string.wavefold_recap_already_saved_description else R.string.wavefold_recap_final_description),
                        color = Color(0xFFE4D6D8), style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center)
                    Spacer(Modifier.height(28.dp))
                    if (label != null) {
                        Button(
                            onClick = { onSave?.invoke() },
                            enabled = onSave != null,
                            modifier = Modifier.widthIn(max = 360.dp).fillMaxWidth().heightIn(min = 52.dp),
                            shape = RoundedCornerShape(28.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color(theme.dark),
                                disabledContainerColor = Color.White.copy(alpha = 0.22f), disabledContentColor = Color.White),
                        ) {
                            Text(label, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
                        }
                    }
                    if (message != null && message != label) {
                        Spacer(Modifier.height(10.dp))
                        Text(message, color = Color.White, textAlign = TextAlign.Center, style = MaterialTheme.typography.bodyMedium)
                    }
                    if (onShare != null) {
                        Spacer(Modifier.height(8.dp))
                        OutlinedButton(
                            onClick = onShare,
                            modifier = Modifier.widthIn(max = 360.dp).fillMaxWidth().heightIn(min = 48.dp),
                            shape = RoundedCornerShape(28.dp),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
                            border = androidx.compose.foundation.BorderStroke(1.dp, Color.White.copy(alpha = .32f)),
                        ) {
                            Text(stringResource(R.string.wavefold_recap_edition_share), style = MaterialTheme.typography.titleMedium)
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    TextButton(onClick = onClose, colors = ButtonDefaults.textButtonColors(contentColor = Color(0xFFE4D6D8))) {
                        Text(stringResource(R.string.wavefold_recap_finish))
                    }
                }
            }
        }
    }
}

/** No listening before the cutoff: one calm welcome, with no fake story or soundtrack. */
@Composable
internal fun ReplayEmptyPage(editionYear: Int, nextYear: Int, firstRecap: Boolean, onClose: () -> Unit) {
    // The banner opens the offered edition, not next year's edition. The
    // message still tells the listener when their first eligible Recap arrives.
    val edition = remember(editionYear) { RecapEditionArtwork.forYear(editionYear) }
    val ink = Color(0xFFFFF4FA)
    Box(Modifier.fillMaxSize().background(Color(edition.dark)).statusBarsPadding().navigationBarsPadding()) {
        RecapEditionBackdrop(editionYear, Modifier.matchParentSize())
        Column(
            Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.End,
            ) {
                IconButton(onClick = onClose) {
                    Icon(Icons.Rounded.Close, stringResource(R.string.close_replay), tint = Color.White)
                }
            }
            BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
                val coverSize = minOf(240.dp, (maxWidth - 64.dp).coerceAtLeast(96.dp), (maxHeight * 0.38f).coerceAtLeast(96.dp))
                Column(
                    Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 28.dp, vertical = 16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    RecapEditionIdentityCard(editionYear, Modifier.size(coverSize))
                    Spacer(Modifier.height(28.dp))
                    Text(
                        stringResource(if (firstRecap) R.string.wavefold_recap_first_next_year else R.string.wavefold_recap_next_year, nextYear),
                        color = ink,
                        style = MaterialTheme.typography.headlineLarge,
                        fontWeight = FontWeight.ExtraBold,
                        textAlign = TextAlign.Center,
                    )
                    Spacer(Modifier.height(12.dp))
                    Text(
                        stringResource(R.string.wavefold_recap_empty_explanation),
                        color = ink.copy(alpha = .88f),
                        style = MaterialTheme.typography.bodyLarge,
                        textAlign = TextAlign.Center,
                    )
                    Spacer(Modifier.height(30.dp))
                    Button(
                        onClick = onClose, modifier = Modifier.widthIn(max = 360.dp).fillMaxWidth().heightIn(min = 52.dp),
                        shape = RoundedCornerShape(28.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = ink, contentColor = Color(edition.dark)),
                    ) {
                        Text(stringResource(R.string.wavefold_recap_keep_listening), style = MaterialTheme.typography.titleMedium)
                    }
                }
            }
        }
    }
}
