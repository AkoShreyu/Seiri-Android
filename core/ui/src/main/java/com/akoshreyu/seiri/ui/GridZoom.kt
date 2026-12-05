/*
 * Copyright (C) 2026 AkoShreyu
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.akoshreyu.seiri.ui

import com.akoshreyu.seiri.data.UserPreferences
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** Smaller cells to larger cells. Day is the default. */
enum class GridZoomLevel {
    Month,
    Day,
    Comfortable,
}

/**
 * Google Photos-style density modes:
 * - COMPACT_GRID: 5 columns fixed (1:1 square thumbnails, tight 2.dp spacing)
 * - COMFORTABLE_GRID: 3 columns fixed (1:1 square thumbnails, 4.dp spacing)
 * - MASONRY_GRID: 2 columns staggered (natural aspect ratios, 6.dp spacing, 12.dp rounded corners)
 * - RIVER_GRID: Justified dynamic aspect-ratio rows (fluid Google Photos style)
 */
enum class GalleryLayoutMode {
    COMPACT_GRID,
    COMFORTABLE_GRID,
    MASONRY_GRID,
    RIVER_GRID;

    val label: String
        get() = when (this) {
            COMPACT_GRID -> "5 Columns"
            COMFORTABLE_GRID -> "3 Columns"
            MASONRY_GRID -> "Masonry"
            RIVER_GRID -> "River"
        }
}

fun GridZoomLevel.toLayoutMode(zoomedInPref: String = UserPreferences.ZOOMED_IN_RIVER): GalleryLayoutMode = when (this) {
    GridZoomLevel.Month -> GalleryLayoutMode.COMPACT_GRID
    GridZoomLevel.Day -> GalleryLayoutMode.COMFORTABLE_GRID
    GridZoomLevel.Comfortable -> if (zoomedInPref == UserPreferences.ZOOMED_IN_MASONRY) GalleryLayoutMode.MASONRY_GRID else GalleryLayoutMode.RIVER_GRID
}

fun GalleryLayoutMode.toZoomLevel(): GridZoomLevel = when (this) {
    GalleryLayoutMode.COMPACT_GRID -> GridZoomLevel.Month
    GalleryLayoutMode.COMFORTABLE_GRID -> GridZoomLevel.Day
    GalleryLayoutMode.MASONRY_GRID,
    GalleryLayoutMode.RIVER_GRID -> GridZoomLevel.Comfortable
}

object GridZoomMotion {
    const val GUTTER_DP = 3
    const val COMFORTABLE_GUTTER_DP = 4
    /** Loading tile, grey300 by day and grey700 by night. */
    const val PLACEHOLDER = 0xFFDADCE0
    const val PLACEHOLDER_NIGHT = 0xFF5F6368
    const val SELECTED_INSET_DP = 12
    const val SELECTED_CORNER_DP = 16
    const val CHECK_DP = 24
    const val CHECK_INSET_DP = 4
    const val UNCHECKED_ALPHA = 0.5f
    const val SCROLL_ZONE_DP = 56
    const val SCROLL_MAX_DP_PER_SEC = 600f
    const val PINCH_OUT_SCALE = 1.8f
    const val PINCH_IN_SCALE = 0.36f
    const val PINCH_OUT_SPAN = 0.8f
    const val PINCH_IN_SPAN = 0.64f
    const val PINCH_CANCEL_AT = 0.2f
    const val SNAP_MS = 100
    const val RUBBER_FLOOR = 0.6666667f
    const val RUBBER_REST = 0.3333333f
    const val RUBBER_HOLD_MS = 600
    const val RUBBER_RETURN_MS = 200
    const val PINCH_GRAB_OPEN_SCALE = 1.10f
    const val PINCH_GRAB_RELEASE_SCALE = 1.04f
    const val PINCH_VERTICAL_GIVE_DP = 6f
    const val SW_MEDIUM_DP = 400
    const val SW_LARGE_DP = 700
}

fun dayColumnCount(smallestWidthDp: Int): Int = when {
    smallestWidthDp >= GridZoomMotion.SW_LARGE_DP -> 5
    else -> 3
}

fun monthColumnCount(smallestWidthDp: Int): Int = when {
    smallestWidthDp >= GridZoomMotion.SW_LARGE_DP -> 7
    else -> 5
}

