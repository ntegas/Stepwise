package com.stepwise.feature.today

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.stepwise.core.designsystem.theme.StepwiseSpacing
import com.stepwise.core.model.TodayItem
import com.stepwise.domain.usecase.stableKey
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

private const val DRAG_HANDLE_ROWS = 3

/**
 * Live state for the Today standalone-items drag gesture (plan §1, "Перетаскивание"). [order] is
 * the list's current, possibly mid-drag, arrangement; `null` means "trust the upstream manual
 * order as rendered," the normal non-dragging state. [offsetY] is the cumulative drag distance
 * not yet consumed by a swap (or by autoscroll) since the last one - it is what visually offsets
 * the dragged row between discrete swap steps. [rowHeights] is populated from each row's own
 * measured size (`Modifier.onSizeChanged`) and read by [reorderByDrag] to decide when the dragged
 * item has crossed far enough past a neighbor to swap with it.
 */
internal class DragReorderState {
    var draggedKey by mutableStateOf<String?>(null)
    var offsetY by mutableFloatStateOf(0f)
    var order by mutableStateOf<List<TodayItem>?>(null)
    val rowHeights = mutableMapOf<String, Int>()

    fun cancel() {
        draggedKey = null
        offsetY = 0f
        order = null
    }
}

/** Everything [DragHandleGlyph]'s gesture needs besides the touched [TodayItem] itself. */
internal class DragController(
    val dragState: DragReorderState,
    val standalone: List<TodayItem>,
    val lazyListState: LazyListState,
    val coroutineScope: CoroutineScope,
    val onDragReordered: (List<TodayItem>) -> Unit,
)

/** [displayedItems] is what `TodayScreen` renders; [controller] is non-null only while dragging is actually offered. */
internal class DragReorderResult(
    val displayedItems: List<TodayItem>,
    val controller: DragController?,
)

/**
 * Owns the drag-reorder state machine so `TodayAgendaContent` itself stays a plain layout
 * function. Resets to trusting [standalone] once a drag ends and the committed order round-trips
 * back from [TodayOrderStore] (same list reference/content, nothing left to override); cancels an
 * in-progress drag outright if [standalone] changes to a different *set* of items while dragging
 * (a completion, a day change, a sync landing mid-gesture) rather than risk reordering a list that
 * no longer matches what the finger is dragging.
 */
@Composable
internal fun rememberDragReorder(
    standalone: List<TodayItem>,
    orderMode: TodayOrderMode,
    onDragReordered: (List<TodayItem>) -> Unit,
    lazyListState: LazyListState,
): DragReorderResult {
    val dragState = remember { DragReorderState() }
    val coroutineScope = rememberCoroutineScope()
    LaunchedEffect(standalone) {
        val active = dragState.order
        if (dragState.draggedKey != null) {
            if (active != null && !sameItemSet(standalone, active)) dragState.cancel()
        } else {
            dragState.order = null
        }
    }
    val displayed = dragState.order ?: standalone
    val controller =
        DragController(dragState, standalone, lazyListState, coroutineScope, onDragReordered)
            .takeIf { orderMode == TodayOrderMode.MANUAL && displayed.size > 1 }
    return DragReorderResult(displayed, controller)
}

/**
 * Applies one drag step: swaps [draggedKey] with its neighbor each time the cumulative, signed
 * [offsetY] (px) crosses half that neighbor's own measured height - the usual "swap past the
 * midpoint" rule, so a swap tracks how far the finger actually moved rather than firing on every
 * pixel. Returns the possibly-reordered list and the leftover offset still to account for (so a
 * fast drag that crosses more than one neighbor in a single callback keeps swapping until it no
 * longer clears a threshold, instead of only ever moving one position per callback).
 */
internal fun reorderByDrag(
    order: List<TodayItem>,
    draggedKey: String,
    offsetY: Float,
    heightOf: (String) -> Int,
): Pair<List<TodayItem>, Float> {
    var items = order
    var offset = offsetY
    var index = items.indexOfFirst { it.stableKey() == draggedKey }
    if (index < 0) return items to offset
    while (true) {
        val step = nextSwapStep(items, index, offset, heightOf) ?: break
        items = items.swapped(index, step.targetIndex)
        offset = step.remainingOffset
        index = step.targetIndex
    }
    return items to offset
}

/**
 * One swap [reorderByDrag] can still take from [index] at the current [offset], or `null` if none
 * clears its neighbor's half-height threshold.
 */
private class SwapStep(
    val targetIndex: Int,
    val remainingOffset: Float,
)

