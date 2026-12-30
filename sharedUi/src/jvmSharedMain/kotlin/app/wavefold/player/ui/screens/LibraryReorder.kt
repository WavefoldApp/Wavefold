package app.wavefold.player.ui.screens

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.runtime.*
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import app.wavefold.player.ui.components.SHELF_CARD_WIDTH
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.unit.toSize
import androidx.compose.ui.zIndex
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.wavefold.player.data.model.ShelfItem
import app.wavefold.player.ui.components.HoldDragCallbacks
import app.wavefold.player.ui.player.PlayerSettings
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.abs

/** Insertion shifts only the cards between the old and new slot, not unrelated ones. */
internal object LibraryDragSlots {
    // A small Schmitt-trigger around the boundary prevents jitter when a
    // finger hovers over the middle of two cards, without slowing a real move.
    fun shouldSwitch(currentDistance: Float, candidateDistance: Float, slotDistance: Float): Boolean =
        candidateDistance + slotDistance * 0.10f < currentDistance

    // Clamp each delta, not the accumulating unbounded pointer: reversing
    // direction at an edge must move the card immediately.
    fun advance(position: Float, delta: Float, min: Float, max: Float): Float =
        (position + delta).coerceIn(min, max)

    fun destination(index: Int, from: Int, to: Int): Int = when {
        index == from -> to
        from < to && index in (from + 1)..to -> index - 1
        from > to && index in to until from -> index + 1
        else -> index
    }
}

/** The shelf owns the drag; visual slot positions are frozen until an animated drop commits. */
internal class LibraryCardDrag(private val axis: DragAxis) {
    enum class DragAxis { Horizontal, Vertical, Grid }
    val bounds = mutableMapOf<String, Rect>()
    // Read the animation states only while settling a drop. No per-frame
    // bookkeeping or recomposition of the whole shelf.
    val animatedOffsets = mutableStateMapOf<String, State<Offset>>()
    var active by mutableStateOf<String?>(null)
        private set
    var target by mutableStateOf<String?>(null)
        private set
    var offset by mutableStateOf(Offset.Zero)
        private set
    var settling by mutableStateOf(false)
        private set
    private var center = Offset.Zero
    private var slots = emptyList<Pair<String, Rect>>()

    fun begin(id: String) {
        if (active != null) return
        val rect = bounds[id] ?: return
        // Keep layout coordinates stable while graphics layers slide. The
        // pointer source never changes position, so moving cards cannot feed
        // their own translation back into hit testing.
        slots = bounds.toList().sortedWith(when(axis) {
            DragAxis.Horizontal -> compareBy { it.second.center.x }
            DragAxis.Vertical -> compareBy { it.second.center.y }
            DragAxis.Grid -> compareBy<Pair<String, Rect>> { it.second.top }.thenBy { it.second.left }
        })
        center = rect.center
        offset = Offset.Zero
        active = id
        target = id
    }

    fun move(id: String, step: Offset) {
        if (active != id || settling || slots.isEmpty()) return
        val raw = center + offset
        val point = Offset(
            if (axis == DragAxis.Vertical) center.x else LibraryDragSlots.advance(raw.x, step.x, slots.minOf { it.second.center.x }, slots.maxOf { it.second.center.x }),
            if (axis == DragAxis.Horizontal) center.y else LibraryDragSlots.advance(raw.y, step.y, slots.minOf { it.second.center.y }, slots.maxOf { it.second.center.y }),
        )
        offset = point - center
        fun distance(a: Offset, b: Offset): Float = when (axis) {
            DragAxis.Horizontal -> abs(a.x - b.x)
            DragAxis.Vertical -> abs(a.y - b.y)
            DragAxis.Grid -> (a - b).getDistance()
        }
        val candidate = slots.minByOrNull { (_, rect) -> distance(point, rect.center) } ?: return
        val previous = slots.firstOrNull { it.first == target }
        if (previous == null || (candidate.first != previous.first &&
                LibraryDragSlots.shouldSwitch(
                    distance(point, previous.second.center),
                    distance(point, candidate.second.center),
                    distance(previous.second.center, candidate.second.center),
                ))) {
            target = candidate.first
        }
    }

    fun displacement(id: String): Offset {
        val fromId = active ?: return Offset.Zero
        val toId = target ?: return Offset.Zero
        val from = slots.indexOfFirst { it.first == fromId }
        val to = slots.indexOfFirst { it.first == toId }
        val index = slots.indexOfFirst { it.first == id }
        if (from < 0 || to < 0 || index < 0 || index == from) return Offset.Zero
        val destination = LibraryDragSlots.destination(index,from,to)
        return slots[destination].second.center - slots[index].second.center
    }

    fun cancel() {
        active = null
        target = null
        settling = false
        offset = Offset.Zero
        slots = emptyList()
    }

