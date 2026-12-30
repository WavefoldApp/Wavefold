package app.wavefold.player.ui.replay.year

import androidx.compose.runtime.snapshotFlow
import app.wavefold.player.ui.haptics.Haptic
import app.wavefold.player.ui.haptics.rememberHaptics
import android.content.Context
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.IosShare
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.wavefold.player.R
import app.wavefold.player.data.model.Song
import app.wavefold.player.data.settings.AppSettings
import app.wavefold.player.data.stats.RecapEditionArtwork
import app.wavefold.player.ui.player.MeshPalette
import app.wavefold.player.ui.replay.BACK_ZONE
import app.wavefold.player.ui.replay.Segment
import app.wavefold.player.ui.replay.StoryFrame
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs

/**
 * The annual Recap story: animated editorial cards scored with an excerpt
 * from a locally available song that belongs to each card.
 *
 * It keeps everything the ordinary Replay story taught (see
 * [app.wavefold.player.ui.replay.ReplayStories]): the fixed 9:16 frame, the
 * annual Aurora motif, tap right for on and left for
 * back, hold to stop the clock, swipe, the share button on every card. What it
 * adds is motion and sound: the cards don't slide past, they arrive, and each
 * card uses an excerpt from its locally available song.
 *
 * The one clock per card ([SlideClock]) drives every animation on it and the
 * progress bar both, so holding the card freezes the scene and the audio
 * together.
 */
