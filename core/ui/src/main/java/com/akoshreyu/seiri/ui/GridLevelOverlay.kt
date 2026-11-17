/*
 * Copyright (C) 2026 AkoShreyu
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.akoshreyu.seiri.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.akoshreyu.seiri.ui.justified.ComfortableRows
import com.akoshreyu.seiri.ui.justified.packJustifiedRows
import kotlin.math.roundToInt

/**
 * Cells lerp from the current level's rects to the neighbour's.
 * The cell under [frame]'s centroid stays put.
 */
@Composable
fun GridLevelOverlay(
    frame: GridPinchFrame,
    level: GridZoomLevel,
    smallestWidthDp: Int,
    widthPx: Int,
    heightPx: Int,
    viewportWidthPx: Float,
    viewportHeightPx: Float,
    scrollY: Float,
    count: Int,
    aspects: List<Float>,
    daySpans: List<SectionSpan>,
    monthSpans: List<SectionSpan>,
    headerPx: Float,
    cell: @Composable (index: Int) -> Unit,
) {
    if (frame.progress <= 0f || count <= 0 || viewportWidthPx <= 0f) return
    val destLevel = gridLevelNeighbour(level, frame.towardLarger) ?: return
    val density = LocalDensity.current
    val gapPx = with(density) { GridZoomMotion.GUTTER_DP.dp.toPx() }
    val comfortableGapPx = with(density) { GridZoomMotion.COMFORTABLE_GUTTER_DP.dp.toPx() }
    val targetPx = with(density) { ComfortableRows.TARGET_ROW_HEIGHT_DP.dp.roundToPx() }
    val minPx = with(density) { ComfortableRows.MIN_ROW_HEIGHT_DP.dp.roundToPx() }
    val maxPx = with(density) { ComfortableRows.MAX_ROW_HEIGHT_DP.dp.roundToPx() }
    val slopPx = with(density) { ComfortableRows.MIN_HORIZONTAL_GAP_DP.dp.roundToPx() }
    val safeAspects = remember(aspects, count) {
        List(count) { index ->
            val raw = aspects.getOrElse(index) { 1f }
            if (raw.isFinite() && raw > 0f) raw else 1f
        }
    }
    fun rects(zoom: GridZoomLevel): List<GridRect> {
        val spans = if (zoom == GridZoomLevel.Month) monthSpans else daySpans
        val covered = spans.sumOf { (it.endExclusive - it.start).coerceAtLeast(0) }
        val width = viewportWidthPx.toInt().coerceAtLeast(1)
        if (covered == count && spans.isNotEmpty() && headerPx > 0f) {
            if (zoom == GridZoomLevel.Comfortable) {
                return layoutComfortableSections(
                    spans,
                    safeAspects,
                    width,
                    comfortableGapPx.roundToInt(),
                    headerPx,
                    targetPx,
                    minPx,
                    maxPx,
                    slopPx,
                ).cellRects
            }
            val columns = squareColumnCount(zoom, smallestWidthDp, widthPx, heightPx)
            val cellPx = squareCellSize(viewportWidthPx, columns, gapPx)
            return layoutSquareSections(spans, columns, cellPx, gapPx, headerPx).cellRects
        }
        if (zoom == GridZoomLevel.Comfortable) {
            val layout = packJustifiedRows(
                safeAspects,
                width,
                comfortableGapPx.roundToInt(),
                targetPx,
                minPx,
                maxPx,
                slopPx,
            )
            return layout.placements.map { GridRect(it.x.toFloat(), it.y.toFloat(), it.width.toFloat(), it.height.toFloat()) }
        }
        val columns = squareColumnCount(zoom, smallestWidthDp, widthPx, heightPx)
        val cellPx = squareCellSize(viewportWidthPx, columns, gapPx)
        return List(count) { squareCellRect(it, columns, cellPx, gapPx) }
    }
    val source = rects(level)
    val dest = rects(destLevel)
    if (source.isEmpty() || dest.size != source.size) return
    val contentX = frame.centroid.x
    val contentY = frame.centroid.y + scrollY
    val anchor = source.indices.firstOrNull { source[it].contains(contentX, contentY) } ?: 0
    val start = (anchor - 48).coerceAtLeast(0)
    val end = (anchor + 48).coerceAtMost(count - 1)
    Box(Modifier.fillMaxSize()) {
        for (index in start..end) {
            val shown = anchoredCellRect(
                source = source[index],
                dest = dest[index],
                anchorSource = source[anchor],
                anchorDest = dest[anchor],
                progress = frame.progress,
                scrollY = scrollY,
            )
            if (shown.bottom < 0f || shown.top > viewportHeightPx) continue
            Box(
                Modifier
                    .offset { IntOffset(shown.left.roundToInt(), shown.top.roundToInt()) }
                    .size(with(density) { shown.width.toDp() }, with(density) { shown.height.toDp() }),
            ) {
                cell(index)
            }
        }
    }
}