/** Landscape count truncates. A 3-column phone at 800×360 px is 6. */
fun landscapeColumnCount(longSidePx: Int, shortSidePx: Int, portraitCount: Int): Int {
    if (portraitCount <= 0 || shortSidePx <= 0 || longSidePx <= 0) return portraitCount.coerceAtLeast(1)
    return (longSidePx.toFloat() / (shortSidePx.toFloat() / portraitCount)).toInt().coerceAtLeast(1)
}

/** Portrait uses the bucket. Landscape uses the long/short rule. Equal sides are portrait. */
fun squareColumnCount(
    level: GridZoomLevel,
    smallestWidthDp: Int,
    widthPx: Int,
    heightPx: Int,
): Int {
    val portraitCount = if (level == GridZoomLevel.Month) {
        monthColumnCount(smallestWidthDp)
    } else {
        dayColumnCount(smallestWidthDp)
    }
    if (widthPx <= 0 || heightPx <= 0 || widthPx <= heightPx) return portraitCount
    return landscapeColumnCount(max(widthPx, heightPx), min(widthPx, heightPx), portraitCount)
}

/**
 * The old cell-size preference maps onto the three levels.
 * At or under the midpoint of 72 and 100 is Month. At or over the midpoint of 100 and 220 is Comfortable.
 */
fun gridLevelFromCellDp(dp: Int): GridZoomLevel {
    val monthEdge = (UserPreferences.GRID_CELL_MIN_DP + UserPreferences.GRID_CELL_DEFAULT_DP) / 2
    val comfortableEdge = (UserPreferences.GRID_CELL_DEFAULT_DP + UserPreferences.GRID_CELL_MAX_DP) / 2
    return when {
        dp <= monthEdge -> GridZoomLevel.Month
        dp >= comfortableEdge -> GridZoomLevel.Comfortable
        else -> GridZoomLevel.Day
    }
}

fun cellDpForGridLevel(level: GridZoomLevel): Int = when (level) {
    GridZoomLevel.Month -> UserPreferences.GRID_CELL_MIN_DP
    GridZoomLevel.Day -> UserPreferences.GRID_CELL_DEFAULT_DP
    GridZoomLevel.Comfortable -> UserPreferences.GRID_CELL_MAX_DP
}

/**
 * A saved per-album column count, when set, picks the level whose portrait count is closest.
 * Fewer columns than Day is Comfortable. Null means "use the library level".
 */
fun gridLevelForAlbumColumns(columns: Int?, smallestWidthDp: Int): GridZoomLevel? {
    if (columns == null || columns <= 0) return null
    val day = dayColumnCount(smallestWidthDp)
    val month = monthColumnCount(smallestWidthDp)
    return when {
        columns < day -> GridZoomLevel.Comfortable
        abs(columns - month) < abs(columns - day) -> GridZoomLevel.Month
        columns > month -> GridZoomLevel.Month
        else -> GridZoomLevel.Day
    }
}

fun gridLevelNeighbour(level: GridZoomLevel, towardLarger: Boolean): GridZoomLevel? = when (level) {
    GridZoomLevel.Month -> if (towardLarger) GridZoomLevel.Day else null
    GridZoomLevel.Day -> if (towardLarger) GridZoomLevel.Comfortable else GridZoomLevel.Month
    GridZoomLevel.Comfortable -> if (towardLarger) null else GridZoomLevel.Day
}

/** Pinch in (scale > 1) grows cells. Pinch out (scale < 1) shrinks them. 1.8 and 0.36 are full. */
fun gridPinchProgress(scale: Float, towardLarger: Boolean): Float {
    val raw = if (towardLarger) {
        (scale - 1f) / GridZoomMotion.PINCH_OUT_SPAN
    } else {
        (1f - scale) / GridZoomMotion.PINCH_IN_SPAN
    }
    return raw.coerceIn(0f, 1f)
}

/** Progress at or under 0.2 cancels. */
fun gridPinchCommits(progress: Float): Boolean = progress > GridZoomMotion.PINCH_CANCEL_AT

/**
 * Past the last level the grid eases toward 2/3.
 * Scale above 1 is mirrored through 1 so a pinch-in past Comfortable shrinks the same way.
 */