@Composable
fun ReplayYearStories(
    year: ReplayYear,
    onClose: () -> Unit,
    /** Shares the card on screen, as its nearest card in the ordinary Replay. */
    onShare: (YearSlide) -> Unit,
    /** Holds everything while something (the share sheet) is up in front. */
    paused: Boolean = false,
    savePlaylistLabel: String? = null,
    onSavePlaylist: (() -> Unit)? = null,
    savePlaylistMessage: String? = null,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val slides = year.slides
    val reduceMotion by AppSettings.reduceAnimation.collectAsStateWithLifecycle()

    var index by remember { mutableIntStateOf(0) }
    var playlistPage by remember { mutableStateOf(false) }
    var forward by remember { mutableStateOf(true) }
    var held by remember { mutableStateOf(false) }
    var ready by remember { mutableStateOf(false) }
    var muted by remember { mutableStateOf(readMuted(context)) }
    var progress by remember { mutableFloatStateOf(0f) }

    // Off screen (home, another app, the screen locked) the story stops where
    // it is, music and all, as if a finger were on the card, and carries on
    // from there on coming back. Closing the app tears it down and lets go.
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val onScreen by lifecycle.currentStateFlow.collectAsState()
    val hidden = !onScreen.isAtLeast(Lifecycle.State.STARTED)

    // ── The soundtrack ──
    val player = remember { YearClipPlayer(context.applicationContext, scope) }
    DisposableEffect(player) { onDispose { player.release() } }
    LaunchedEffect(muted) { player.muted = muted }
    LaunchedEffect(year) {
        year.clips[slides.first()]?.let { player.clipFor(it, 0L) }?.let(player::prime)
        delay(BUILD_MIN_MS)
        ready = true
    }

    val slide = slides[index.coerceIn(0, slides.lastIndex)]

    LaunchedEffect(index, ready, playlistPage) {
        if (playlistPage || !ready) return@LaunchedEffect
        player.play(year.clips[slide]?.let { player.clipFor(it, 0L) })
        // The next card's clip waits on the deck that is still fading this one's
        // predecessor out, then loads; by the time this card ends it is ready.
        slides.getOrNull(index + 1)?.let { next ->
            delay(PRIME_AFTER_MS)
            player.prime(year.clips[next]?.let { player.clipFor(it, 0L) })
        }
    }
    val finished = index == slides.lastIndex && progress >= 1f
    LaunchedEffect(held, paused, hidden, finished, playlistPage) { player.hold(held || paused || hidden || finished || playlistPage) }

    // The card's haptics, written down by its own animations as it composes
    // (see [SlideClock.beat]) and struck here as its clock passes each one, so
    // every landing is felt on the frame it is seen. Off the same clock as the
    // pictures: holding the card holds them too, and coming back plays them again.
    val beats = remember(index) { HapticBeats() }
    val haptics = rememberHaptics()
    LaunchedEffect(index, ready, beats) {
        if (!ready) return@LaunchedEffect
        var last = -1f
        snapshotFlow { progress * PAGE_MS }.collect { now ->
            val hit = beats.strongestBetween(last, now)
            last = now
            // With motion reduced nothing slides or counts, so only the landings are felt.
            if (hit != null && !(reduceMotion && hit == Haptic.Tick)) haptics.play(hit)
        }
    }

    fun goTo(target: Int) {
        if (target !in slides.indices) return
        forward = target > index
        // Reset in the same frame the card changes: the new card's clock reads
        // this, and a reset that waited a frame would show it already finished.
        progress = 0f
        index = target
    }

    fun step(ahead: Boolean) {
        if (ahead && index == slides.lastIndex) {
            playlistPage = true
            return
        }
        goTo(index + if (ahead) 1 else -1)
    }

    LaunchedEffect(index, held, paused, hidden, ready, playlistPage) {
        if (playlistPage || !ready || held || paused || hidden) return@LaunchedEffect
        val remaining = ((1f - progress) * PAGE_MS).toInt().coerceAtLeast(0)
        animate(progress, 1f, animationSpec = tween(remaining, easing = LinearEasing)) { value, _ -> progress = value }
        if (index != slides.lastIndex) goTo(index + 1)
        else playlistPage = true
    }

    // The ending is a separate untimed page, not an overlay on the summary.
    if (playlistPage) {
        val back = {
            progress = 0f
            held = false
            playlistPage = false
        }
        androidx.activity.compose.BackHandler(onBack = back)
        ReplayRecapPlaylistPage(
            year = year.year,
            trackCount = year.data.playlistTrackCount,
            label = savePlaylistLabel,
            message = savePlaylistMessage,
            onSave = onSavePlaylist,
            onShare = if (year.canShare(YearSlide.SUMMARY)) { { onShare(YearSlide.SUMMARY) } } else null,
            onBack = back,
            onClose = onClose,
        )
        return
    }

    val palette = paletteFor(year)

    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black)
            .statusBarsPadding()
            .navigationBarsPadding(),
        contentAlignment = Alignment.Center,
    ) {
        StoryFrame {
            Box(
                Modifier
                    .fillMaxSize()
                    .background(Color(0xFF17171A))
                    .pointerInput(Unit) {
                        detectTapGestures(
                            onPress = {
                                held = true
                                tryAwaitRelease()
                                held = false
                            },
                            // See ReplayStories: without it every press is a tap.
                            onLongPress = {},
                            onTap = { offset -> if (ready) step(offset.x >= size.width * BACK_ZONE) },
                        )
                    }
                    .pointerInput(Unit) {
                        var dragged = 0f
                        detectHorizontalDragGestures(
                            onDragStart = { dragged = 0f },
                            onHorizontalDrag = { change, amount ->
                                dragged += amount
                                change.consume()
                            },
                            onDragEnd = {
                                if (ready && abs(dragged) > SWIPE_PX) step(ahead = dragged < 0)
                            },
                        )
                    },
            ) {
                RecapEditionBackdrop(year.year, Modifier.fillMaxSize(), slide.ordinal)

                if (!ready) {
                    Building()
                } else {
                    AnimatedContent(
                        targetState = index,
                        transitionSpec = { transitionInto(slides[targetState], forward, reduceMotion) },
                        label = "year-slide",
                    ) { shown ->
                        val live = shown == index
                        val clock = remember(live, reduceMotion, beats) {
                            // A card on its way out stays as it finished rather
                            // than replaying its entrance as it leaves.
                            if (live) SlideClock({ progress * PAGE_MS }, reduceMotion, beats)
                            else SlideClock({ Float.MAX_VALUE / 4f }, reduceMotion)
                        }
                        androidx.compose.runtime.CompositionLocalProvider(LocalSlideClock provides clock) {
                            YearSlideContent(slides[shown], year, palette)
                        }
                    }
                }

                YearChrome(
                    year = year.year,
                    count = slides.size,
                    current = index,
                    progress = { progress },
                    muted = muted,
                    onMute = {
                        muted = !muted
                        writeMuted(context, muted)
                    },
                    onClose = onClose,
                )

                if (ready && year.canShare(slide)) {
                    Box(
                        Modifier
                            .align(Alignment.BottomEnd)
                            .padding(end = 20.dp, bottom = 18.dp)
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.18f))
                            .clickable { onShare(slide) },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.IosShare,
                            contentDescription = stringResource(R.string.share_my_replay),
                            tint = Color.White,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
            }
        }
    }
}

