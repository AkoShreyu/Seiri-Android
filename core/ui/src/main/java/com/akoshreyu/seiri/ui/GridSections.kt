/*
 * Copyright (C) 2026 AkoShreyu
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.akoshreyu.seiri.ui

import com.akoshreyu.seiri.ui.justified.ComfortableRows
import com.akoshreyu.seiri.ui.justified.JustifiedPlacement
import com.akoshreyu.seiri.ui.justified.JustifiedRow
import com.akoshreyu.seiri.ui.justified.packJustifiedRows
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import kotlin.math.roundToInt

/** Day and Comfortable group by calendar day. Month groups by calendar month. */
enum class SectionGrain {
    Day,
    Month,
}

enum class AlbumGrouping {
    Day,
    Month,
    None,
}

fun albumGroupingFromKey(key: String?): AlbumGrouping = when (key?.lowercase()) {
    "none" -> AlbumGrouping.None
    "month" -> AlbumGrouping.Month
    else -> AlbumGrouping.Day
}

fun sectionGrain(level: GridZoomLevel): SectionGrain =
    if (level == GridZoomLevel.Month) SectionGrain.Month else SectionGrain.Day

object GridHeaderMotion {
    const val HEIGHT_DP = 48
    const val TITLE_SP = 14
    const val START_PADDING_DP = 16
    const val PILL_MIN_DP = 40
    const val PILL_PADDING_H_DP = 18
    const val PILL_PADDING_V_DP = 8
    const val PILL_MARGIN_DP = 8
    const val PILL_HIDE_DP = 150
    const val CHECK_MS = 270
    const val CHECK_ALPHA_IN_MS = 150
    const val CHECK_ALPHA_IN_DELAY_MS = 75
    const val CHECK_ALPHA_OUT_MS = 120
    const val SCRUBBER_THUMB_WIDTH_DP = 40
    const val SCRUBBER_THUMB_HEIGHT_DP = 69
    const val SCRUBBER_BOTTOM_INSET_DP = 14
    const val SCRUBBER_BUBBLE_INBOARD_DP = 18
    const val SCRUBBER_SLOP_DP = 1
    const val SCRUBBER_HIDE_MS = 1000
    const val SCRUBBER_SLIDE_MS = 100
    const val SCRUBBER_BUBBLE_IN_MS = 100
    const val SCRUBBER_BUBBLE_OUT_MS = 150
    const val LIGHT_TITLE = 0xFF3C4043
}

/** Epoch day, or `year * 12 + monthIndex`, in [zone]. Optimized for zero object allocations on Day grain. */
fun timeBucket(epochMillis: Long, grain: SectionGrain, zone: ZoneId): Long {
    val millis = epochMillis.coerceIn(-100_000_000_000_000L, 100_000_000_000_000L)
    val offsetSeconds = if (zone is ZoneOffset) {
        zone.totalSeconds
    } else {
        zone.rules.getOffset(Instant.ofEpochMilli(millis)).totalSeconds
    }
    val localEpochSeconds = (millis / 1000L) + offsetSeconds
    val epochDay = Math.floorDiv(localEpochSeconds, 86400L)
    return if (grain == SectionGrain.Month) {
        val date = LocalDate.ofEpochDay(epochDay)
        date.year * 12L + (date.monthValue - 1)
    } else {
        epochDay
    }
}

/**
 * Null buckets keep the previous section. Leading nulls take the next known bucket.
 * An all-null list stays null.
 */
fun fillBuckets(buckets: List<Long?>): List<Long?> {
    if (buckets.isEmpty()) return buckets
    val out = buckets.toMutableList()
    var last: Long? = null
    for (index in out.indices) {
        val bucket = out[index]
        if (bucket != null) last = bucket else if (last != null) out[index] = last
    }
    var next: Long? = null
    for (index in out.indices.reversed()) {
        val bucket = out[index]
        if (bucket != null) next = bucket else if (next != null) out[index] = next
    }
    return out
}

