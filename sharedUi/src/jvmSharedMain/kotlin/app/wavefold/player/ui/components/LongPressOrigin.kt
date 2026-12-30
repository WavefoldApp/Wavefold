package app.wavefold.player.ui.components

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalGraphicsContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.toSize
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

/**
 * One held row or card: where it sat on screen, and what it looked like.
 *
 * The picture is taken from the item's own drawing, so the menu it lifts
 * into shows exactly the thing that was held — a grid tile as a grid tile, a
 * search row as a search row — rather than a second, generic rendition of
 * the same song. It arrives a frame after the hold, which is why it is state.
 */
@Stable
class HeldItem internal constructor(
    /** The item's bounds in window coordinates. */
    val bounds: Rect,
) {
    var image: ImageBitmap? by mutableStateOf(null)
        internal set
}

/**
 * The last hold, for a menu that wants to lift the held item out of its list
 * rather than slide a sheet up from the bottom.
 *
 * Only a *hold* records anything. The ⋮ on the same row opens the same menu
 * through the same callback, and that path has to hang the menu off the button
 * instead (see [MenuAnchor]) — so the menu's host asks [consume] whether this
 * particular opening came from a finger held on an item, and gets null for
 * everything else.
 *
 * A single slot rather than state threaded through every list: only one item
 * can be held at a time, and the host reads it in the same call stack the hold
 * fired in. The timestamp is the guard against a hold whose host never asked —
 * Downloads' multi-select, or the desktop build — being claimed later by an
 * unrelated tap on a ⋮.
 */
object LongPressOrigin {
    private var held: HeldItem? = null
    private var recordedAt = 0L

    /**
     * The held item's bounds for as long as its picture is being taken, so
     * the ⋮ inside it can step out of the shot — see [leftOutOfHeldPicture].
     */
    internal var capturing: Rect? by mutableStateOf(null)

    internal fun record(item: HeldItem) {
        held = item
        recordedAt = System.nanoTime()
    }

    /** The item this opening was a hold on, or null when it wasn't a hold. */
    fun consume(): HeldItem? {
        val item = held?.takeIf { System.nanoTime() - recordedAt < FRESH_NANOS }
        held = null
        return item
    }

    private const val FRESH_NANOS = 500_000_000L
}