/**
 * How a card arrives. Not one slide for all of them: the run alternates between
 * zooming through, rising up and sweeping across, so turning a card feels like
 * a cut rather than a page.
 */
private fun transitionInto(slide: YearSlide, forward: Boolean, reduceMotion: Boolean): ContentTransform {
    if (reduceMotion) return fadeIn(tween(220)) togetherWith fadeOut(tween(180))
    val enterMs = 420
    val exitMs = 320
    return when (slide.ordinal % 3) {
        0 -> (scaleIn(tween(enterMs), initialScale = if (forward) 0.82f else 1.18f) + fadeIn(tween(enterMs))) togetherWith
            (scaleOut(tween(exitMs), targetScale = if (forward) 1.2f else 0.85f) + fadeOut(tween(exitMs)))
        1 -> (slideInVertically(tween(enterMs)) { if (forward) it / 2 else -it / 2 } + fadeIn(tween(enterMs))) togetherWith
            (slideOutVertically(tween(exitMs)) { if (forward) -it / 4 else it / 4 } + fadeOut(tween(exitMs)))
        else -> (slideInHorizontally(tween(enterMs)) { if (forward) it else -it } + fadeIn(tween(enterMs / 2))) togetherWith
            (slideOutHorizontally(tween(exitMs)) { if (forward) -it / 3 else it / 3 } + fadeOut(tween(exitMs)))
    }
}