data class SectionSpan(
    val bucket: Long?,
    val start: Int,
    val endExclusive: Int,
    val grain: SectionGrain = SectionGrain.Day,
)

/** Consecutive equal buckets, including a single null span when nothing is known. */
fun sectionSpans(
    buckets: List<Long?>,
    grain: SectionGrain = SectionGrain.Day,
): List<SectionSpan> {
    if (buckets.isEmpty()) return emptyList()
    val out = ArrayList<SectionSpan>()
    var start = 0
    var current = buckets[0]
    for (index in 1 until buckets.size) {
        val bucket = buckets[index]
        if (bucket != current) {
            out.add(SectionSpan(current, start, index, grain))
            start = index
            current = bucket
        }
    }
    out.add(SectionSpan(current, start, buckets.size, grain))
    return out
}

/**
 * Ids for one date header when the paging snapshot already proves the section.
 * Every row in the span must be loaded, and either the next row is loaded or the list is finished.
 * A short list is never returned. Anything incomplete is empty so the caller can load and verify.
 */
fun sectionSelectionIds(
    start: Int,
    endExclusive: Int,
    pageCount: Int,
    listComplete: Boolean,
    snapshotIdAt: (Int) -> Long?,
): List<Long> {
    if (endExclusive <= start || start < 0 || pageCount <= 0 || endExclusive > pageCount) return emptyList()
    val bounded = if (endExclusive < pageCount) {
        snapshotIdAt(endExclusive) != null
    } else {
        listComplete && endExclusive == pageCount
    }
    if (!bounded) return emptyList()
    val ids = ArrayList<Long>(endExclusive - start)
    for (index in start until endExclusive) {
        val id = snapshotIdAt(index) ?: return emptyList()
        ids += id
    }
    return ids
}

/**
 * Ids for a search header after one full load, or empty when that load is not the tapped page.
 * [loadedIds] must be the whole paging list. Every loaded snapshot row must match it, and the
 * section bounds from [loadedTimes] must be the tapped span.
 */
fun verifiedLoadedSpanIds(
    start: Int,
    endExclusive: Int,
    pageCountAtTap: Int,
    generationAtTap: Long,
    generationNow: Long,
    snapshotIdAt: (Int) -> Long?,
    loadedIds: LongArray,
    loadedTimes: LongArray,
    bucketOfTime: (Long) -> Long,
): List<Long> {
    if (endExclusive <= start || start < 0) return emptyList()
    if (generationAtTap != generationNow) return emptyList()
    if (pageCountAtTap <= 0 || endExclusive > pageCountAtTap) return emptyList()
    if (loadedIds.size != pageCountAtTap || loadedTimes.size != pageCountAtTap) return emptyList()
    for (index in 0 until pageCountAtTap) {
        val seen = snapshotIdAt(index) ?: continue
        if (seen != loadedIds[index]) return emptyList()
    }
    if (!loadedSpanMatches(start, endExclusive, loadedTimes, bucketOfTime)) return emptyList()
    return List(endExclusive - start) { loadedIds[start + it] }
}

private fun loadedSpanMatches(
    start: Int,
    endExclusive: Int,
    loadedTimes: LongArray,
    bucketOfTime: (Long) -> Long,
): Boolean {
    if (start >= loadedTimes.size) return false
    val bucket = bucketOfTime(loadedTimes[start])
    if (start > 0 && bucketOfTime(loadedTimes[start - 1]) == bucket) return false
    var end = start + 1
    while (end < loadedTimes.size && bucketOfTime(loadedTimes[end]) == bucket) end++
    return end == endExclusive
}

/**
 * Id slice from a header tap, or empty when the loaded list is no longer that sequence.
 * [capturedTimes] is the time index at the tap. The load must still have that length,
 * those timestamps, and [generationAtTap].
 */
