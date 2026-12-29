package to.wim.tvfavorites.ui.theme

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.gestures.ScrollableState
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import to.wim.tvfavorites.R

// Design kit for this app.
// Reordering looks and works the same everywhere: a drag handle at the end of each row, the
// dragged row lifted with a shadow, and Move up / Move down for screen readers.

/**
 * The grip a row is dragged by, at the end of the row (48dp touch target). Decorative on its
 * own: [ReorderableColumn] adds the screen reader actions to it; a list with its own drag code
 * puts Move up / Move down on the row instead.
 */
@Composable
fun DragHandle(modifier: Modifier = Modifier) {
    Box(modifier.size(48.dp), contentAlignment = Alignment.Center) {
        Icon(
            painterResource(R.drawable.ic_drag_handle),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** What a row of a [ReorderableColumn] needs: put [DragHandle] with [handleModifier] at its end. */
class ReorderableItemScope internal constructor(
    /** True while this row is being dragged. */
    val isDragging: Boolean,
    /** Makes a [DragHandle] drag this row (and gives it Move up / Move down for screen readers). */
    val handleModifier: Modifier,
    /** The row's corners: the group's at its ends, small in between, and round while it is lifted. */
    val shape: Shape,
)

/**
 * The scrolling page a [ReorderableColumn] is on: dragging a row to its edge scrolls it.
 * [onScrolled] hears how far, for a top bar that changes with the scroll position.
 */
class ReorderViewport(
    val scroll: ScrollableState,
    val onScrolled: (Float) -> Unit = {},
) {
    internal var coordinates: LayoutCoordinates? = null
}

/** Marks the scrolling element of [viewport]; before `verticalScroll` in the chain. */
fun Modifier.reorderViewport(viewport: ReorderViewport): Modifier = onGloballyPositioned { viewport.coordinates = it }

/**
 * A short list (settings rows, a dialog's list) whose rows are reordered by dragging their
 * [DragHandle]. The dragged row moves at once and is lifted; [onMove] gets the old and the new
 * position when it is dropped. Rows for which [movable] is false stay where they are: they have
 * no handle to drag, and other rows can't pass them.
 */
@Composable
fun <T> ReorderableColumn(
    items: List<T>,
    key: (T) -> Any,
    onMove: (from: Int, to: Int) -> Unit,
    modifier: Modifier = Modifier,
    movable: (T) -> Boolean = { true },
    viewport: ReorderViewport? = null,
    row: @Composable ReorderableItemScope.(item: T) -> Unit,
) {
    // A working copy, so a dragged row moves before the change is stored; it follows [items]
    // again once the stored order comes back (or after a second, if nothing changed).
    val order = remember { mutableStateListOf<T>() }
    var dragged by remember { mutableStateOf<Any?>(null) }
    var draggedFrom by remember { mutableIntStateOf(-1) }
    // The rows as they were when the drag began: positions only mean something in that list.
    var draggedIn by remember { mutableStateOf(emptyList<Any>()) }
    var offset by remember { mutableFloatStateOf(0f) }
    var waitingFor by remember { mutableStateOf<List<T>?>(null) }
    if (dragged == null && items != waitingFor && order.toList() != items) {
        order.clear()
        order.addAll(items)
    }
    LaunchedEffect(items) { waitingFor = null }
    LaunchedEffect(waitingFor) {
        if (waitingFor != null) {
            delay(1000)
            waitingFor = null
        }
    }
    val heights = remember { mutableStateMapOf<Any, Int>() }
    val currentItems by rememberUpdatedState(items)
    val currentOnMove by rememberUpdatedState(onMove)
    val currentKey by rememberUpdatedState(key)
    val currentMovable by rememberUpdatedState(movable)
    val haptics = LocalHapticFeedback.current
    val reorder = stringResource(R.string.action_reorder)
    val moveUp = stringResource(R.string.action_move_up)
    val moveDown = stringResource(R.string.action_move_down)
    val scope = rememberCoroutineScope()
    val gap = with(LocalDensity.current) { AppShapes.TileGap.toPx() }
    val edge = with(LocalDensity.current) { 56.dp.toPx() }
    val places = remember { mutableMapOf<Any, LayoutCoordinates>() }
    val settleSpec = MaterialTheme.motionScheme.defaultSpatialSpec<Float>()

    fun indexOf(k: Any) = order.indexOfFirst { currentKey(it) == k }

    fun canSwap(to: Int) = to in order.indices && currentMovable(order[to])

    fun heightAt(index: Int) = order.getOrNull(index)?.let { heights[currentKey(it)] }?.toFloat() ?: 0f

    // One step for screen readers: stored at once.
    fun step(k: Any, by: Int): Boolean {
        val from = currentItems.indexOfFirst { currentKey(it) == k }
        val to = from + by
        if (from < 0 || to !in currentItems.indices || !currentMovable(currentItems[to])) return false
        currentOnMove(from, to)
        return true
    }

    // Past half the neighbour: swap with it and keep the row under the finger.
    fun follow(k: Any) {
        val at = indexOf(k)
        val next = heightAt(at + 1)
        val previous = heightAt(at - 1)
        if (offset > next / 2 && canSwap(at + 1)) {
            order.add(at + 1, order.removeAt(at))
            offset -= next + gap
            haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
        } else if (offset < -previous / 2 && canSwap(at - 1)) {
            order.add(at - 1, order.removeAt(at))
            offset += previous + gap
            haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
        }
    }

    // A row held at the top or bottom edge of the page scrolls the page under it.
    LaunchedEffect(dragged, viewport) {
        val k = dragged ?: return@LaunchedEffect
        val page = viewport ?: return@LaunchedEffect
        while (true) {
            withFrameNanos { }
            val container = page.coordinates?.takeIf { it.isAttached } ?: continue
            val place = places[k]?.takeIf { it.isAttached } ?: continue
            val top = container.localPositionOf(place, Offset.Zero).y + offset
            val step = edgeScroll(top, top + place.size.height, container.size.height.toFloat(), edge)
            val scrolled = if (step == 0f) 0f else page.scroll.scrollBy(step)
            if (scrolled == 0f) {
                // Nothing to scroll: wait until the finger moves again.
                val at = offset
                snapshotFlow { offset }.first { it != at }
            } else {
                offset += scrolled
                page.onScrolled(scrolled)
                follow(k)
            }
        }
    }

    Column(modifier, verticalArrangement = Arrangement.spacedBy(AppShapes.TileGap)) {
        order.forEachIndexed { index, item ->
            val k = key(item)
            key(k) {
                val isDragging = dragged == k
                val canMove = movable(item)
                // Let go: the row glides from under the finger into its place.
                val settle = remember { Animatable(0f) }

                fun settleFrom(from: Float) {
                    scope.launch(start = CoroutineStart.UNDISPATCHED) {
                        settle.snapTo(from)
                        settle.animateTo(0f, settleSpec)
                    }
                }
                val handle =
                    if (!canMove) {
                        Modifier
                    } else {
                        Modifier
                            // A stop of its own for a screen reader: the actions of a part of the row aren't offered on the row.
                            .semantics(mergeDescendants = true) {
                                contentDescription = reorder
                                customActions =
                                    listOf(
                                        CustomAccessibilityAction(moveUp) { step(k, -1) },
                                        CustomAccessibilityAction(moveDown) { step(k, 1) },
                                    )
                            }.pointerInput(k) {
                                detectDragGestures(
                                    onDragStart = {
                                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                        dragged = k
                                        draggedFrom = indexOf(k)
                                        draggedIn = currentItems.map(currentKey)
                                        offset = 0f
                                    },
                                    onDrag = { change, amount ->
                                        change.consume()
                                        offset += amount.y
                                        follow(k)
                                    },
                                    onDragEnd = {
                                        val to = indexOf(k)
                                        val from = draggedFrom
                                        settleFrom(offset)
                                        dragged = null
                                        offset = 0f
                                        when {
                                            // Another device added or removed one meanwhile: show the list as it is now.
                                            currentItems.map(currentKey) != draggedIn -> {
                                                order.clear()
                                                order.addAll(currentItems)
                                            }
                                            from >= 0 && to >= 0 && from != to -> {
                                                waitingFor = currentItems
                                                currentOnMove(from, to)
                                            }
                                        }
                                    },
                                    onDragCancel = {
                                        settleFrom(offset)
                                        dragged = null
                                        offset = 0f
                                        order.clear()
                                        order.addAll(currentItems)
                                    },
                                )
                            }
                    }
                val elevation by animateDpAsState(if (isDragging) 6.dp else 0.dp, label = "elevation")
                val top by animateDpAsState(if (isDragging || index == 0) AppShapes.GroupCorner else AppShapes.TileCorner, label = "top")
                val bottom by animateDpAsState(if (isDragging || index == order.lastIndex) AppShapes.GroupCorner else AppShapes.TileCorner, label = "bottom")
                val shape = RoundedCornerShape(topStart = top, topEnd = top, bottomStart = bottom, bottomEnd = bottom)
                Box(
                    Modifier
                        .onSizeChanged { heights[k] = it.height }
                        .onGloballyPositioned { places[k] = it }
                        .zIndex(if (isDragging) 2f else if (settle.isRunning) 1f else 0f)
                        .animatePlacement(enabled = !isDragging && !settle.isRunning)
                        .graphicsLayer {
                            translationY = if (isDragging) offset else settle.value
                            shadowElevation = elevation.toPx()
                            this.shape = shape
                        },
                ) {
                    ReorderableItemScope(isDragging, handle, shape).row(item)
                }
            }
        }
    }
}

/**
 * How far to scroll in one frame while a row from [top] to [bottom] is dragged on a page [height]
 * tall: faster the further it is into the [edge] zone, nothing in the middle.
 */
internal fun edgeScroll(
    top: Float,
    bottom: Float,
    height: Float,
    edge: Float,
): Float =
    when {
        bottom > height - edge && top > edge -> ((bottom - (height - edge)) / edge).coerceAtMost(1f) * edge / 6
        top < edge && bottom < height - edge -> -((edge - top) / edge).coerceAtMost(1f) * edge / 6
        else -> 0f
    }
