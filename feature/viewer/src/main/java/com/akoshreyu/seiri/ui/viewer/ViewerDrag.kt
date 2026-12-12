/*
 * Copyright (C) 2026 AkoShreyu
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.akoshreyu.seiri.ui.viewer

import android.view.HapticFeedbackConstants
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.input.pointer.util.addPointerInputChange
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.fastFirstOrNull
import kotlin.coroutines.cancellation.CancellationException
import kotlin.math.abs
import kotlin.math.hypot
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

internal data class DismissPose(
    val translationX: Float = 0f,
    val translationY: Float = 0f,
    val scale: Float = 1f,
    val alpha: Float = 1f,
    val chrome: Float = 1f,
    val rotationZ: Float = 0f,
    val pivotFractionX: Float = 0.5f,
    val pivotFractionY: Float = 0.5f,
    val cropWidth: Float = 0f,
    val cropHeight: Float = 0f,
)

internal val DismissPoseRest = DismissPose()

/** The finger pose. The shared exit reads it; the drag layer does not. */
internal val LocalDismissPose = compositionLocalOf { DismissPoseRest }

/** True once a committed swipe should be the shared element's layout, before and during the exit. */
internal val LocalBakeDismissPose = compositionLocalOf { false }

private const val MODE_NONE = 0
private const val MODE_DISMISS = 1
private const val MODE_INFO = 2
private const val MODE_PINCH = 3

/**
 * One-finger drag down at fit dismisses. A drag within 30° of straight up opens info.
 * Two-finger pinch-in at fit dismisses back into the grid.
 * A mouse pointer is ignored. Horizontal drags are left for the pager.
 */
