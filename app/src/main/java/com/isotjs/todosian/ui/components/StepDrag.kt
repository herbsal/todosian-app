package com.isotjs.todosian.ui.components

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DragIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.isotjs.todosian.R
import kotlin.math.abs

/** Rows whose order [StepDrag] changes. */
internal interface DragOrder {
    /** [id] and the rows that move with it. */
    fun blockOf(id: Long): Set<Long>

    /** The rows that [id] passes when it moves by one place; empty when it can't. */
    fun passedBy(id: Long, down: Boolean): List<Long>

    fun move(id: Long, down: Boolean)
}

/** A row held by its handle: it follows the finger and changes places with the rows it passes. */
@Stable
internal class StepDrag(private val state: DragOrder) {
    private var held by mutableStateOf<Long?>(null)

    /** The held row and those that move with it. */
    var block by mutableStateOf(emptySet<Long>())
        private set

    /** How far the block is from its place in the list. */
    var offset by mutableFloatStateOf(0f)
        private set

    val heights = HashMap<Long, Int>()
    var viewport: LayoutCoordinates? = null
    var heldRow: LayoutCoordinates? = null

    fun start(id: Long) {
        held = id
        block = state.blockOf(id)
        offset = 0f
    }

    fun end() {
        held = null
        block = emptySet()
        offset = 0f
        heldRow = null
    }

    fun isHeld(id: Long): Boolean = held == id

    fun by(delta: Float) {
        val id = held ?: return
        offset += delta
        while (true) {
            val down = offset > 0
            val passed = state.passedBy(id, down)
            val height = passed.sumOf { heights[it] ?: 0 }
            if (height == 0 || abs(offset) <= height / 2f) return
            state.move(id, down)
            offset += if (down) -height else height
        }
    }

    /** Scrolls on while the held step is at the top or bottom of the screen. */
    @Composable
    fun ScrollAtTheEdges(scroll: ScrollState) {
        val speed = with(LocalDensity.current) { 8.dp.toPx() }
        LaunchedEffect(held) {
            while (held != null) {
                withFrameNanos { }
                val screen = viewport?.takeIf { it.isAttached } ?: continue
                val row = heldRow?.takeIf { it.isAttached } ?: continue
                val top = screen.localPositionOf(row, Offset.Zero).y
                val step = when {
                    top < 0 && offset < 0 -> -speed
                    top + row.size.height > screen.size.height && offset > 0 -> speed
                    else -> continue
                }
                by(scroll.scrollBy(step))
            }
        }
    }
}

/** Draws the row of the step [id] where the finger holds it. */
@Composable
internal fun Modifier.draggedStep(drag: StepDrag, id: Long): Modifier {
    val measured = onSizeChanged { drag.heights[id] = it.height }
    if (id !in drag.block) return measured
    return measured
        .zIndex(1f)
        .graphicsLayer { translationY = drag.offset }
        .onGloballyPositioned { if (drag.isHeld(id)) drag.heldRow = it }
        .background(MaterialTheme.colorScheme.surfaceContainerHigh)
}

@Composable
internal fun DragHandle(drag: StepDrag, id: Long) {
    val haptics = LocalHapticFeedback.current
    Box(
        contentAlignment = Alignment.CenterStart,
        modifier = Modifier
            .size(width = 36.dp, height = 48.dp)
            .pointerInput(drag, id) {
                detectVerticalDragGestures(
                    onDragStart = {
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        drag.start(id)
                    },
                    onDragEnd = drag::end,
                    onDragCancel = drag::end,
                ) { change, delta ->
                    change.consume()
                    drag.by(delta)
                }
            },
    ) {
        Icon(Icons.Filled.DragIndicator, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** Moving a step without dragging, for screen readers. */
@Composable
internal fun Modifier.moveActions(up: Boolean, down: Boolean, onMove: (down: Boolean) -> Unit): Modifier {
    val upLabel = stringResource(R.string.subtask_plan_move_up)
    val downLabel = stringResource(R.string.subtask_plan_move_down)
    return semantics {
        customActions = buildList {
            if (up) add(CustomAccessibilityAction(upLabel) { onMove(false); true })
            if (down) add(CustomAccessibilityAction(downLabel) { onMove(true); true })
        }
    }
}