fun verifiedSpanIds(
    start: Int,
    endExclusive: Int,
    pageCountAtTap: Int,
    generationAtTap: Long,
    generationNow: Long,
    capturedTimes: LongArray,
    loadedIds: LongArray,
    loadedTimes: LongArray,
): List<Long> {
    if (endExclusive <= start || start < 0) return emptyList()
    if (generationAtTap != generationNow) return emptyList()
    if (pageCountAtTap <= 0 || capturedTimes.size != pageCountAtTap || endExclusive > pageCountAtTap) {
        return emptyList()
    }
    if (loadedIds.size != pageCountAtTap || loadedTimes.size != pageCountAtTap) return emptyList()
    if (!loadedTimes.contentEquals(capturedTimes)) return emptyList()
    return List(endExclusive - start) { loadedIds[start + it] }
}

/** Fast primitive span calculation directly from sorted timestamps, with zero intermediate list allocations. */
fun sectionSpansFromTimes(scrubTimes: LongArray, grain: SectionGrain, zone: ZoneId): List<SectionSpan> {
    if (scrubTimes.isEmpty()) return emptyList()
    val out = ArrayList<SectionSpan>()
    var start = 0
    var current = timeBucket(scrubTimes[0], grain, zone)
    for (index in 1 until scrubTimes.size) {
        val bucket = timeBucket(scrubTimes[index], grain, zone)
        if (bucket != current) {
            out.add(SectionSpan(current, start, index, grain))
            start = index
            current = bucket
        }
    }
    out.add(SectionSpan(current, start, scrubTimes.size, grain))
    return out
}

sealed interface SectionTitle {
    data object Today : SectionTitle
    data object Yesterday : SectionTitle
    data class Day(val year: Int, val month: Int, val day: Int) : SectionTitle
    data class Month(val year: Int, val month: Int) : SectionTitle
}

fun sectionTitle(bucket: Long, grain: SectionGrain, today: LocalDate): SectionTitle {
    if (grain == SectionGrain.Month) {
        val year = (bucket / 12).toInt()
        val month = (bucket % 12).toInt() + 1
        return SectionTitle.Month(year, month)
    }
    val date = LocalDate.ofEpochDay(bucket)
    return when (date) {
        today -> SectionTitle.Today
        today.minusDays(1) -> SectionTitle.Yesterday
        else -> SectionTitle.Day(date.year, date.monthValue, date.dayOfMonth)
    }
}

sealed interface GridSlot {
    val section: Int

    data class Header(override val section: Int) : GridSlot
    data class Cell(override val section: Int, val mediaIndex: Int) : GridSlot

    /** One comfortable row. [media] is inclusive. */
    data class Row(override val section: Int, val media: IntRange, val height: Float) : GridSlot
}

data class SectionGeometry(
    val spans: List<SectionSpan>,
    val slots: List<GridSlot>,
    val slotTops: List<Float>,
    val cellRects: List<GridRect>,
    val mediaSlot: List<Int>,
    val headerTops: List<Float>,
    val contentHeight: Float,
) {
    companion object {
        val Empty = SectionGeometry(
            spans = emptyList(),
            slots = emptyList(),
            slotTops = emptyList(),
            cellRects = emptyList(),
            mediaSlot = emptyList(),
            headerTops = emptyList(),
            contentHeight = 0f,
        )
    }
}

/**
 * Precomputed immutable geometries for all active grid levels.
 * Guarantees zero allocation, zero cache misses, and synchronous access during touch gestures.
 */
