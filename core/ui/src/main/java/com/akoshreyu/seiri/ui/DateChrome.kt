/*
 * Copyright (C) 2026 AkoShreyu
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.akoshreyu.seiri.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.UnfoldMore
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import kotlin.math.abs
import kotlin.math.roundToInt

fun sectionTitleLabel(title: SectionTitle, today: String, yesterday: String): String = when (title) {
    SectionTitle.Today -> today
    SectionTitle.Yesterday -> yesterday
    is SectionTitle.Day -> DateTimeFormatter.ofLocalizedDate(java.time.format.FormatStyle.MEDIUM)
        .format(LocalDate.of(title.year, title.month, title.day))
    is SectionTitle.Month -> DateTimeFormatter.ofPattern("MMMM yyyy")
        .format(LocalDate.of(title.year, title.month, 1))
}

@Composable
fun sectionTitleText(title: SectionTitle): String = sectionTitleLabel(
    title,
    stringResource(R.string.date_today),
    stringResource(R.string.date_yesterday),
)

@Composable
fun dateHeaderColor(): Color =
    if (androidx.compose.foundation.isSystemInDarkTheme()) {
        MaterialTheme.colorScheme.onSurfaceVariant
    } else {
        Color(GridHeaderMotion.LIGHT_TITLE)
    }

/** In-flow 48 dp date header. The checkbox scales in while selection is on. */
@Composable
fun DateSectionHeader(
    title: String,
    selectionActive: Boolean,
    checked: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scale by animateFloatAsState(
        targetValue = if (selectionActive) 1f else 0f,
        animationSpec = tween(GridHeaderMotion.CHECK_MS, easing = FastOutSlowInEasing),
        label = "header-check-scale",
    )
    val alpha by animateFloatAsState(
        targetValue = if (selectionActive) 1f else 0f,
        animationSpec = if (selectionActive) {
            tween(
                durationMillis = GridHeaderMotion.CHECK_ALPHA_IN_MS,
                delayMillis = GridHeaderMotion.CHECK_ALPHA_IN_DELAY_MS,
                easing = LinearEasing,
            )
        } else {
            tween(GridHeaderMotion.CHECK_ALPHA_OUT_MS, easing = LinearEasing)
        },
        label = "header-check-alpha",
    )
    val description = stringResource(R.string.cd_select_date)
    val showCheck = selectionActive || scale > 0.01f || alpha > 0.01f
    Row(
        modifier
            .fillMaxWidth()
            .height(GridHeaderMotion.HEIGHT_DP.dp)
            .clickable(onClick = onClick)
            .semantics { contentDescription = description },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = title,
            modifier = Modifier
                .weight(1f)
                .padding(start = GridHeaderMotion.START_PADDING_DP.dp),
            color = dateHeaderColor(),
            fontSize = GridHeaderMotion.TITLE_SP.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (showCheck) {
            Box(
                Modifier
                    .padding(end = 5.dp)
                    .size(48.dp)
                    .graphicsLayer {
                        scaleX = scale
                        scaleY = scale
                        this.alpha = alpha
                    },
                contentAlignment = Alignment.Center,
            ) {
                if (checked) {
                    Box(Modifier.size(24.dp).background(dateHeaderColor(), CircleShape))
                    Icon(
                        Icons.Filled.Check,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.surface,
                        modifier = Modifier.size(16.dp),
                    )
                } else {
                    Box(
                        Modifier
                            .size(24.dp)
                            .border(1.5.dp, dateHeaderColor(), CircleShape),
                    )
                }
            }
        }
    }
}

/** Floating date pill. No location line: Seiri items do not carry a place name. */
@Composable
fun DatePill(
    title: String,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier.heightIn(min = GridHeaderMotion.PILL_MIN_DP.dp),
        shape = RoundedCornerShape(percent = 50),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        shadowElevation = 3.dp,
    ) {
        Box(
            Modifier.padding(
                horizontal = GridHeaderMotion.PILL_PADDING_H_DP.dp,
                vertical = GridHeaderMotion.PILL_PADDING_V_DP.dp,
            ),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = title,
                color = dateHeaderColor(),
                fontSize = GridHeaderMotion.TITLE_SP.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
            )
        }
    }
}

/**
 * End-edge date scrubber. Hidden until [visible]. The bubble shows only while [dragging].
 * Presses outside the thumb are left for the grid.
 */