fun gridRubberBand(gestureScale: Float): Float {
    if (!gestureScale.isFinite() || gestureScale <= 0f) return GridZoomMotion.RUBBER_FLOOR
    val scale = if (gestureScale > 1f) 2f - gestureScale else gestureScale
    if (scale >= 2f) return 1f
    val displayed = GridZoomMotion.RUBBER_FLOOR + GridZoomMotion.RUBBER_REST / (2f - scale)
    return min(1f, displayed)
}

/** 0 at the inner edge of the 56 dp zone, 1 at the screen edge. Negative speed scrolls up. */
fun edgeAutoScrollPxPerSec(
    fingerY: Float,
    viewportHeightPx: Float,
    zonePx: Float,
    maxPxPerSec: Float,
): Float {
    if (zonePx <= 0f || viewportHeightPx <= 0f) return 0f
    if (fingerY < zonePx) {
        val fraction = ((zonePx - fingerY) / zonePx).coerceIn(0f, 1f)
        return -maxPxPerSec * fraction
    }
    val bottom = viewportHeightPx - zonePx
    if (fingerY > bottom) {
        val fraction = ((fingerY - bottom) / zonePx).coerceIn(0f, 1f)
        return maxPxPerSec * fraction
    }
    return 0f
}

data class GridRect(
    val left: Float,
    val top: Float,
    val width: Float,
    val height: Float,
) {
    val right: Float get() = left + width
    val bottom: Float get() = top + height

    fun contains(x: Float, y: Float): Boolean = x >= left && x < right && y >= top && y < bottom
}

fun squareCellSize(viewportWidthPx: Float, columns: Int, gapPx: Float): Float {
    if (columns <= 0 || viewportWidthPx <= 0f) return 0f
    return (viewportWidthPx - gapPx * (columns - 1)) / columns
}

/** Index whose square cell contains the content point, or null when it lands in the gutter. */
fun squareIndexAt(
    contentX: Float,
    contentY: Float,
    columns: Int,
    cellPx: Float,
    gapPx: Float,
    count: Int,
): Int? {
    if (columns <= 0 || cellPx <= 0f || count <= 0) return null
    val stride = cellPx + gapPx
    if (stride <= 0f) return null
    val col = (contentX / stride).toInt()
    val row = (contentY / stride).toInt()
    if (col !in 0 until columns || row < 0) return null
    val index = row * columns + col
    if (index !in 0 until count) return null
    val rect = squareCellRect(index, columns, cellPx, gapPx)
    return if (rect.contains(contentX, contentY)) index else null
}

/**
 * [androidx.compose.foundation.lazy.grid.LazyGridState.scrollToItem] offset that places
 * the item's top at [viewportTopPx]. Positive offsets move the item above the viewport.
 */
fun scrollOffsetForViewportTop(viewportTopPx: Float): Int = -viewportTopPx.roundToInt()

/** Content coordinates, before scroll. */
fun squareCellRect(index: Int, columns: Int, cellPx: Float, gapPx: Float): GridRect {
    val cols = columns.coerceAtLeast(1)
    val col = index % cols
    val row = index / cols
    val stride = cellPx + gapPx
    return GridRect(col * stride, row * stride, cellPx, cellPx)
}

fun lerpGridRect(from: GridRect, to: GridRect, progress: Float): GridRect {
    val t = progress.coerceIn(0f, 1f)
    return GridRect(
        left = from.left + (to.left - from.left) * t,
        top = from.top + (to.top - from.top) * t,
        width = from.width + (to.width - from.width) * t,
        height = from.height + (to.height - from.height) * t,
    )
}

/**
 * Smoothly interpolates cell coordinates between source and destination layouts.
 * The anchor cell is pinned to [anchorViewportY] in the viewport, while all other cells
 * reflow relative to the anchor cell.
 * Horizontal position interpolates directly between source and dest columns without artificial shifts.
 */
fun anchoredCellRect(
    source: GridRect,
    dest: GridRect,
    anchorSource: GridRect,
    anchorDest: GridRect,
    progress: Float,
    anchorViewportY: Float,
): GridRect {
    val topSrc = (source.top - anchorSource.top) + anchorViewportY
    val topDst = (dest.top - anchorDest.top) + anchorViewportY
    val top = topSrc + (topDst - topSrc) * progress
    val left = source.left + (dest.left - source.left) * progress
    val width = source.width + (dest.width - source.width) * progress
    val height = source.height + (dest.height - source.height) * progress
    return GridRect(left = left, top = top, width = width, height = height)
}