data class AlbumGridGeometries(
    val compact: SectionGeometry,
    val comfortable: SectionGeometry,
    val zoomedIn: SectionGeometry,
    val zoomedInMode: GalleryLayoutMode = GalleryLayoutMode.RIVER_GRID,
) {
    fun geometryFor(mode: GalleryLayoutMode): SectionGeometry = when (mode) {
        GalleryLayoutMode.COMPACT_GRID -> compact
        GalleryLayoutMode.COMFORTABLE_GRID -> comfortable
        GalleryLayoutMode.MASONRY_GRID,
        GalleryLayoutMode.RIVER_GRID -> zoomedIn
    }

    companion object {
        val Empty = AlbumGridGeometries(
            compact = SectionGeometry.Empty,
            comfortable = SectionGeometry.Empty,
            zoomedIn = SectionGeometry.Empty,
            zoomedInMode = GalleryLayoutMode.RIVER_GRID,
        )
    }
}

/** Square cells with a full-width header before each dated section. */
fun layoutSquareSections(
    spans: List<SectionSpan>,
    columns: Int,
    cellPx: Float,
    gapPx: Float,
    headerPx: Float,
): SectionGeometry {
    val cols = columns.coerceAtLeast(1)
    return layoutSections(spans, headerPx, gapPx) { index, span, place ->
        val count = span.endExclusive - span.start
        if (count <= 0 || cellPx <= 0f) return@layoutSections
        val rows = (count + cols - 1) / cols
        for (row in 0 until rows) {
            val top = place(cellPx)
            val rowStart = row * cols
            val rowCount = minOf(cols, count - rowStart)
            for (col in 0 until rowCount) {
                val media = span.start + rowStart + col
                addCell(index, media, GridRect(col * (cellPx + gapPx), top, cellPx, cellPx), top)
            }
        }
    }
}

/**
 * Comfortable rows broken on section boundaries. [aspects] is one value per media index.
 * The packer's gap is [gapPx] pixels, matching the lazy list spacing.
 */
fun layoutComfortableSections(
    spans: List<SectionSpan>,
    aspects: List<Float>,
    widthPx: Int,
    gapPx: Int,
    headerPx: Float,
    targetRowPx: Int = ComfortableRows.TARGET_ROW_HEIGHT_DP,
    minRowPx: Int = ComfortableRows.MIN_ROW_HEIGHT_DP,
    maxRowPx: Int = ComfortableRows.MAX_ROW_HEIGHT_DP,
    minHorizontalGapPx: Int = ComfortableRows.MIN_HORIZONTAL_GAP_DP,
): SectionGeometry {
    return layoutSections(spans, headerPx, gapPx.toFloat()) { index, span, place ->
        val count = span.endExclusive - span.start
        if (count <= 0 || widthPx <= 0) return@layoutSections
        val slice = object : AbstractList<Float>() {
            override val size: Int get() = count
            override fun get(index: Int): Float = aspects.getOrElse(span.start + index) { 1f }
        }
        val packed = packJustifiedRows(
            slice,
            widthPx,
            gapPx,
            targetRowPx,
            minRowPx,
            maxRowPx,
            minHorizontalGapPx,
        )
        for (row in packed.rows) {
            val top = place(row.height.toFloat())
            addRowPlacements(index, top, row.height.toFloat(), span.start, row, packed.placements)
        }
    }
}

/**
 * 2-column (or N-column) masonry / staggered layout with natural aspect ratios.
 * Respects section boundaries with full-width headers.
 */