private fun nextSwapStep(
    items: List<TodayItem>,
    index: Int,
    offset: Float,
    heightOf: (String) -> Int,
): SwapStep? {
    val neighborIndex = if (offset > 0f) index + 1 else index - 1
    val neighbor = items.getOrNull(neighborIndex) ?: return null
    val neighborHeight = heightOf(neighbor.stableKey())
    return when {
        offset > 0f && offset > neighborHeight / 2f -> SwapStep(neighborIndex, offset - neighborHeight)
        offset < 0f && -offset > neighborHeight / 2f -> SwapStep(neighborIndex, offset + neighborHeight)
        else -> null
    }
}

private fun <T> List<T>.swapped(
    a: Int,
    b: Int,
): List<T> = toMutableList().apply { this[a] = this[b].also { this[b] = this[a] } }

/**
 * True when [a] and [b] hold the same set of items regardless of order - used to tell "the drag
 * itself reordered this list" (expected, same key set) apart from "something else mutated the
 * agenda mid-drag" (a completion, a day change, a sync) - the latter cancels the drag outright
 * rather than risk silently reordering a list that no longer matches what the finger is dragging.
 */
internal fun sameItemSet(
    a: List<TodayItem>,
    b: List<TodayItem>,
): Boolean = a.map { it.stableKey() }.toSet() == b.map { it.stableKey() }.toSet()

/**
 * A small grip of dots rather than a Material icon - neither `DragHandle` nor `DragIndicator`
 * resolves against this project's pinned `material-icons-core` (confirmed by a direct compile
 * probe before writing this), and `material-icons-extended` is a much larger artifact for one
 * glyph (`DEPENDENCY_POLICY.md`). Owns the drag gesture itself: touching and moving this handle
 * is the only way to start a drag, so an ordinary tap/scroll elsewhere on the row is unaffected.
 */
@Composable
internal fun DragHandleGlyph(
    item: TodayItem,
    drag: DragController,
) {
    val description = stringResource(R.string.today_reorder_handle)
    val color = MaterialTheme.colorScheme.onSurfaceVariant
    Column(
        modifier =
            Modifier
                .semantics { contentDescription = description }
                .pointerInput(item.stableKey()) {
                    detectDragGestures(
                        onDragStart = {
                            drag.dragState.draggedKey = item.stableKey()
                            drag.dragState.offsetY = 0f
                            drag.dragState.order = drag.standalone
                        },
                        onDrag = { change, dragAmount ->
                            change.consume()
                            onDragMoved(dragAmount.y, drag)
                        },
                        onDragEnd = { onDragFinished(drag) },
                        onDragCancel = { drag.dragState.cancel() },
                    )
                },
        verticalArrangement = Arrangement.spacedBy(StepwiseSpacing.extraSmall),
    ) {
        repeat(DRAG_HANDLE_ROWS) {
            Row(horizontalArrangement = Arrangement.spacedBy(StepwiseSpacing.extraSmall)) {
                repeat(2) {
                    Box(Modifier.size(StepwiseSpacing.extraSmall).background(color, CircleShape))
                }
            }
        }
    }
}

/**
 * One drag-move callback: advances [DragReorderState.order] via [reorderByDrag], then either
 * feeds any leftover offset at the top/bottom of the list into [LazyListState.scrollBy] (the
 * dragged item has nowhere left to swap with, so treat "finger still moving past the list's own
 * edge" as a request to scroll) or keeps it as [DragReorderState.offsetY] so the dragged row keeps
 * visually tracking the finger between two discrete swap steps.
 */
private fun onDragMoved(
    deltaY: Float,
    drag: DragController,
) {
    val state = drag.dragState
    val draggedKey = state.draggedKey ?: return
    val current = state.order ?: drag.standalone
    val (reordered, leftover) =
        reorderByDrag(current, draggedKey, state.offsetY + deltaY) { key ->
            state.rowHeights[key] ?: state.rowHeights[draggedKey] ?: 0
        }
    state.order = reordered
    val index = reordered.indexOfFirst { it.stableKey() == draggedKey }
    val atStart = index == 0
    val atEnd = index == reordered.lastIndex
    val overscroll =
        when {
            atStart && leftover < 0f -> leftover
            atEnd && leftover > 0f -> leftover
            else -> null
        }
    if (overscroll == null) {
        state.offsetY = leftover
    } else {
        state.offsetY = 0f
        drag.coroutineScope.launch { drag.lazyListState.scrollBy(overscroll) }
    }
}

/** Commits the drag's final arrangement once, mirroring [TodayViewModel.onDragReordered]'s contract. */
private fun onDragFinished(drag: DragController) {
    val order = drag.dragState.order
    drag.dragState.cancel()
    if (order != null) drag.onDragReordered(order)
}
