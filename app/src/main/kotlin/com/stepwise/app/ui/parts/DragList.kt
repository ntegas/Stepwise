package com.stepwise.app.ui.parts

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.stepwise.app.R
import com.stepwise.app.design.colors
import com.stepwise.app.ui.LocalPageScroll
import com.stepwise.app.ui.scene

/** The place of the row under the finger while it is being dragged. */
private class Drag(
    initial: List<String>,
) {
    var order by mutableStateOf(initial)
    var held by mutableStateOf<String?>(null)
    var offset by mutableFloatStateOf(0f)
    val heights = mutableMapOf<String, Int>()
    var top = 0f

    fun moveBy(y: Float) {
        offset += y
        val id = held ?: return
        while (true) {
            val at = order.indexOf(id)
            val to = if (offset > 0) at + 1 else at - 1
            val height = order.getOrNull(to)?.let(heights::get) ?: return
            if (kotlin.math.abs(offset) < height / 2f + 1) return
            order = swapped(order, at, to)
            offset -= if (to > at) height else -height
        }
    }
}

private fun swapped(
    ids: List<String>,
    from: Int,
    to: Int,
): List<String> = ids.toMutableList().apply { add(to, removeAt(from)) }

/** Rows that change places: hold and drag. A screen reader gets "Выше" and "Ниже" instead. */
@Composable
fun <T> DragList(
    items: List<T>,
    id: (T) -> String,
    onOrder: (List<String>) -> Unit,
    enabled: Boolean = true,
    row: @Composable (item: T, isFirst: Boolean) -> Unit,
) {
    val ids = items.map(id)
    val drag = remember(ids) { Drag(ids) }
    val byId = items.associateBy(id)
    val save by rememberUpdatedState(onOrder)
    EdgeScroll(drag)
    Column {
        drag.order.forEachIndexed { at, itemId ->
            val item = byId[itemId] ?: return@forEachIndexed
            key(itemId) {
                Box(
                    if (enabled &&
                        items.size > 1
                    ) {
                        Modifier.draggable(drag, itemId) { save(it) }
                    } else {
                        Modifier
                    },
                ) { row(item, at == 0) }
            }
        }
    }
}

@Composable
private fun Modifier.draggable(
    drag: Drag,
    id: String,
    onOrder: (List<String>) -> Unit,
): Modifier {
    val haptic = LocalHapticFeedback.current
    val isHeld = drag.held == id
    val up = scene.text(R.string.move_up)
    val down = scene.text(R.string.move_down)
    val card = colors.card
    val lifted =
        if (isHeld) {
            Modifier
                .zIndex(1f)
                .graphicsLayer { translationY = drag.offset }
                .shadow(12.dp, RoundedCornerShape(16.dp))
                .background(card)
        } else {
            Modifier
        }
    return this
        .onSizeChanged { drag.heights[id] = it.height }
        .then(if (isHeld) Modifier.onGloballyPositioned { drag.top = it.positionInWindow().y } else Modifier)
        .then(lifted)
        .semantics {
            val at = drag.order.indexOf(id)
            customActions =
                listOfNotNull(
                    CustomAccessibilityAction(up) { onOrder(swapped(drag.order, at, at - 1)).let { true } }.takeIf {
                        at >
                            0
                    },
                    CustomAccessibilityAction(down) { onOrder(swapped(drag.order, at, at + 1)).let { true } }
                        .takeIf { at < drag.order.lastIndex },
                )
        }.pointerInput(drag, id) {
            detectDragGesturesAfterLongPress(
                onDragStart = {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    drag.held = id
                    drag.offset = 0f
                },
                onDragEnd = {
                    drag.held = null
                    onOrder(drag.order)
                },
                onDragCancel = { drag.held = null },
            ) { change, by ->
                change.consume()
                drag.moveBy(by.y)
            }
        }
}

/** Moves the page while a row is held near its edge. */
@Composable
private fun EdgeScroll(drag: Drag) {
    val scroll = LocalPageScroll.current ?: return
    val density = LocalDensity.current
    val height = LocalWindowInfo.current.containerSize.height
    LaunchedEffect(drag.held) {
        if (drag.held == null) return@LaunchedEffect
        val edge = with(density) { 130.dp.toPx() }
        val step = with(density) { 7.dp.toPx() }
        while (true) {
            withFrameNanos { }
            val y = drag.top + drag.offset
            val by =
                if (y < edge) {
                    -step
                } else if (y > height - edge * 2) {
                    step
                } else {
                    0f
                }
            if (by != 0f) drag.moveBy(scroll.scrollBy(by))
        }
    }
}