fun layoutMasonrySections(
    spans: List<SectionSpan>,
    aspects: List<Float>,
    columns: Int = 2,
    viewportWidthPx: Float,
    gapPx: Float,
    headerPx: Float,
): SectionGeometry {
    val count = spans.sumOf { (it.endExclusive - it.start).coerceAtLeast(0) }
    val writer = SectionWriter(count, spans.size)
    val cols = columns.coerceAtLeast(1)
    val colWidth = ((viewportWidthPx - gapPx * (cols - 1)) / cols).coerceAtLeast(1f)
    val colHeights = FloatArray(cols) { 0f }

    for (index in spans.indices) {
        val span = spans[index]
        if (span.bucket != null && headerPx > 0f) {
            val maxCol = colHeights.maxOrNull() ?: 0f
            val headerTop = if (index == 0 && maxCol == 0f) 0f else maxCol + gapPx
            writer.addHeader(index, headerTop)
            val afterHeader = headerTop + headerPx
            for (c in 0 until cols) {
                colHeights[c] = afterHeader
            }
        }

        for (itemIdx in span.start until span.endExclusive) {
            var bestLane = 0
            var minH = colHeights[0]
            for (c in 1 until cols) {
                if (colHeights[c] < minH) {
                    minH = colHeights[c]
                    bestLane = c
                }
            }
            val rawAspect = aspects.getOrElse(itemIdx) { 1f }
            val aspect = if (rawAspect.isFinite() && rawAspect > 0f) rawAspect.coerceIn(0.5f, 2.0f) else 1f
            val itemHeight = colWidth / aspect
            val itemTop = if (colHeights[bestLane] > 0f) colHeights[bestLane] + gapPx else 0f
            val left = bestLane * (colWidth + gapPx)
            val rect = GridRect(left, itemTop, colWidth, itemHeight)
            writer.addCell(index, itemIdx, rect, itemTop)
            colHeights[bestLane] = itemTop + itemHeight
        }
    }
    val contentHeight = colHeights.maxOrNull() ?: 0f
    writer.contentHeight = contentHeight
    return SectionGeometry(
        spans = spans,
        slots = writer.slots,
        slotTops = writer.slotTops,
        cellRects = writer.cellRects,
        mediaSlot = writer.mediaSlot,
        headerTops = writer.headerTops,
        contentHeight = contentHeight,
    )
}

private class SectionWriter(count: Int, spanCount: Int) {
    val slots = ArrayList<GridSlot>()
    val slotTops = ArrayList<Float>()
    val cellRects = MutableList(count) { GridRect(0f, 0f, 0f, 0f) }
    val mediaSlot = MutableList(count) { 0 }
    val headerTops = MutableList(spanCount) { Float.NaN }
    var contentHeight = 0f

    fun addHeader(section: Int, top: Float) {
        headerTops[section] = top
        slots.add(GridSlot.Header(section))
        slotTops.add(top)
    }

    fun addCell(section: Int, media: Int, rect: GridRect, top: Float) {
        if (media in cellRects.indices) {
            cellRects[media] = rect
            mediaSlot[media] = slots.size
        }
        slots.add(GridSlot.Cell(section, media))
        slotTops.add(top)
    }

    fun addRowPlacements(
        section: Int,
        top: Float,
        height: Float,
        spanStart: Int,
        row: JustifiedRow,
        placements: List<JustifiedPlacement>,
    ) {
        val count = row.lastItem - row.firstItem + 1
        if (count <= 0) return
        val slot = slots.size
        val firstMedia = spanStart + row.firstItem
        val lastMedia = spanStart + row.lastItem
        slots.add(GridSlot.Row(section, firstMedia..lastMedia, height))
        slotTops.add(top)
        for (local in row.firstItem..row.lastItem) {
            val media = spanStart + local
            if (media in cellRects.indices) {
                val p = placements[local]
                cellRects[media] = GridRect(p.x.toFloat(), top, p.width.toFloat(), height)
                mediaSlot[media] = slot
            }
        }
    }

    fun addRow(section: Int, top: Float, height: Float, cells: List<Pair<Int, GridRect>>) {
        if (cells.isEmpty()) return
        val slot = slots.size
        val range = cells.first().first..cells.last().first
        slots.add(GridSlot.Row(section, range, height))
        slotTops.add(top)
        for ((media, rect) in cells) {
            if (media in cellRects.indices) {
                cellRects[media] = rect
                mediaSlot[media] = slot
            }
        }
    }
}