/** Twice the mean distance from the centroid. */
fun pointerSpan(points: List<Pair<Float, Float>>): Float {
    if (points.size < 2) return 0f
    var cx = 0f
    var cy = 0f
    for ((x, y) in points) {
        cx += x
        cy += y
    }
    cx /= points.size
    cy /= points.size
    var sum = 0f
    for ((x, y) in points) {
        val dx = x - cx
        val dy = y - cy
        sum += kotlin.math.sqrt(dx * dx + dy * dy)
    }
    return 2f * sum / points.size
}

/** Smoothly damps vertical pan offset into [-maxGivePx, +maxGivePx] with zero horizontal drift. */
fun dampPinchVerticalGive(rawDeltaY: Float, maxGivePx: Float): Float {
    if (!rawDeltaY.isFinite() || maxGivePx <= 0f) return 0f
    val absDelta = abs(rawDeltaY)
    return maxGivePx * (rawDeltaY / (absDelta + maxGivePx * 2f))
}

/**
 * Maps a target scroll offset [targetScrollY] into the `(slotIndex, nonNegativeOffsetPx)` pair
 * in [slotTops] so `LazyGridState`/`LazyStaggeredGridState`/`LazyListState.scrollToItem`
 * places the viewport without relying on large negative item offsets.
 */
fun slotPositionForScrollY(slotTops: List<Float>, targetScrollY: Float): Pair<Int, Int> {
    if (slotTops.isEmpty() || targetScrollY <= 0f) return 0 to 0
    var lo = 0
    var hi = slotTops.lastIndex
    var best = 0
    while (lo <= hi) {
        val mid = (lo + hi) ushr 1
        if (slotTops[mid] <= targetScrollY) {
            best = mid
            lo = mid + 1
        } else {
            hi = mid - 1
        }
    }
    val rowTop = slotTops[best]
    while (best > 0 && slotTops[best - 1] == rowTop) {
        best--
    }
    val offset = (targetScrollY - rowTop).roundToInt().coerceAtLeast(0)
    return best to offset
}

/**
 * Selects which media item to grab & zoom when pinching out from Masonry/River:
 * - Both fingers on the same pic -> choose that pic.
 * - Two fingers on different pics -> choose the one whose finger moved further past [tieSlopPx],
 *   or pick randomly between the two if movement is effectively equal.
 * - One finger on a pic -> choose it.
 * - Otherwise resolve using nearest visible candidates under either finger.
 */
fun selectPinchOpenMediaIndex(
    firstHit: Int?,
    firstMovePx: Float,
    secondHit: Int?,
    secondMovePx: Float,
    tieSlopPx: Float = 2f,
    fallbackFirstNearest: Int? = null,
    fallbackSecondNearest: Int? = null,
    randomChoice: () -> Boolean = { kotlin.random.Random.nextBoolean() },
): Int? {
    if (firstHit != null && secondHit != null) {
        if (firstHit == secondHit) return firstHit
        return pickByMovementOrRandom(firstHit, firstMovePx, secondHit, secondMovePx, tieSlopPx, randomChoice)
    }
    if (firstHit != null) return firstHit
    if (secondHit != null) return secondHit
    if (fallbackFirstNearest != null && fallbackSecondNearest != null) {
        if (fallbackFirstNearest == fallbackSecondNearest) return fallbackFirstNearest
        return pickByMovementOrRandom(
            fallbackFirstNearest,
            firstMovePx,
            fallbackSecondNearest,
            secondMovePx,
            tieSlopPx,
            randomChoice,
        )
    }
    return fallbackFirstNearest ?: fallbackSecondNearest
}

private fun pickByMovementOrRandom(
    first: Int,
    firstMovePx: Float,
    second: Int,
    secondMovePx: Float,
    tieSlopPx: Float,
    randomChoice: () -> Boolean,
): Int = when {
    firstMovePx > secondMovePx + tieSlopPx -> first
    secondMovePx > firstMovePx + tieSlopPx -> second
    else -> if (randomChoice()) first else second
}
