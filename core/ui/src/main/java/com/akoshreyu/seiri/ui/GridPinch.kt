/*
 * Copyright (C) 2026 AkoShreyu
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.akoshreyu.seiri.ui

import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import com.akoshreyu.seiri.data.UserPreferences
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class GridPinchFrame(
    val active: Boolean = false,
    val scale: Float = 1f,
    val progress: Float = 0f,
    val towardLarger: Boolean = true,
    val centroid: Offset = Offset.Zero,
    val rubber: Float = 1f,
)

/**
 * Two-finger pinch between Month, Day, and Comfortable.
 * One finger is left for scrolling. Past either end the grid rubber-bands.
 */
@Composable
fun Modifier.gridLevelPinch(
    enabled: Boolean,
    canGoLarger: Boolean,
    canGoSmaller: Boolean,
    onFrame: (GridPinchFrame) -> Unit,
    onCommit: (towardLarger: Boolean) -> Unit,
): Modifier {
    val frameSink = rememberUpdatedState(onFrame)
    val commitSink = rememberUpdatedState(onCommit)
    val largerSink = rememberUpdatedState(canGoLarger)
    val smallerSink = rememberUpdatedState(canGoSmaller)
    if (!enabled) return this
    return pointerInput(Unit) {
        coroutineScope {
            val scope = this
            val input = this@pointerInput
            input.awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                var pinching = false
                var startSpan = 0f
                var lastSpan = 0f
                var scale = 1f
                var centroid = down.position
                var rubber = 1f
                var rubberArmed = false
                var rubberReturning = false
                var rubberJob: kotlinx.coroutines.Job? = null
                fun publish(active: Boolean) {
                    val larger = scale >= 1f
                    val allowed = if (larger) largerSink.value else smallerSink.value
                    val progress = if (allowed && pinching) gridPinchProgress(scale, larger) else 0f
                    frameSink.value(
                        GridPinchFrame(
                            active = active,
                            scale = scale,
                            progress = progress,
                            towardLarger = larger,
                            centroid = centroid,
                            rubber = if (allowed) 1f else rubber,
                        ),
                    )
                }
                while (true) {
                    val event = awaitPointerEvent(PointerEventPass.Initial)
                    val pressed = event.changes.filter { it.pressed }
                    if (pressed.size < 2) break
                    val points = pressed.map { it.position.x to it.position.y }
                    val span = pointerSpan(points)
                    centroid = Offset(
                        pressed.sumOf { it.position.x.toDouble() }.toFloat() / pressed.size,
                        pressed.sumOf { it.position.y.toDouble() }.toFloat() / pressed.size,
                    )
                    if (!pinching) {
                        if (startSpan == 0f) startSpan = span
                        val slop = viewConfiguration.touchSlop
                        if (span >= slop && kotlin.math.abs(span - startSpan) >= slop) {
                            pinching = true
                            lastSpan = span
                            scale = 1f
                        }
                    } else if (lastSpan > 0f && span > 0f) {
                        scale *= span / lastSpan
                        lastSpan = span
                    }
                    if (pinching) {
                        val larger = scale >= 1f
                        val allowed = if (larger) largerSink.value else smallerSink.value
                        if (!allowed && !rubberReturning) {
                            rubber = gridRubberBand(scale)
                            if (rubber < 1f && !rubberArmed) {
                                rubberArmed = true
                                rubberJob = scope.launch {
                                    delay(GridZoomMotion.RUBBER_HOLD_MS.toLong())
                                    rubberReturning = true
                                    val from = rubber
                                    animate(
                                        initialValue = from,
                                        targetValue = 1f,
                                        animationSpec = tween(
                                            durationMillis = GridZoomMotion.RUBBER_RETURN_MS,
                                            easing = LinearOutSlowInEasing,
                                        ),
                                    ) { value, _ ->
                                        rubber = value
                                        publish(active = true)
                                    }
                                }
                            }
                        }
                        event.changes.forEach { change ->
                            if (change.pressed) change.consume()
                        }
                        publish(active = true)
                    }
                }
                if (!pinching) return@awaitEachGesture
                rubberJob?.cancel()
                val larger = scale >= 1f
                val allowed = if (larger) largerSink.value else smallerSink.value
                val progress = if (allowed) gridPinchProgress(scale, larger) else 0f
                val commit = allowed && gridPinchCommits(progress)
                val target = if (commit) 1f else 0f
                scope.launch {
                    if (progress != target) {
                        animate(
                            initialValue = progress,
                            targetValue = target,
                            animationSpec = tween(
                                durationMillis = GridZoomMotion.SNAP_MS,
                                easing = LinearOutSlowInEasing,
                            ),
                        ) { value, _ ->
                            frameSink.value(
                                GridPinchFrame(
                                    active = true,
                                    scale = scale,
                                    progress = value,
                                    towardLarger = larger,
                                    centroid = centroid,
                                    rubber = 1f,
                                ),
                            )
                        }
                    }
                    if (commit) commitSink.value(larger)
                    if (rubber < 1f) {
                        animate(
                            initialValue = rubber,
                            targetValue = 1f,
                            animationSpec = tween(
                                durationMillis = GridZoomMotion.RUBBER_RETURN_MS,
                                easing = LinearOutSlowInEasing,
                            ),
                        ) { value, _ ->
                            frameSink.value(GridPinchFrame(rubber = value, centroid = centroid))
                        }
                    }
                    frameSink.value(GridPinchFrame())
                }
            }
        }
    }
}

@Composable
fun rememberSquareColumns(level: GridZoomLevel): Int {
    val config = LocalConfiguration.current
    val density = LocalDensity.current
    val widthPx = with(density) { config.screenWidthDp.dp.roundToPx() }
    val heightPx = with(density) { config.screenHeightDp.dp.roundToPx() }
    return squareColumnCount(level, config.smallestScreenWidthDp, widthPx, heightPx)
}

val GridZoomLevelSaver = Saver<MutableState<GridZoomLevel>, String>(
    save = { it.value.name },
    restore = { mutableStateOf(runCatching { GridZoomLevel.valueOf(it) }.getOrDefault(GridZoomLevel.Day)) },
)

/** Loads the library zoom level from the saved cell size and writes later edits. */
@Composable
fun rememberGridZoomLevel(
    preferences: UserPreferences,
    initialCellDp: Int? = null,
): MutableState<GridZoomLevel> {
    val level = rememberSaveable(saver = GridZoomLevelSaver) {
        mutableStateOf(initialCellDp?.let { gridLevelFromCellDp(it) } ?: GridZoomLevel.Day)
    }
    var lastObservedPref by rememberSaveable { mutableStateOf<Int?>(null) }
    LaunchedEffect(preferences, initialCellDp) {
        val dp = initialCellDp ?: preferences.gridCellDp.first()
        if (lastObservedPref != dp) {
            lastObservedPref = dp
            level.value = gridLevelFromCellDp(dp)
        }
        snapshotFlow { level.value }
            .distinctUntilChanged()
            .drop(1)
            .collect { value ->
                val targetDp = cellDpForGridLevel(value)
                lastObservedPref = targetDp
                withContext(NonCancellable) { preferences.setGridCellDp(targetDp) }
            }
    }
    return level
}