    /** Settle the lifted tile into the slot, then persist exactly once. */
    suspend fun finish(id: String, drop: Boolean, reduceMotion: Boolean, reorder: (String, String) -> Unit) {
        if (active != id || settling) return
        settling = true
        val destination = if (drop) target ?: id else id
        target = destination
        val end = slots.firstOrNull { it.first == destination }?.second?.center?.minus(center) ?: Offset.Zero
        try {
            if (!reduceMotion) {
                val motion = Animatable(offset, Offset.VectorConverter)
                motion.animateTo(end, spring(
                    dampingRatio = Spring.DampingRatioNoBouncy,
                    stiffness = 560f,
                    visibilityThreshold = Offset(0.5f, 0.5f),
                )) { offset = value }
                // If the last neighbor started shifting just before release,
                // leave the old layout in place until it arrives too. The
                // final permutation then replaces the translated positions
                // without a visible snap. Offscreen items do not block.
                withFrameNanos { }
                withTimeoutOrNull(500L) {
                    snapshotFlow {
                        active != id || slots.all { (other, _) ->
                            other == id || animatedOffsets[other]?.let {
                                (it.value - displacement(other)).getDistance() <= 0.75f
                            } != false
                        }
                    }.first { it }
                }
            } else offset = end
            if (active == id && drop && id != destination) reorder(id, destination)
        } finally {
            if (active == id) cancel()
        }
    }
}

@Composable
internal fun ReorderableLibraryCard(
    item: ShelfItem,
    onClick: () -> Unit,
    onLongPress: () -> Unit,
    modifier: Modifier = Modifier.width(SHELF_CARD_WIDTH),
    isPinned: Boolean,
    isCurrent: Boolean,
    isPlaying: Boolean,
    listLayout: Boolean = false,
    drag: LibraryCardDrag?,
    onReorder: ((String, String) -> Unit)?,
) {
    val id = item.browseId?.takeUnless { it == "wavefold:organization:create" || it == "wavefold:organization:archive" }
    if (drag == null || id == null || onReorder == null) {
        ShelfCard(item, onClick, onLongPress, modifier, isPinned, isCurrent, isPlaying, listLayout)
        return
    }
    val motionReduced by PlayerSettings.reduceAnimation.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    val lifted = drag.active == id
    val activeId = drag.active
    // A critically damped animation keeps its velocity when retargeted.
    // A direct reversal therefore glides instead of restarting a timed tween.
    // Key by drag session so the newly committed layout is never translated
    // through a stale offset, and keep reduced motion truly immediate.
    val shifted = remember(activeId) { Animatable(Offset.Zero, Offset.VectorConverter) }
    val shiftState = remember(shifted) { shifted.asState() }
    LaunchedEffect(shifted, motionReduced) {
        // Launch the next target into the same Animatable, which interrupts
        // its previous motion while carrying its current velocity forward.
        // A fresh drag always starts from zero, even when a fast finger moves
        // across a slot before the first recomposition.
        snapshotFlow { drag.displacement(id) }.collect { requestedShift ->
            launch {
                if (motionReduced) shifted.snapTo(requestedShift)
                else shifted.animateTo(requestedShift, spring(
                    dampingRatio = Spring.DampingRatioNoBouncy,
                    stiffness = 650f,
                    visibilityThreshold = Offset(0.5f, 0.5f),
                ))
            }
        }
    }
    val liftScale = animateFloatAsState(
        targetValue = if (lifted && !drag.settling && !motionReduced) 1.025f else 1f,
        animationSpec = if (motionReduced) snap() else spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = 700f,
        ),
        label = "libraryCardLift",
    )
    DisposableEffect(id, drag, shiftState) {
        drag.animatedOffsets[id] = shiftState
        onDispose {
            if (drag.animatedOffsets[id] === shiftState) drag.animatedOffsets.remove(id)
        }
    }
    DisposableEffect(id, drag) {
        onDispose { drag.bounds.remove(id); if (drag.active == id) drag.cancel() }
    }
    ShelfCard(item, onClick, onLongPress,
        modifier = modifier.zIndex(if (lifted) 5f else 0f).onGloballyPositioned {
            drag.bounds[id] = Rect(it.positionInWindow(), it.size.toSize())
        },
        isPinned = isPinned, isCurrent = isCurrent, isPlaying = isPlaying, listLayout = listLayout,
        reorder = HoldDragCallbacks({ drag.begin(id) }, { drag.move(id,it) },
            { drop -> scope.launch { drag.finish(id,drop,motionReduced,onReorder) } }),
        dragVisual = Modifier.graphicsLayer {
            val translation = if (lifted) drag.offset else if (activeId != null) shifted.value else Offset.Zero
            translationX = translation.x
            translationY = translation.y
            scaleX = liftScale.value
            scaleY = scaleX
        }.background(if (lifted) MaterialTheme.colorScheme.surface else Color.Transparent, RoundedCornerShape(12.dp)))
}