/**
 * [combinedClickable] that also tells [LongPressOrigin] what was held.
 *
 * Nothing is paid until a hold actually lands: the coordinates are kept by
 * reference, and the item's drawing is recorded once, on the frame after the
 * hold, into a layer that is turned into a bitmap and released. The recording
 * sits inside the click's own ripple, so the picture is of the item and not of
 * the press highlight over it.
 *
 * [liftPadding] is the side padding the row draws inside itself, between its
 * edge and its content — a list row's page gutter, kept inside so the press
 * reaches the screen's edge. The lifted picture leaves it off, so the row's
 * content sits as close to its plate as a row without one does, rather than a
 * gutter in from both sides.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun Modifier.longPressMenuClickable(
    onClick: () -> Unit,
    onLongClick: (() -> Unit)?,
    enabled: Boolean = true,
    liftPadding: PaddingValues = NoLiftPadding,
    reorder: HoldDragCallbacks? = null,
): Modifier {
    val capture = remember { HoldCapture() }
    val graphicsContext = LocalGraphicsContext.current
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val layoutDirection = LocalLayoutDirection.current
    val longClick = onLongClick?.let { held ->
        {
            capture.coordinates?.takeIf { it.isAttached }?.let { coordinates ->
                // Not clipped to what shows: a card half off the screen is
                // lifted whole, rather than its whole picture squeezed into the
                // slice of it that was on screen.
                val whole = Rect(coordinates.positionInWindow(), coordinates.size.toSize())
                with(density) {
                    capture.trimLeft = liftPadding.calculateLeftPadding(layoutDirection).toPx()
                    capture.trimRight = liftPadding.calculateRightPadding(layoutDirection).toPx()
                }
                val item = HeldItem(
                    Rect(whole.left + capture.trimLeft, whole.top, whole.right - capture.trimRight, whole.bottom),
                )
                LongPressOrigin.record(item)
                // Before the frame that records it, so the row's ⋮ is
                // already out of the row when it does.
                LongPressOrigin.capturing = item.bounds
                capture.pending = item
                capture.requests++
            }
            held()
        }
    }
    return this
        .onPlaced { capture.coordinates = it }
        .then(if (reorder == null) Modifier.combinedClickable(enabled = enabled, onClick = onClick, onLongClick = longClick)
            else Modifier.holdOrDragClickable(enabled, onClick, longClick, reorder))
        .drawWithContent {
            drawContent()
            // Reading the counter is what subscribes this draw to a hold;
            // nothing state-backed is written back from inside the draw.
            val request = capture.requests
            if (request == capture.handled) return@drawWithContent
            capture.handled = request
            val item = capture.pending ?: return@drawWithContent
            capture.pending = null
            val layer = graphicsContext.createGraphicsLayer()
            val trimLeft = capture.trimLeft
            val width = (size.width - trimLeft - capture.trimRight).roundToInt().coerceAtLeast(1)
            layer.record(size = IntSize(width, size.height.roundToInt())) {
                translate(left = -trimLeft) { this@drawWithContent.drawContent() }
            }
            scope.launch {
                try {
                    item.image = layer.toImageBitmap()
                } finally {
                    graphicsContext.releaseGraphicsLayer(layer)
                    // Only once rendered: the row goes back to the layout
                    // with its ⋮ the frame after this.
                    if (LongPressOrigin.capturing == item.bounds) LongPressOrigin.capturing = null
                }
            }
        }
}

private class HoldCapture {
    var coordinates: LayoutCoordinates? = null
    var pending: HeldItem? = null
    /** [longPressMenuClickable]'s liftPadding in pixels, left and right, as of the hold. */
    var trimLeft = 0f
    var trimRight = 0f
    /** Read while drawing, so bumping it is what asks for a frame to record. */
    var requests by mutableIntStateOf(0)
    var handled = 0
}

private val NoLiftPadding = PaddingValues()

/** A hold still opens the original menu on release; movement after the hold lifts the card instead. */
data class HoldDragCallbacks(
    val start: () -> Unit,
    val move: (Offset) -> Unit,
    val finish: (Boolean) -> Unit,
)

@Composable
private fun Modifier.holdOrDragClickable(
    enabled: Boolean, click: () -> Unit, hold: (() -> Unit)?, drag: HoldDragCallbacks,
): Modifier {
    val currentClick by rememberUpdatedState(click)
    val currentHold by rememberUpdatedState(hold)
    val currentDrag by rememberUpdatedState(drag)
    val haptics = LocalHapticFeedback.current
    return this.semantics {
        onClick { if (enabled) currentClick(); enabled }
        onLongClick { if (enabled) currentHold?.invoke(); enabled }
    }.pointerInput(enabled) {
        if (!enabled) return@pointerInput
        awaitEachGesture {
            val down = awaitFirstDown()
            down.consume()
            var completedBeforeHold = false
            val up = withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
                val result = waitForUpOrCancellation()
                completedBeforeHold = true
                result
            }
            if (completedBeforeHold) {
                if (up != null) { up.consume(); currentClick() }
                return@awaitEachGesture
            }
            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
            var moved = false
            var delta = Offset.Zero
            var dropped = false
            try {
                while (true) {
                    val event = awaitPointerEvent()
                    val change = event.changes.firstOrNull { it.id == down.id } ?: break
                    if (event.changes.any { it.id != down.id && it.pressed } || change.isConsumed) break
                    if (!change.pressed) {
                        change.consume()
                        dropped = true
                        if (!moved) currentHold?.invoke()
                        break
                    }
                    val step = change.positionChange()
                    delta += step
                    // After the hold, scrolling is no longer competing for this pointer.
                    change.consume()
                    if (!moved && delta.getDistance() > viewConfiguration.touchSlop) {
                        moved = true
                        currentDrag.start()
                        currentDrag.move(delta)
                    } else if (moved) {
                        currentDrag.move(step)
                    }
                }
            } finally {
                if (moved) currentDrag.finish(dropped)
            }
        }
    }
}