@Composable
private fun Building() {
    val clock = remember { Animatable(0f) }
    LaunchedEffect(Unit) { clock.animateTo(1f, tween(BUILD_MAX_MS.toInt(), easing = LinearEasing)) }
    Column(
        Modifier.fillMaxSize().padding(28.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        androidx.compose.runtime.CompositionLocalProvider(
            LocalSlideClock provides SlideClock({ clock.value * BUILD_MAX_MS }, reduceMotion = false),
        ) {
            OrbitRings(start = 0, color = Color.White, modifier = Modifier.size(160.dp))
            Spacer(Modifier.height(20.dp))
            Text(
                stringResource(R.string.replay_year_building),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.W800,
                color = Color.White,
                modifier = Modifier.breathe(LocalSlideClock.current, 0, amount = 0.04f, periodMs = 1_400f),
            )
        }
    }
}

/**
 * The cross, the progress segments, and the name — the Replay story's chrome,
 * with a mute button beside the cross since this one has a soundtrack.
 */
@Composable
private fun YearChrome(
    year: Int,
    count: Int,
    current: Int,
    progress: () -> Float,
    muted: Boolean,
    onMute: () -> Unit,
    onClose: () -> Unit,
    /**
     * For the shared picture: only the name, where it sits on the story. The
     * buttons and segments keep their room, invisible, so the card below them
     * is laid out exactly as it was seen.
     */
    still: Boolean = false,
) {
    val controls = if (still) Modifier.alpha(0f) else Modifier
    Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp)) {
        Row(
            Modifier.fillMaxWidth().padding(top = 10.dp).then(controls),
            horizontalArrangement = Arrangement.End,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = if (muted) Icons.AutoMirrored.Rounded.VolumeOff else Icons.AutoMirrored.Rounded.VolumeUp,
                contentDescription = stringResource(if (muted) R.string.replay_year_unmute else R.string.replay_year_mute),
                tint = Color.White,
                modifier = Modifier.size(30.dp).clip(CircleShape).clickable(onClick = onMute).padding(4.dp),
            )
            Spacer(Modifier.width(8.dp))
            Icon(
                imageVector = Icons.Rounded.Close,
                contentDescription = stringResource(R.string.close_replay),
                tint = Color.White,
                modifier = Modifier.size(30.dp).clip(CircleShape).clickable(onClick = onClose).padding(4.dp),
            )
        }
        Spacer(Modifier.height(6.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp), modifier = controls) {
            repeat(count) { i ->
                // Only the current segment reads the clock, so only it redraws per frame.
                if (i == current) {
                    Segment(fraction = progress(), modifier = Modifier.weight(1f))
                } else {
                    Segment(fraction = if (i < current) 1f else 0f, modifier = Modifier.weight(1f))
                }
            }
        }
        Spacer(Modifier.height(14.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = stringResource(R.string.wavefold_recap_title, year),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.W700,
                color = Color.White,
                modifier = Modifier.weight(1f),
            )
            Icon(
                painter = painterResource(R.drawable.ic_logo),
                contentDescription = null,
                tint = Color.White.copy(alpha = 0.9f),
                modifier = Modifier.size(width = 26.dp, height = 17.dp),
            )
            Spacer(Modifier.width(7.dp))
            Text(
                text = "Wavefold",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.W700,
                color = Color.White.copy(alpha = 0.9f),
            )
        }
    }
}

/** One edition palette shared with the playlist art, independent of artwork availability. */
@Composable
private fun paletteFor(year: ReplayYear): MeshPalette {
    return remember(year.year) {
        val theme = RecapEditionArtwork.forYear(year.year)
        MeshPalette(listOf(Color(theme.dark), Color(theme.mid), Color(theme.light), Color(theme.accent)))
    }
}

/**
 * [slide] as it stands when its time on the story is up, everything landed:
 * the backdrop, the card and the name above it, without the buttons, the
 * progress or the share button. What the shared picture is made from.
 */
@Composable
internal fun YearCardStill(year: ReplayYear, slide: YearSlide, modifier: Modifier = Modifier) {
    val palette = paletteFor(year)
    val clock = remember { SlideClock({ PAGE_MS }, reduceMotion = false) }
    Box(modifier.background(Color(0xFF17171A))) {
        RecapEditionBackdrop(year.year, Modifier.fillMaxSize(), slide.ordinal)
        androidx.compose.runtime.CompositionLocalProvider(LocalSlideClock provides clock) {
            YearSlideContent(slide, year, palette)
        }
        YearChrome(
            year = year.year,
            count = year.slides.size,
            current = year.slides.indexOf(slide),
            progress = { 1f },
            muted = false,
            onMute = {},
            onClose = {},
            still = true,
        )
    }
}

private fun prefs(context: Context) = context.getSharedPreferences("replay_year", Context.MODE_PRIVATE)

private fun readMuted(context: Context): Boolean =
    runCatching { prefs(context).getBoolean("muted", false) }.getOrDefault(false)

private fun writeMuted(context: Context, muted: Boolean) {
    runCatching { prefs(context).edit().putBoolean("muted", muted).apply() }
}

/** How long a card holds before moving on. Shared by the progress clock and local excerpt. */
private const val PAGE_MS = 15_000f

/** The "building" screen shows at least this long, so it reads as a moment rather than a flicker… */
private const val BUILD_MIN_MS = 1_200L

/** …and never longer than this, whatever is still being looked up. */
private const val BUILD_MAX_MS = 2_500L

private const val PRIME_AFTER_MS = 1_200L
private const val SWIPE_PX = 120f