private fun layoutSections(
    spans: List<SectionSpan>,
    headerPx: Float,
    gapPx: Float,
    body: SectionWriter.(index: Int, span: SectionSpan, place: (Float) -> Float) -> Unit,
): SectionGeometry {
    val count = spans.sumOf { (it.endExclusive - it.start).coerceAtLeast(0) }
    val writer = SectionWriter(count, spans.size)
    var y = 0f
    var gapNeeded = false
    fun place(height: Float): Float {
        if (gapNeeded) y += gapPx
        gapNeeded = true
        val top = y
        y += height
        return top
    }
    for (index in spans.indices) {
        val span = spans[index]
        if (span.bucket != null && headerPx > 0f) {
            writer.addHeader(index, place(headerPx))
        }
        writer.body(index, span, ::place)
    }
    writer.contentHeight = y
    return SectionGeometry(
        spans = spans,
        slots = writer.slots,
        slotTops = writer.slotTops,
        cellRects = writer.cellRects,
        mediaSlot = writer.mediaSlot,
        headerTops = writer.headerTops,
        contentHeight = y,
    )
}

/** Last section whose header has reached the sticky line. -1 when none has. */
fun activeSectionIndex(headerTops: List<Float>, scrollY: Float): Int {
    var found = -1
    for (index in headerTops.indices) {
        val top = headerTops[index]
        if (!top.isNaN() && top <= scrollY) found = index
    }
    return found
}

/**
 * The pill shows once its section header has scrolled at least [thresholdPx] above the sticky line.
 * It hides while that header is still within the threshold, and while selection is on.
 */
fun datePillVisible(headerViewportY: Float, thresholdPx: Float, selectionActive: Boolean): Boolean {
    if (selectionActive) return false
    return headerViewportY <= -thresholdPx
}

fun cellAt(rects: List<GridRect>, x: Float, y: Float): Int? {
    val index = rects.indexOfFirst { it.contains(x, y) }
    return index.takeIf { it >= 0 }
}

fun scrubberTravelPx(trackPx: Float, thumbPx: Float, bottomInsetPx: Float): Float =
    (trackPx - thumbPx + bottomInsetPx).coerceAtLeast(1f)

/** 0 at the top of the track. Movement under the slop is ignored by the caller. */
fun scrubberFraction(fingerY: Float, stickyTop: Float, thumbPx: Float, travelPx: Float): Float {
    if (travelPx <= 0f) return 0f
    return ((fingerY - stickyTop - thumbPx / 2f) / travelPx).coerceIn(0f, 1f)
}

fun scrubberIndex(fraction: Float, count: Int): Int {
    if (count <= 1) return 0
    return (fraction.coerceIn(0f, 1f) * (count - 1)).roundToInt().coerceIn(0, count - 1)
}

fun scrollFraction(scrollY: Float, contentHeight: Float, viewportHeight: Float): Float {
    val range = contentHeight - viewportHeight
    if (range <= 0f) return 0f
    return (scrollY / range).coerceIn(0f, 1f)
}

fun scrubberIgnoresMove(distancePx: Float, slopPx: Float): Boolean = distancePx < slopPx

/**
 * Scrubber fraction across the whole album, not only the pages loaded so far.
 * [indexedCount] is the date index length. [loadedCount] is the grid's media count.
 */
fun scrubMediaIndex(fraction: Float, loadedCount: Int, indexedCount: Int): Int {
    val total = maxOf(loadedCount, indexedCount)
    return scrubberIndex(fraction, total)
}

/** Media index of the cell in [media] whose rect contains the point in that row. */
fun rowMediaAt(rects: List<GridRect>, media: IntRange, localX: Float, localY: Float): Int? {
    for (index in media) {
        val rect = rects.getOrNull(index) ?: continue
        if (localX >= rect.left && localX < rect.right && localY >= 0f && localY < rect.height) return index
    }
    return null
}

/** Media index when [slotIndex] is a square cell. Headers and rows have no single media index. */
fun cellMediaAt(slots: List<GridSlot>, slotIndex: Int): Int? =
    (slots.getOrNull(slotIndex) as? GridSlot.Cell)?.mediaIndex
