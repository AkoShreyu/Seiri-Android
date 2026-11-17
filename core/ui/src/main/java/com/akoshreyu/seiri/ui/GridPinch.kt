/*
 * Copyright (C) 2026 AkoShreyu
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.akoshreyu.seiri.ui

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableIntState
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import com.akoshreyu.seiri.data.UserPreferences
import kotlin.math.roundToInt
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext

/** Zoom above 1 enlarges the cell. The result stays inside [min, max]. */
fun cellDpAfterPinch(
    current: Int,
    zoom: Float,
    min: Int = UserPreferences.GRID_CELL_MIN_DP,
    max: Int = UserPreferences.GRID_CELL_MAX_DP,
): Int = (current * zoom).roundToInt().coerceIn(min, max)

/**
 * Two pointers resize the grid and are consumed so the lazy grid does not scroll.
 * One pointer is left for the grid's own scroll.
 */
@Composable
fun Modifier.gridCellPinch(onZoom: (Float) -> Unit): Modifier {
    val latest = rememberUpdatedState(onZoom)
    return pointerInput(Unit) {
        awaitEachGesture {
            awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            var active = true
            while (active) {
                val event = awaitPointerEvent(pass = PointerEventPass.Initial)
                if (event.changes.count { it.pressed } >= 2) {
                    val zoom = event.calculateZoom()
                    if (zoom.isFinite() && zoom != 1f) latest.value(zoom)
                    event.changes.forEach { change ->
                        if (change.pressed) change.consume()
                    }
                }
                active = event.changes.any { it.pressed }
            }
        }
    }
}

/** Loads [UserPreferences.gridCellDp] and writes later edits. The first value is the stored size. */
@Composable
fun rememberGridCellDp(preferences: UserPreferences): MutableIntState {
    val cellDp = remember { mutableIntStateOf(UserPreferences.GRID_CELL_DEFAULT_DP) }
    LaunchedEffect(preferences) {
        cellDp.intValue = preferences.gridCellDp.first()
        snapshotFlow { cellDp.intValue }
            .distinctUntilChanged()
            .drop(1)
            .collect { value ->
                withContext(NonCancellable) { preferences.setGridCellDp(value) }
            }
    }
    return cellDp
}
