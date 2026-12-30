package app.wavefold.player.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DateRange
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import coil3.request.CachePolicy
import coil3.request.ImageRequest
import app.wavefold.player.R
import app.wavefold.player.data.stats.DiaryDay
import app.wavefold.player.data.stats.DiaryMonth
import app.wavefold.player.data.stats.DiaryTrack
import app.wavefold.player.data.stats.ListeningStats
import app.wavefold.player.data.stats.MusicDiary
import app.wavefold.player.ui.icons.WavefoldIcons
import app.wavefold.player.ui.replay.formatListening
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.text.NumberFormat
import java.time.DayOfWeek
import java.time.Duration
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.time.format.TextStyle
import java.util.Locale

/** The entry row is reused in History, keeping that feed unchanged. */
@Composable
internal fun MusicDiaryEntry(onOpen: () -> Unit) {
    SettingsGroup(topSpacing = 8.dp) {
        SettingsRow(
            icon = Icons.Rounded.DateRange,
            title = stringResource(R.string.wavefold_diary_title),
            subtitle = stringResource(R.string.wavefold_diary_subtitle),
            onClick = onOpen,
        )
    }
}

@Composable
internal fun MusicDiaryScreen(contentPadding: PaddingValues) {
    val context = LocalContext.current
    val locale = context.resources.configuration.locales[0]
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val lifecycleState by lifecycle.currentStateFlow.collectAsState()
    val active = lifecycleState.isAtLeast(Lifecycle.State.STARTED)
    val listeningRevision by ListeningStats.localHomeRevision.collectAsStateWithLifecycle()
    var today by remember { mutableStateOf(LocalDate.now()) }
    var selectionKey by rememberSaveable { mutableStateOf(LocalDate.now().toString()) }
    val selected = LocalDate.parse(selectionKey).coerceAtMost(today)
    val month = YearMonth.from(selected)
    var oldest by remember { mutableStateOf(YearMonth.now().minusMonths(11)) }
    var refresh by remember { mutableIntStateOf(0) }
    var report by remember(month) { mutableStateOf<DiaryMonth?>(null) }
    var failure by remember(month) { mutableStateOf(false) }
    var loading by remember(month) { mutableStateOf(true) }
    // Re-read only the displayed month when the recorder records a qualifying
    // play, the page opens/resumes, or the user refreshes. No background timer
    // apart from one scheduled local midnight wake while this screen is active.
    val revision = listeningRevision.takeIf { month == YearMonth.from(today) }
    LaunchedEffect(active) {
        if (!active) return@LaunchedEffect
        while (true) {
            val now = ZonedDateTime.now()
            if (today != now.toLocalDate()) {
                if (selectionKey == today.toString()) selectionKey = now.toLocalDate().toString()
                today = now.toLocalDate()
            }
            val midnight = today.plusDays(1).atStartOfDay(now.zone)
            delay(Duration.between(now, midnight).toMillis().coerceAtLeast(1_000L))
        }
    }
    LaunchedEffect(active, revision, refresh, today) {
        if (active) oldest = withContext(Dispatchers.IO) {
            minOf(YearMonth.from(today).minusMonths(11),
                ListeningStats.months().firstOrNull() ?: YearMonth.from(today))
        }
    }
    LaunchedEffect(active, month, revision, refresh) {
        if (!active) return@LaunchedEffect
        loading = true
        failure = false
        try {
            report = ListeningStats.diaryMonth(month)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            failure = true
        } finally {
            loading = false
        }
    }

    val day = report?.day(selected)
    val dateFormat = remember(locale) { DateTimeFormatter.ofLocalizedDate(FormatStyle.FULL).withLocale(locale) }
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = contentPadding,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item("intro") {
            Column(Modifier.padding(horizontal = 20.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(stringResource(R.string.wavefold_diary_title), color = MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.headlineLarge)
                Text(stringResource(R.string.wavefold_diary_local), color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodyMedium)
            }
        }
        item("calendar") {
            DiaryCalendar(
                month = month, selected = selected, today = today, oldest = oldest,
                report = report, locale = locale,
                onMonth = { requested -> selectionKey = MusicDiary.selectionForMonth(requested, selected, today).toString() },
                onDay = { selectionKey = it.toString() },
            )
        }
        item("daily-heading") {
            Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(selected.format(dateFormat), color = MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f))
                TextButton(enabled = !loading, onClick = { refresh++ }) {
                    Text(stringResource(R.string.wavefold_diary_refresh), color = MaterialTheme.colorScheme.primary.copy(alpha = if(loading) .45f else 1f), style = MaterialTheme.typography.labelMedium)
                }
            }
        }
        if (loading && day == null) item("loading") {
            Row(Modifier.padding(20.dp), horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp)
                Text(stringResource(R.string.wavefold_diary_loading), color = MaterialTheme.colorScheme.onSurface)
            }
        }
        if (failure) item("error") {
            Text(stringResource(R.string.wavefold_diary_failed), modifier = Modifier.padding(horizontal = 20.dp),
                color = MaterialTheme.colorScheme.error)
        }
        if (day != null) {
            item("totals:$selectionKey") { DiaryTotals(day, locale) }
            if (day.incomplete) item("partial:$selectionKey") {
                Text(stringResource(R.string.wavefold_diary_partial), modifier = Modifier.padding(horizontal = 20.dp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
            }
            if (!day.knownActivity && !day.incomplete) item("empty:$selectionKey") {
                Text(stringResource(R.string.wavefold_diary_empty), modifier = Modifier.padding(horizontal = 20.dp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (day.tracks.isNotEmpty()) {
                item("tracks-heading:$selectionKey") {
                    Column(Modifier.padding(horizontal = 20.dp, vertical = 6.dp)) {
                        Text(stringResource(R.string.wavefold_diary_top_tracks), color = MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.titleLarge)
                        Text(stringResource(R.string.wavefold_diary_order), style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                itemsIndexed(day.tracks, key = { index, row -> "$selectionKey:$index:${row.track.id}" }) { _, row ->
                    DiaryTrackRow(row, locale)
                }
            }
        }
        item("bottom-gap") { Spacer(Modifier.height(12.dp)) }
    }
}

@Composable
private fun DiaryCalendar(
    month: YearMonth, selected: LocalDate, today: LocalDate, oldest: YearMonth,
    report: DiaryMonth?, locale: Locale, onMonth: (YearMonth) -> Unit, onDay: (LocalDate) -> Unit,
) {
    val color = MaterialTheme.colorScheme
    val context = LocalContext.current
    val dateFormat = remember(locale) { DateTimeFormatter.ofLocalizedDate(FormatStyle.FULL).withLocale(locale) }
    val monthFormat = remember(locale) { DateTimeFormatter.ofPattern("LLLL yyyy", locale) }
    val calendar = remember(month) { MusicDiary.calendar(month) }
    val maxMs = report?.days?.maxOfOrNull { it.ms }?.coerceAtLeast(1L) ?: 1L
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp).clip(RoundedCornerShape(22.dp))
            .background(color.surfaceVariant).padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            IconButton(enabled = month > oldest, onClick = { onMonth(month.minusMonths(1)) }) {
                Icon(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, stringResource(R.string.wavefold_diary_previous_month), tint = color.onSurface.copy(alpha = if(month > oldest) 1f else .38f))
            }
            Text(month.atDay(1).format(monthFormat), modifier = Modifier.weight(1f), textAlign = TextAlign.Center,
                style = MaterialTheme.typography.titleMedium, maxLines = 2, color = color.onSurface)
            IconButton(enabled = month < YearMonth.from(today), onClick = { onMonth(month.plusMonths(1)) }) {
                Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, stringResource(R.string.wavefold_diary_next_month), tint = color.onSurface.copy(alpha = if(month < YearMonth.from(today)) 1f else .38f))
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            (0..6).forEach { offset ->
                val weekday = DayOfWeek.SUNDAY.plus(offset.toLong())
                Text(weekday.getDisplayName(TextStyle.SHORT_STANDALONE, locale),
                    modifier = Modifier.weight(1f), textAlign = TextAlign.Center,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.labelSmall, color = color.onSurfaceVariant)
            }
        }
        calendar.forEach { week ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                week.forEach { date ->
                    if (date == null) Spacer(Modifier.weight(1f).aspectRatio(1f))
                    else {
                        val info = report?.day(date)
                        val listened = info?.knownActivity == true
                        val isSelected = date == selected
                        val future = date > today
                        val shape = RoundedCornerShape(9.dp)
                        val label = buildString {
                            append(date.format(dateFormat))
                            if (listened && info != null) { append(" · "); append(diaryTime(context, info.ms)) }
                        }
                        // The album cover is only an enhancement: the accent
                        // border, dot and date label still convey the calendar
                        // when a cover is missing or an old remote URL is offline.
                        val art = info?.topArtwork
                        val tint = if (listened) color.primary.copy(alpha = (0.12 + 0.26 * (info!!.ms.toDouble()/maxMs)).toFloat().coerceIn(.12f,.38f))
                            else color.surface.copy(alpha = if (future) 0.25f else 0.65f)
                        Box(
                            Modifier.weight(1f).aspectRatio(1f).clip(shape).background(tint)
                                .then(if (isSelected) Modifier.border(2.dp, color.primary, shape) else Modifier)
                                .clickable(enabled = !future, role = Role.Button, onClick = { onDay(date) })
                                .semantics { this.selected = isSelected; contentDescription = label },
                            contentAlignment = Alignment.Center,
                        ) {
                            // All requests are cache/local-only. A dim overlay
                            // preserves date legibility regardless of artwork.
                            if (art != null && listened) {
                                DiaryCover(art, Modifier.fillMaxSize(), calendar = true)
                                Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.48f)))
                            }
                            Text(date.dayOfMonth.toString(), color = if (future) color.onSurfaceVariant.copy(alpha = 0.45f)
                                else if (art != null && listened) Color.White else color.onSurface,
                                fontWeight = if (isSelected || date == today) FontWeight.Bold else FontWeight.Medium,
                                style = MaterialTheme.typography.bodyMedium)
                            if (listened) Box(Modifier.align(Alignment.BottomCenter).padding(bottom = 4.dp)
                                .size(4.dp).clip(CircleShape)
                                .background(if (art != null) Color.White else color.primary))
                        }
                    }
                }
            }
        }
        TextButton(onClick = { onDay(today) }, modifier = Modifier.align(Alignment.End)) {
            Text(stringResource(R.string.wavefold_diary_today), color = color.primary)
        }
    }
}

