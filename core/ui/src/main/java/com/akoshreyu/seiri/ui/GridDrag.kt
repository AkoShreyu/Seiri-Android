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
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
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
): Modifier {
    val view = LocalView.current
    val itemSink = rememberUpdatedState(itemAt)
    val heightSink = rememberUpdatedState(viewportHeightPx)
    val scrollSink = rememberUpdatedState(scrollBy)
    val pressSink = rememberUpdatedState(onLongPress)
    val moveSink = rememberUpdatedState(onMove)
    val endSink = rememberUpdatedState(onEnd)
    return pointerInput(Unit) {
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
                    while (true) {
                        // A finger held still sends no events, so the long-press fires on timeout.
                        val event = if (armed) {
                            awaitPointerEvent(PointerEventPass.Initial)
                        } else {
                            val left = (down.uptimeMillis + timeout - heldAt).coerceAtLeast(0L)
                            withTimeoutOrNull(left) { awaitPointerEvent(PointerEventPass.Initial) }
                        }
                        if (event == null) {
                            if (!arm(held)) break
                            continue
                        }
                        if (event.changes.count { it.pressed } >= 2) break
                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                        if (!change.pressed) {
                            if (armed) change.consume()
                            break
                        }
                        val distance = (change.position - origin).getDistance()
                        if (!armed) {
                            if (distance > slop) break
                            held = change.position
                            heldAt = change.uptimeMillis
                            if (heldAt - down.uptimeMillis < timeout) continue
                            if (!arm(change.position)) break
                        }
                        change.consume()
                        last = change.position
                        itemSink.value(change.position)?.let { moveSink.value(it) }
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
