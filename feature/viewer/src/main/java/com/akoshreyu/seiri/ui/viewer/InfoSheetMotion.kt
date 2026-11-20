/*
 * Copyright (C) 2026 AkoShreyu
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.akoshreyu.seiri.ui.viewer

import android.view.WindowManager
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.AnchoredDraggableState
import androidx.compose.foundation.gestures.DraggableAnchors
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.ScrollScope
import androidx.compose.foundation.gestures.TargetedFlingBehavior
import androidx.compose.foundation.gestures.animateTo
import androidx.compose.foundation.gestures.anchoredDraggable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

private enum class InfoSheetAnchor { Expanded, Hidden }

private val SheetEasing = CubicBezierEasing(0f, 0f, 0.2f, 1f)

private fun sheetTween(): AnimationSpec<Float> =
    tween(durationMillis = ViewerMotion.SHEET_SETTLE_MS, easing = SheetEasing)

/**
 * Info sheet motion: 225 ms linear-out-slow-in, halfway under 10 px/s, otherwise the sign of Y.
 * The sheet leaves a 16:9 band (portrait) or the top third (landscape), plus the status bar.
 * A 132 dp shadow sits above the sheet. The photo itself is not scaled.
 */
@Composable
internal fun InfoSheetHost(
    onDismiss: () -> Unit,
    content: @Composable (scrollState: ScrollState) -> Unit,
) {
    val density = LocalDensity.current
    val statusTop = WindowInsets.statusBars.getTop(density)
    val scope = rememberCoroutineScope()
    val scrollState = rememberScrollState()
    val sheetState = remember { AnchoredDraggableState(initialValue = InfoSheetAnchor.Hidden) }
    var sheetPx by remember { mutableIntStateOf(0) }
    var leftHidden by remember { mutableStateOf(false) }
    var closeSent by remember { mutableStateOf(false) }
    val fling = remember(sheetState) { InfoSheetFling(sheetState) }
    val spec = remember { sheetTween() }
    LaunchedEffect(sheetPx) {
        if (sheetPx <= 0) return@LaunchedEffect
        sheetState.updateAnchors(
            DraggableAnchors {
                InfoSheetAnchor.Expanded at 0f
                InfoSheetAnchor.Hidden at sheetPx.toFloat()
            },
            newTarget = if (leftHidden) sheetState.currentValue else InfoSheetAnchor.Hidden,
        )
        if (!leftHidden) {
            sheetState.animateTo(InfoSheetAnchor.Expanded, spec)
        }
    }
    LaunchedEffect(sheetState) {
        snapshotFlow {
            sheetState.isAnimationRunning to sheetState.offset
        }.collect { (running, offset) ->
            if (offset.isNaN() || sheetPx <= 0) return@collect
            if (offset < sheetPx - 1f) leftHidden = true
            if (!closeSent && leftHidden && !running && offset >= sheetPx - 1f) {
                closeSent = true
                onDismiss()
            }
        }
    }
    val connection = remember(sheetState, scrollState) {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (source != NestedScrollSource.UserInput) return Offset.Zero
                val offset = sheetState.offset
                if (offset.isNaN()) return Offset.Zero
                val pullingDown = available.y > 0f && scrollState.value == 0
                val restoring = available.y < 0f && offset > 0.5f
                if (!pullingDown && !restoring) return Offset.Zero
                return Offset(0f, sheetState.dispatchRawDelta(available.y))
            }

            override suspend fun onPreFling(available: Velocity): Velocity {
                val offset = sheetState.offset
                if (offset.isNaN()) return Velocity.Zero
                val dragged = offset > 0.5f
                val pull = scrollState.value == 0 && available.y > 0f
                if (!dragged && !pull) return Velocity.Zero
                settleSheet(sheetState, available.y, spec)
                return available
            }
        }
    }
    fun close() {
        if (closeSent) return
        scope.launch {
            try {
                sheetState.animateTo(InfoSheetAnchor.Hidden, spec)
            } finally {
                if (!closeSent) {
                    closeSent = true
                    onDismiss()
                }
            }
        }
    }
    Dialog(
        onDismissRequest = { close() },
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
        ),
    ) {
        val view = LocalView.current
        SideEffect {
            val window = view.findDialogWindow() ?: return@SideEffect
            window.clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
            window.setDimAmount(0f)
        }
        Box(
            Modifier
                .fillMaxSize()
                .onSizeChanged { size ->
                    val portrait = size.height >= size.width
                    val strip = photoStripHeightPx(size.width, size.height, statusTop, portrait)
                    val next = (size.height - strip).coerceAtLeast(0)
                    if (next != sheetPx) sheetPx = next
                },
        ) {
            Box(
                Modifier
                    .fillMaxSize()
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = { close() },
                    ),
            )
            Box(
                Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .height(with(density) { sheetPx.toDp() })
                    .offset {
                        val y = sheetState.offset
                        IntOffset(0, if (y.isNaN()) sheetPx else y.roundToInt())
                    }
                    .imePadding()
                    .nestedScroll(connection)
                    .anchoredDraggable(
                        state = sheetState,
                        orientation = Orientation.Vertical,
                        flingBehavior = fling,
                    ),
            ) {
                Box(
                    Modifier
                        .align(Alignment.TopCenter)
                        .fillMaxWidth()
                        .height(ViewerMotion.SHEET_SHADOW_DP.dp)
                        .offset(y = -ViewerMotion.SHEET_SHADOW_DP.dp)
                        .background(
                            Brush.verticalGradient(
                                listOf(Color.Transparent, Color(0x0D000000)),
                            ),
                        ),
                )
                Surface(Modifier.fillMaxSize()) {
                    Column(Modifier.fillMaxSize()) {
                        Box(
                            Modifier
                                .fillMaxWidth()
                                .height(ViewerMotion.SHEET_HEADER_DP.dp)
                                .padding(horizontal = ViewerMotion.SHEET_HEADER_PADDING_DP.dp),
                        )
                        Box(Modifier.weight(1f).fillMaxWidth()) {
                            content(scrollState)
                        }
                    }
                }
            }
        }
    }
}