@Composable
private fun DiaryTotals(day: DiaryDay, locale: Locale) {
    val context = LocalContext.current
    val number = remember(locale) { NumberFormat.getIntegerInstance(locale) }
    val unknownTime = !day.knownActivity && day.incomplete
    val values = listOf(
        stringResource(R.string.wavefold_diary_time) to if (unknownTime) "—" else diaryTime(context, day.ms),
        stringResource(R.string.wavefold_diary_plays) to (day.plays?.let { number.format(it) } ?: "—"),
        stringResource(R.string.wavefold_diary_tracks) to if (day.tracks.isEmpty() && day.incomplete) "—" else number.format(day.tracks.size),
    )
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
        values.forEach { (label, value) ->
            Column(Modifier.weight(1f).clip(RoundedCornerShape(16.dp)).background(MaterialTheme.colorScheme.surfaceVariant)
                .padding(horizontal = 8.dp, vertical = 14.dp), verticalArrangement = Arrangement.spacedBy(4.dp),
                horizontalAlignment = Alignment.CenterHorizontally) {
                Text(value, textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold)
                Text(label, textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.labelSmall)
            }
        }
    }
}

@Composable
private fun DiaryTrackRow(row: DiaryTrack, locale: Locale) {
    val context = LocalContext.current
    val number = remember(locale) { NumberFormat.getIntegerInstance(locale) }
    Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically) {
        DiaryCover(row.track.art, Modifier.size(48.dp).clip(RoundedCornerShape(8.dp)))
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(row.track.title, color = MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.bodyLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(row.track.artist, color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Spacer(Modifier.width(8.dp))
        Column(horizontalAlignment = Alignment.End) {
            Text(diaryTime(context, row.ms), color = MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.bodyMedium)
            Text(stringResource(R.string.card_plays_format, number.format(row.plays)),
                color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelSmall)
        }
    }
}

@Composable
private fun DiaryCover(art: String?, modifier: Modifier, calendar: Boolean = false) {
    val context = LocalContext.current
    val scheme = MaterialTheme.colorScheme
    val request = remember(art, calendar, context) { art?.takeIf(String::isNotBlank)?.let {
        ImageRequest.Builder(context).data(it).size(if (calendar) 112 else 144)
            .networkCachePolicy(CachePolicy.DISABLED).build()
    } }
    Box(modifier.background(scheme.surfaceContainerHighest), contentAlignment = Alignment.Center) {
        Icon(WavefoldIcons.MusicNote, null, tint = scheme.onSurfaceVariant, modifier = Modifier.size(if (calendar) 15.dp else 24.dp))
        request?.let { AsyncImage(model = it, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize()) }
    }
}

/** Preserve sub-minute listening rather than displaying zero minutes. */
private fun diaryTime(context: android.content.Context, ms: Long): String {
    val seconds = ms.coerceAtLeast(0L) / 1000
    return if (seconds < 60) context.getString(R.string.seconds_short, seconds)
        else formatListening(context, ms)
}