@Composable
internal fun Modifier.filmstripGesture(
    enabled: Boolean,
    screenHeightPx: Float,
    openInfo: (() -> Unit)?,
    onPose: (DismissPose) -> Unit,
    onDragActive: (Boolean) -> Unit,
    onClose: (DismissPose) -> Unit,
): Modifier {
    val enabledSink = rememberUpdatedState(enabled)
    val heightSink = rememberUpdatedState(screenHeightPx)
    val view = LocalView.current
    val density = LocalDensity.current
    val distancePx = with(density) { ViewerMotion.DISMISS_DISTANCE_DP.dp.toPx() }
    val poseSink = rememberUpdatedState(onPose)
    val activeSink = rememberUpdatedState(onDragActive)
    val closeSink = rememberUpdatedState(onClose)
    val infoSink = rememberUpdatedState(openInfo)
    return pointerInput(distancePx) {
        val slop = viewConfiguration.touchSlop
        val input = this
        coroutineScope {
        val scope = this
        input.awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            if (down.type == PointerType.Mouse) return@awaitEachGesture
            if (!enabledSink.value) {
                while (true) {
                    val event = awaitPointerEvent(PointerEventPass.Initial)
                    if (event.changes.none { it.pressed }) break
                }
                return@awaitEachGesture
            }
            val origin = down.position
            val tracker = VelocityTracker()
            tracker.addPointerInputChange(down)
            var mode = MODE_NONE
            var singleFingerBlocked = false
            var dx = 0f
            var dy = 0f
            var initialPinchDistance = 0f
            var initialPinchCenter = Offset.Zero
            var initialPinchAngle = 0f
            var currentPinchScale = 1f
            var currentPinchRotation = 0f
            var pose = DismissPoseRest
            var closing = false
            try {
                while (true) {
                    val event = awaitPointerEvent(PointerEventPass.Initial)
                    val pressedList = event.changes.filter { it.pressed }
                    if (pressedList.size >= 2) {
                        if (mode == MODE_DISMISS) {
                            if (hypot(dx, dy) < slop * 3f) {
                                mode = MODE_NONE
                                pose = DismissPoseRest
                                poseSink.value(DismissPoseRest)
                                activeSink.value(false)
                            } else {
                                val start = pose
                                val h = heightSink.value
                                scope.launch {
                                    settleDismiss(start, dismissSettle(0f, 0f, h), poseSink.value)
                                    activeSink.value(false)
                                }
                                return@awaitEachGesture
                            }
                        } else if (mode == MODE_INFO && hypot(dx, dy) < slop * 3f) {
                            mode = MODE_NONE
                        }
                        if (mode == MODE_NONE || mode == MODE_PINCH) {
                            val p1 = pressedList[0].position
                            val p2 = pressedList[1].position
                            val dist = hypot(p1.x - p2.x, p1.y - p2.y)
                            val center = Offset((p1.x + p2.x) / 2f, (p1.y + p2.y) / 2f)
                            val angle = Math.toDegrees(kotlin.math.atan2((p2.y - p1.y).toDouble(), (p2.x - p1.x).toDouble())).toFloat()
                            if (mode == MODE_NONE) {
                                if (initialPinchDistance <= 0f) {
                                    initialPinchDistance = dist
                                    initialPinchCenter = center
                                    initialPinchAngle = angle
                                } else {
                                    val ratio = dist / initialPinchDistance
                                    if (ratio < 0.96f) {
                                        mode = MODE_PINCH
                                        activeSink.value(true)
                                        view.performHapticFeedback(HapticFeedbackConstants.TOGGLE_ON)
                                    } else if (ratio > 1.06f && (dist - initialPinchDistance) > slop) {
                                        while (true) {
                                            val nextEvent = awaitPointerEvent(PointerEventPass.Initial)
                                            if (nextEvent.changes.none { it.pressed }) break
                                        }
                                        return@awaitEachGesture
                                    }
                                }
                            }
                            if (mode == MODE_PINCH && initialPinchDistance > 0f) {
                                pressedList.forEach { it.consume() }
                                currentPinchScale = (dist / initialPinchDistance).coerceIn(0.5f, 1f)
                                var deltaAngle = angle - initialPinchAngle
                                while (deltaAngle > 180f) deltaAngle -= 360f
                                while (deltaAngle < -180f) deltaAngle += 360f
                                currentPinchRotation = deltaAngle

                                val screenW = view.width.toFloat().coerceAtLeast(1f)
                                val screenH = heightSink.value.coerceAtLeast(1f)
                                val pinchDx = (center.x - initialPinchCenter.x) + (1f - currentPinchScale) * (initialPinchCenter.x - screenW / 2f)
                                val pinchDy = (center.y - initialPinchCenter.y) + (1f - currentPinchScale) * (initialPinchCenter.y - screenH / 2f)
                                val chromeAlpha = ((currentPinchScale - 0.7f) / 0.3f).coerceIn(0f, 1f)
                                val bgAlpha = ((currentPinchScale - 0.6f) / 0.4f).coerceIn(0f, 1f)
                                pose = DismissPose(
                                    translationX = pinchDx,
                                    translationY = pinchDy,
                                    scale = currentPinchScale,
                                    alpha = bgAlpha,
                                    chrome = chromeAlpha,
                                    rotationZ = currentPinchRotation,
                                    pivotFractionX = 0.5f,
                                    pivotFractionY = 0.5f,
                                )
                                poseSink.value(pose)
                            }
                        }
                        continue
                    } else if (mode == MODE_PINCH) {
                        break
                    }
                    if (mode == MODE_NONE && initialPinchDistance > 0f) {
                        initialPinchDistance = 0f
                    }
                    val change = event.changes.fastFirstOrNull { it.id == down.id } ?: break
                    tracker.addPointerInputChange(change)
                    dx = change.position.x - origin.x
                    dy = change.position.y - origin.y
                    if (!change.pressed) break
                    if (mode == MODE_NONE && !singleFingerBlocked && hypot(dx, dy) >= slop) {
                        when {
                            dy > 0f && abs(dy) > abs(dx) -> {
                                view.performHapticFeedback(HapticFeedbackConstants.TOGGLE_ON)
                                activeSink.value(true)
                                mode = MODE_DISMISS
                            }
                            infoSink.value != null &&
                                openingDragAccepted(
                                    dx, dy, pastSlop = true, atFit = true, pointerCount = 1,
                                ) -> mode = MODE_INFO
                            else -> singleFingerBlocked = true
                        }
                    }
                    if (mode == MODE_NONE && singleFingerBlocked && hypot(dx, dy) >= slop * 3f) {
                        return@awaitEachGesture
                    }
                    if (mode == MODE_DISMISS || mode == MODE_INFO) change.consume()
                    if (mode == MODE_DISMISS) {
                        val travel = dismissTravel(hypot(dx, dy), distancePx)
                        val bgAlpha = (1f - travel * 1.5f).coerceIn(0f, 1f)
                        pose = DismissPose(
                            translationX = dx,
                            translationY = dy,
                            scale = dismissScale(travel),
                            alpha = bgAlpha,
                            chrome = dismissChrome(travel),
                            pivotFractionX = 0.5f,
                            pivotFractionY = 0.5f,
                        )
                        poseSink.value(pose)
                    }
                }
                when (mode) {
                    MODE_DISMISS -> {
                        val start = pose
                        val settle = dismissSettle(
                            t = dismissTravel(hypot(dx, dy), distancePx),
                            velocityYPxPerSec = tracker.calculateVelocity().y,
                            screenHeightPx = heightSink.value,
                        )
                        if (dismissKeepsDraggedPose(settle)) {
                            // Shared shrink starts here. Restoring fit first flashes the full photo,
                            // and throwing it off screen plays a second exit before that shrink.
                            closing = true
                            closeSink.value(start)
                        } else {
                            scope.launch {
                                settleDismiss(start, settle, poseSink.value)
                                activeSink.value(false)
                            }
                        }
                    }
                    MODE_PINCH -> {
                        if (currentPinchScale < 0.90f) {
                            closing = true
                            closeSink.value(pose)
                        } else {
                            val start = pose
                            scope.launch {
                                settleDismiss(
                                    start,
                                    DismissSettle(
                                        dismiss = false,
                                        easing = DismissEasing.FastOutSlowIn,
                                        translationX = 0f,
                                        translationY = 0f,
                                        scale = 1f,
                                        alpha = 1f,
                                        chrome = 1f,
                                    ),
                                    poseSink.value,
                                )
                                activeSink.value(false)
                            }
                        }
                    }
                    MODE_INFO -> {
                        if (openingDragAccepted(dx, dy, pastSlop = true, atFit = true, pointerCount = 1)) {
                            infoSink.value?.invoke()
                        }
                    }
                }
            } catch (cancelled: CancellationException) {
                if ((mode == MODE_DISMISS || mode == MODE_PINCH) && !closing) {
                    poseSink.value(DismissPoseRest)
                    activeSink.value(false)
                }
                throw cancelled
            }
        }
        }
    }
}