private suspend fun settleSheet(
    state: AnchoredDraggableState<InfoSheetAnchor>,
    velocityY: Float,
    spec: AnimationSpec<Float>,
) {
    val expanded = state.anchors.positionOf(InfoSheetAnchor.Expanded)
    val hidden = state.anchors.positionOf(InfoSheetAnchor.Hidden)
    val offset = state.offset
    if (expanded.isNaN() || hidden.isNaN() || offset.isNaN()) return
    val target = when (sheetSettle(sheetSlideOffset(offset, expanded, hidden), velocityY)) {
        SheetTarget.Expand -> InfoSheetAnchor.Expanded
        SheetTarget.Collapse -> InfoSheetAnchor.Hidden
    }
    state.animateTo(target, spec)
}

private class InfoSheetFling(
    private val state: AnchoredDraggableState<InfoSheetAnchor>,
) : TargetedFlingBehavior {
    override suspend fun ScrollScope.performFling(
        initialVelocity: Float,
        onRemainingDistanceUpdated: (Float) -> Unit,
    ): Float {
        val expanded = state.anchors.positionOf(InfoSheetAnchor.Expanded)
        val hidden = state.anchors.positionOf(InfoSheetAnchor.Hidden)
        val current = state.offset
        if (expanded.isNaN() || hidden.isNaN() || current.isNaN()) return initialVelocity
        val targetAnchor = when (sheetSettle(sheetSlideOffset(current, expanded, hidden), initialVelocity)) {
            SheetTarget.Expand -> InfoSheetAnchor.Expanded
            SheetTarget.Collapse -> InfoSheetAnchor.Hidden
        }
        val target = state.anchors.positionOf(targetAnchor)
        var latest = current
        val scope = this
        animate(initialValue = current, targetValue = target, animationSpec = sheetTween()) { value, _ ->
            scope.scrollBy(value - latest)
            latest = value
            onRemainingDistanceUpdated(target - value)
        }
        return 0f
    }
}
