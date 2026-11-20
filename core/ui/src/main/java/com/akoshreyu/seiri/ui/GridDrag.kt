/*
 * Copyright (C) 2026 AkoShreyu
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.akoshreyu.seiri.ui

import android.view.HapticFeedbackConstants
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.withFrameNanos
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Long-press selects the photo under the finger and drags a range.
 * Inside the top or bottom 56 dp, the grid auto-scrolls up to 600 dp/s.
 * A second finger ends the drag. Movement past slop before the long-press is a scroll.
 */
@Composable
fun Modifier.photoDragSelect(
    itemAt: (Offset) -> Long?,
    viewportHeightPx: () -> Float,
    scrollBy: suspend (Float) -> Unit,
    onLongPress: (Long) -> Unit,
    onMove: (Long) -> Unit,
    onEnd: () -> Unit,
    selectionActive: Boolean = false,
): Modifier {
    val view = LocalView.current
    val itemSink = rememberUpdatedState(itemAt)
    val heightSink = rememberUpdatedState(viewportHeightPx)
    val scrollSink = rememberUpdatedState(scrollBy)
    val pressSink = rememberUpdatedState(onLongPress)
    val moveSink = rememberUpdatedState(onMove)
    val endSink = rememberUpdatedState(onEnd)
    val selectionActiveSink = rememberUpdatedState(selectionActive)
    // Layout position of this node. A toolbar that pushes the grid down changes it
    // while the finger stays still; that shift must not become a drag delta.
    val layoutInRoot = remember { floatArrayOf(0f, 0f) }
    return onGloballyPositioned { coordinates ->
        val root = coordinates.positionInRoot()
        layoutInRoot[0] = root.x
        layoutInRoot[1] = root.y
    }.pointerInput(Unit) {
        val zone = GridZoomMotion.SCROLL_ZONE_DP.dp.toPx()
        val maxSpeed = GridZoomMotion.SCROLL_MAX_DP_PER_SEC.dp.toPx()
        val slop = viewConfiguration.touchSlop
        val timeout = viewConfiguration.longPressTimeoutMillis
        coroutineScope {
            val scope = this
            var dragging = false
            var last = Offset.Zero
            val scroller = scope.launch {
                var previous = 0L
                while (isActive) {
                    if (!dragging) {
                        previous = 0L
                        delay(32)
                        continue
                    }
                    val now = withFrameNanos { it }
                    val dt = if (previous == 0L) 0f else (now - previous) / 1_000_000_000f
                    previous = now
                    if (dt <= 0f) continue
                    val speed = edgeAutoScrollPxPerSec(last.y, heightSink.value(), zone, maxSpeed)
                    if (speed != 0f) {
                        scrollSink.value(speed * dt)
                        itemSink.value(last)?.let { moveSink.value(it) }
                    }
                }
            }
            try {
                val input = this@pointerInput
                input.awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                    val origin = down.position
                    val originRoot = Offset(layoutInRoot[0], layoutInRoot[1])
                    fun adjusted(local: Offset): Offset = pointerAdjustedForLayoutShift(
                        local,
                        Offset(layoutInRoot[0], layoutInRoot[1]),
                        originRoot,
                    )
                    var armed = false
                    var held = origin
                    var heldAt = down.uptimeMillis
                    fun arm(at: Offset): Boolean {
                        val id = itemSink.value(at) ?: return false
                        armed = true
                        dragging = true
                        last = at
                        view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                        pressSink.value(id)
                        return true
                    }
                    val isActiveSelection = selectionActiveSink.value
                    while (true) {
                        // A finger held still sends no events, so the long-press fires on timeout.
                        val event = if (armed) {
                            awaitPointerEvent(PointerEventPass.Initial)
                        } else if (isActiveSelection) {
                            // Selection is already active: respond immediately to pointer motion without waiting for long-press
                            awaitPointerEvent(PointerEventPass.Initial)
                        } else {
                            val left = (down.uptimeMillis + timeout - heldAt).coerceAtLeast(0L)
                            withTimeoutOrNull(left) { awaitPointerEvent(PointerEventPass.Initial) }
                        }
                        if (event == null) {
                            if (!arm(adjusted(held))) break
                            continue
                        }
                        if (event.changes.count { it.pressed } >= 2) break
                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                        if (!change.pressed) {
                            if (armed) change.consume()
                            break
                        }
                        val point = adjusted(change.position)
                        // Window movement. A layout shift moves local and root by opposite amounts.
                        val distance = (point - origin).getDistance()
                        if (!armed) {
                            if (isActiveSelection) {
                                if (distance > slop) {
                                    if (!arm(origin)) break
                                } else {
                                    continue
                                }
                            } else {
                                if (distance > slop * 1.5f) break
                                held = change.position
                                heldAt = change.uptimeMillis
                                if (heldAt - down.uptimeMillis < timeout) continue
                                if (!arm(point)) break
                            }
                        }
                        change.consume()
                        last = point
                        itemSink.value(point)?.let { moveSink.value(it) }
                    }
                    if (armed) {
                        dragging = false
                        endSink.value()
                    }
                }
            } finally {
                scroller.cancel()
            }
        }
    }
}

internal fun loadedIdOrder(ids: List<Long?>): List<Long> = ids.mapNotNull { it }

/**
 * Pointer position with the node's movement since the gesture began added back.
 * A stationary finger keeps the same result when a toolbar pushes the grid down.
 */
fun pointerAdjustedForLayoutShift(local: Offset, layoutInRoot: Offset, originInRoot: Offset): Offset =
    local + (layoutInRoot - originInRoot)
