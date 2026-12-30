package app.wavefold.player.ui.screens

import app.wavefold.player.R

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.platform.LocalContext
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.time.temporal.ChronoUnit
import androidx.compose.ui.unit.dp
import app.wavefold.player.data.model.Song
import app.wavefold.player.data.model.UiState
import app.wavefold.player.data.model.playingRowMatcher
import app.wavefold.player.ui.components.MessageState
import app.wavefold.player.ui.components.ROW_DIVIDER_INSET
import app.wavefold.player.ui.components.SongRow
import app.wavefold.player.ui.components.songListSkeleton

/**
 * What the account has been listening to, most recent first.
 *
 * A plain list rather than a page with a header: no single cover stands for a
 * history, and borrowing one — the newest track's, say — would claim the page
 * belonged to it.
 *
 * Tapping a row plays it with the rest of the history behind it, so the list
 * doubles as a queue that has already been approved once. That is the useful
 * reading of a history: not a receipt, but everything worth playing again.
 */
@Composable
fun HistoryScreen(
    state: UiState<List<Song>>,
    timestamps: Map<String,Long> = emptyMap(),
    listState: LazyListState,
    onSongClick: (List<Song>, Int) -> Unit,
    onSongLongPress: (Song) -> Unit,
    onSongSwipe: (Song) -> Unit,
    onRetry: () -> Unit,
    contentPadding: PaddingValues,
    currentSong: Song? = null,
    isPlaying: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val locale=LocalContext.current.resources.configuration.locales[0]
    val zone=ZoneId.systemDefault()
    val dateFormat=remember(locale){DateTimeFormatter.ofLocalizedDate(FormatStyle.LONG).withLocale(locale)}
    val timeFormat=remember(locale){DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT).withLocale(locale)}
    val today=LocalDate.now(zone)
    LazyColumn(
        state = listState,
        modifier = modifier.fillMaxSize(),
        contentPadding = contentPadding,
    ) {
        item(key="history:title") {
            Text(stringResource(R.string.local_home_recent),style=MaterialTheme.typography.headlineLarge,
                color=MaterialTheme.colorScheme.onSurface,modifier=Modifier.padding(horizontal=20.dp,vertical=12.dp))
        }
        when (state) {
            is UiState.Loading -> songListSkeleton(count = 10, keyPrefix = "skeleton:history")

            is UiState.Error -> item(key = "history:message") {
                MessageState(
                    message = state.message,
                    actionLabel = stringResource(R.string.try_again),
                    onAction = onRetry,
                )
            }

            is UiState.Success -> {
                val songs = state.data
                val isCurrentRow = playingRowMatcher(songs, currentSong)
                // The videoId alone is not a key here: the feed is deduplicated
                // on it, but a list keyed on something that could repeat is one
                // bad response away from a crash. The index makes it total.
                itemsIndexed(songs) { index, song ->
                    // The prior recorder keeps the latest real listening
                    // timestamp for each playable track. Never infer earlier plays.
                    val time=timestamps[song.videoId]?.takeIf{it>0}?.let{Instant.ofEpochMilli(it).atZone(zone)}
                    val previous=songs.getOrNull(index-1)?.let{timestamps[it.videoId]}?.takeIf{it>0}
                        ?.let{Instant.ofEpochMilli(it).atZone(zone)}
                    if(time!=null && previous?.toLocalDate()!=time.toLocalDate()) {
                        Text(if(time.toLocalDate()==today)stringResource(R.string.wavefold_diary_today) else time.format(dateFormat),
                            style=MaterialTheme.typography.titleLarge,color=MaterialTheme.colorScheme.onSurface,
                            modifier=Modifier.padding(start=20.dp,end=20.dp,top=18.dp,bottom=5.dp))
                    }
                    if(time!=null && previous?.truncatedTo(ChronoUnit.MINUTES)!=time.truncatedTo(ChronoUnit.MINUTES)) {
                        Text(time.format(timeFormat),style=MaterialTheme.typography.labelMedium,color=MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier=Modifier.padding(horizontal=20.dp,vertical=5.dp))
                    }
                    SongRow(
                        song = song,
                        onClick = { onSongClick(songs, index) },
                        onLongPress = { onSongLongPress(song) },
                        onSwipeToQueue = { onSongSwipe(song) },
                        isCurrent = isCurrentRow(song),
                        isPlaying = isCurrentRow(song) && isPlaying,
                        searchPlayingStyle = true,
                    )
                    if (index < songs.lastIndex) {
                        HorizontalDivider(
                            modifier = Modifier.padding(start = ROW_DIVIDER_INSET),
                            thickness = 0.5.dp,
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                        )
                    }
                }
            }
        }
    }
}

/** Keyed on both, for the reason given at the call site. */
private fun androidx.compose.foundation.lazy.LazyListScope.itemsIndexed(
    songs: List<Song>,
    row: @Composable (Int, Song) -> Unit,
) = items(
    count = songs.size,
    key = { "${songs[it].videoId}:$it" },
) { index -> row(index, songs[index]) }