private suspend fun settleDismiss(
    start: DismissPose,
    settle: DismissSettle,
    onPose: (DismissPose) -> Unit,
) {
    val easing = when (settle.easing) {
        DismissEasing.LinearOutSlowIn -> LinearOutSlowInEasing::transform
        DismissEasing.FastOutSlowIn -> FastOutSlowInEasing::transform
    }
    animate(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = tween(durationMillis = ViewerMotion.DISMISS_SETTLE_MS, easing = LinearEasing),
    ) { progress, _ ->
        onPose(
            DismissPose(
                translationX = dismissSpatial(progress, start.translationX, settle.translationX, easing),
                translationY = dismissSpatial(progress, start.translationY, settle.translationY, easing),
                scale = dismissSpatial(progress, start.scale, settle.scale, easing),
                alpha = dismissLinear(progress, start.alpha, settle.alpha),
                chrome = dismissLinear(progress, start.chrome, settle.chrome),
                rotationZ = dismissLinear(progress, start.rotationZ, 0f),
                pivotFractionX = start.pivotFractionX,
                pivotFractionY = start.pivotFractionY,
                cropWidth = start.cropWidth,
                cropHeight = start.cropHeight,
            ),
        )
    }
}

@Composable
internal fun Modifier.trackPointerCount(onCount: (Int) -> Unit): Modifier {
    val sink = rememberUpdatedState(onCount)
    return pointerInput(Unit) {
        awaitPointerEventScope {
            var last = -1
            while (true) {
                val event = awaitPointerEvent(PointerEventPass.Initial)
                val count = event.changes.count { it.pressed }
                if (count != last) {
                    last = count
                    sink.value(count)
                }
            }
        }
    }
}