@Composable
fun DateScrubber(
    visible: Boolean,
    dragging: Boolean,
    fraction: () -> Float,
    bubble: String?,
    onDragStart: (Float) -> Unit,
    onDrag: (Float) -> Unit,
    onDragEnd: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val density = LocalDensity.current
    val haptic = LocalHapticFeedback.current
    val visibleState = rememberUpdatedState(visible)
    val startState = rememberUpdatedState(onDragStart)
    val dragState = rememberUpdatedState(onDrag)
    val endState = rememberUpdatedState(onDragEnd)
    var trackHeight by remember { mutableFloatStateOf(0f) }
    var bubbleHeightPx by remember { mutableIntStateOf(0) }
    var frozenThumbTop by remember { mutableStateOf<Float?>(null) }
    val thumbHeightDp = 52.dp
    val restingWidthDp = 36.dp
    val activeWidthDp = 42.dp
    val thumbHeight = with(density) { thumbHeightDp.toPx() }
    val activeWidth = with(density) { activeWidthDp.toPx() }
    val inset = with(density) { GridHeaderMotion.SCRUBBER_BOTTOM_INSET_DP.dp.toPx() }
    val inboard = with(density) { GridHeaderMotion.SCRUBBER_BUBBLE_INBOARD_DP.dp.toPx() }
    val edgePadPx = with(density) { 8.dp.toPx() }
    val slide by animateDpAsState(
        targetValue = if (visible || frozenThumbTop != null) 0.dp else activeWidthDp,
        animationSpec = spring(dampingRatio = 0.85f, stiffness = 420f),
        label = "scrubber-slide",
    )
    val thumbWidthDp by animateDpAsState(
        targetValue = if (dragging) activeWidthDp else restingWidthDp,
        animationSpec = spring(dampingRatio = 0.8f, stiffness = 460f),
        label = "scrubber-width",
    )
    val thumbBg by animateColorAsState(
        targetValue = if (dragging) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            MaterialTheme.colorScheme.secondaryContainer
        },
        animationSpec = tween(150),
        label = "scrubber-bg",
    )
    val thumbFg by animateColorAsState(
        targetValue = if (dragging) {
            MaterialTheme.colorScheme.onPrimaryContainer
        } else {
            MaterialTheme.colorScheme.onSecondaryContainer
        },
        animationSpec = tween(150),
        label = "scrubber-fg",
    )
    val trackAlpha by animateFloatAsState(
        targetValue = if (dragging) 0.35f else 0f,
        animationSpec = tween(150),
        label = "scrubber-track",
    )
    val bubbleAlpha by animateFloatAsState(
        targetValue = if (dragging && !bubble.isNullOrEmpty()) 1f else 0f,
        animationSpec = tween(
            durationMillis = if (dragging) {
                GridHeaderMotion.SCRUBBER_BUBBLE_IN_MS
            } else {
                GridHeaderMotion.SCRUBBER_BUBBLE_OUT_MS
            },
            easing = FastOutSlowInEasing,
        ),
        label = "scrubber-bubble",
    )
    Box(
        modifier
            .fillMaxSize()
            .onSizeChanged { trackHeight = it.height.toFloat() },
    ) {
        if (trackAlpha > 0.01f) {
            Box(
                Modifier
                    .align(Alignment.CenterEnd)
                    .padding(end = 3.dp, top = 8.dp, bottom = GridHeaderMotion.SCRUBBER_BOTTOM_INSET_DP.dp)
                    .fillMaxHeight()
                    .width(2.dp)
                    .graphicsLayer { alpha = trackAlpha }
                    .background(MaterialTheme.colorScheme.outlineVariant, CircleShape),
            )
        }
        if (bubbleAlpha > 0.01f && !bubble.isNullOrEmpty()) {
            Surface(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .onSizeChanged { bubbleHeightPx = it.height }
                    .offset {
                        val travel = scrubberTravelPx(trackHeight, thumbHeight, inset)
                        val thumbTop = fraction().coerceIn(0f, 1f) * travel
                        val maxY = (trackHeight - bubbleHeightPx - edgePadPx).coerceAtLeast(edgePadPx)
                        val centeredY = (thumbTop + thumbHeight / 2f - bubbleHeightPx / 2f)
                            .coerceIn(edgePadPx, maxY)
                        IntOffset(
                            x = -(activeWidth + inboard).roundToInt(),
                            y = centeredY.roundToInt(),
                        )
                    }
                    .graphicsLayer { alpha = bubbleAlpha },
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                shadowElevation = 4.dp,
                tonalElevation = 2.dp,
            ) {
                Text(
                    text = bubble,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    style = TextStyle(
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium,
                        fontFeatureSettings = "tnum",
                        color = MaterialTheme.colorScheme.onSurface,
                    ),
                )
            }
        }
        val trackState = rememberUpdatedState(trackHeight)
        val freezeState = rememberUpdatedState<(Float?) -> Unit> { frozenThumbTop = it }
        val fractionState = rememberUpdatedState(fraction)
        val thumbShape = RoundedCornerShape(topStart = 20.dp, bottomStart = 20.dp)
        Box(
            Modifier
                .align(Alignment.CenterEnd)
                .fillMaxHeight()
                .width(activeWidthDp),
        ) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .offset {
                        val travel = scrubberTravelPx(trackHeight, thumbHeight, inset)
                        val thumbTop = fraction().coerceIn(0f, 1f) * travel
                        IntOffset(slide.roundToPx(), thumbTop.roundToInt())
                    }
                    .size(thumbWidthDp, thumbHeightDp)
                    .shadow(if (dragging) 6.dp else 3.dp, thumbShape, clip = false)
                    .clip(thumbShape)
                    .background(thumbBg),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Filled.UnfoldMore,
                    contentDescription = null,
                    tint = thumbFg,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
        if (visible || frozenThumbTop != null) {
            Box(
                Modifier
                    .align(Alignment.TopEnd)
                    .offset {
                        val travel = scrubberTravelPx(trackHeight, thumbHeight, inset)
                        val thumbTop = fraction().coerceIn(0f, 1f) * travel
                        val hitTop = frozenThumbTop ?: thumbTop
                        IntOffset(slide.roundToPx(), hitTop.roundToInt())
                    }
                    .size(activeWidthDp, thumbHeightDp)
                    .pointerInput(Unit) {
                        val slop = GridHeaderMotion.SCRUBBER_SLOP_DP.dp.toPx()
                        val thumb = thumbHeightDp.toPx()
                        val insetPx = GridHeaderMotion.SCRUBBER_BOTTOM_INSET_DP.dp.toPx()
                        awaitEachGesture {
                            val first = awaitPointerEvent(PointerEventPass.Initial)
                            val down = first.changes.firstOrNull { it.pressed && !it.previousPressed }
                                ?: return@awaitEachGesture
                            if (!visibleState.value) return@awaitEachGesture
                            down.consume()
                            val travelPx = scrubberTravelPx(trackState.value, thumb, insetPx)
                            val currentTop = fractionState.value().coerceIn(0f, 1f) * travelPx
                            val anchorTop = frozenThumbTop ?: currentTop
                            // Keep this box put so local y stays in the track space captured at down.
                            freezeState.value(anchorTop)
                            var armed = false
                            val originY = down.position.y
                            try {
                                while (true) {
                                    val event = awaitPointerEvent(PointerEventPass.Initial)
                                    val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                    if (!change.pressed) {
                                        if (armed) endState.value()
                                        break
                                    }
                                    val deltaY = change.position.y - originY
                                    val targetFraction = ((anchorTop + deltaY) / travelPx).coerceIn(0f, 1f)
                                    if (!armed) {
                                        if (scrubberIgnoresMove(abs(deltaY), slop)) continue
                                        armed = true
                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                        startState.value(targetFraction)
                                    }
                                    change.consume()
                                    dragState.value(targetFraction)
                                }
                            } finally {
                                freezeState.value(null)
                            }
                        }
                    },
            )
        }
    }
}

@Composable
fun DateScrubber(
    visible: Boolean,
    dragging: Boolean,
    fraction: Float,
    bubble: String?,
    onDragStart: (Float) -> Unit,
    onDrag: (Float) -> Unit,
    onDragEnd: () -> Unit,
    modifier: Modifier = Modifier,
) {
    DateScrubber(
        visible = visible,
        dragging = dragging,
        fraction = { fraction },
        bubble = bubble,
        onDragStart = onDragStart,
        onDrag = onDrag,
        onDragEnd = onDragEnd,
        modifier = modifier,
    )
}
