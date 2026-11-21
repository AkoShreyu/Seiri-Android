/*
 * Copyright (C) 2026 AkoShreyu
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.akoshreyu.seiri.ui.justified

import com.akoshreyu.seiri.data.MediaItem
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Comfortable grid numbers. [Photos.FlexLayout.AllPhotos] is 220 / 165 / 275 dp.
 * The gutter passed by this chunk is 3 dp. [MIN_HORIZONTAL_GAP_DP] is the slop
 * that decides whether a short last row stretches to the container width.
 * Callers pass already-converted pixels; the constants are the dp values.
 */
object ComfortableRows {
    const val TARGET_ROW_HEIGHT_DP = 220
    const val MIN_ROW_HEIGHT_DP = 165
    const val MAX_ROW_HEIGHT_DP = 275
    const val GAP_DP = 3
    const val MIN_HORIZONTAL_GAP_DP = 48
}

/** Width / height, or 1 when either side is missing. */
fun aspectRatioOf(width: Int, height: Int): Float =
    if (width > 0 && height > 0) width.toFloat() / height.toFloat() else 1f

fun MediaItem.comfortableAspect(): Float = aspectRatioOf(width, height)

data class JustifiedPlacement(
    val index: Int,
    val row: Int,
    val x: Int,
    val y: Int,
    val width: Int,
    val height: Int,
)

data class JustifiedRow(
    val index: Int,
    val firstItem: Int,
    val lastItem: Int,
    val y: Int,
    val height: Int,
) {
    val bottom: Int get() = y + height
}

data class JustifiedLayout(
    val placements: List<JustifiedPlacement>,
    val rows: List<JustifiedRow>,
    val contentHeight: Int,
    val availableWidth: Int,
    val gap: Int,
) {
    fun rowOfItem(itemIndex: Int): JustifiedRow? {
        val rowIndex = placements.getOrNull(itemIndex)?.row ?: return null
        return rows.getOrNull(rowIndex)
    }

    /** Row under [y], in the same unit as the packer. A y in the gap belongs to the next row. */
    fun rowAtY(y: Int): JustifiedRow? {
        if (rows.isEmpty()) return null
        if (y < rows.first().y) return rows.first()
        var lo = 0
        var hi = rows.lastIndex
        while (lo < hi) {
            val mid = (lo + hi + 1) ushr 1
            if (rows[mid].y <= y) lo = mid else hi = mid - 1
        }
        val row = rows[lo]
        val next = rows.getOrNull(lo + 1)
        return if (next != null && y >= row.bottom) next else row
    }

    fun rowAtY(y: Float): JustifiedRow? = rowAtY(y.toInt())

    companion object {
        val Empty = JustifiedLayout(
            placements = emptyList(),
            rows = emptyList(),
            contentHeight = 0,
            availableWidth = 0,
            gap = 0,
        )
    }
}

/**
 * Packs [aspects] into rows whose height aims at [targetRowHeight] and stays
 * inside [minRowHeight, maxRowHeight]. Every value is in one unit (pixels).
 *
 * A row is a contiguous run whose justified height sits strictly between the
 * min and the max. Among those runs, the one closest to the target wins
 * (`((height / target) - 1)^2`). The run is committed before later items are
 * considered, so appending items does not move any row except the previous
 * last row. A tail that cannot reach the min height is one row per photo,
 * drawn at the min height. A tail that is still taller than the max is drawn
 * at the target height and left-aligned, unless its natural width is within
 * [minHorizontalGap] of the container, in which case it stretches.
 *
 * Non-last rows always stretch to [availableWidth]. Item edges are cumulative
 * aspect ratios, rounded, and the last edge of a stretched row lands on the
 * container width.
 */
fun packJustifiedRows(
    aspects: List<Float>,
    availableWidth: Int,
    gap: Int = ComfortableRows.GAP_DP,
    targetRowHeight: Int = ComfortableRows.TARGET_ROW_HEIGHT_DP,
    minRowHeight: Int = ComfortableRows.MIN_ROW_HEIGHT_DP,
    maxRowHeight: Int = ComfortableRows.MAX_ROW_HEIGHT_DP,
    minHorizontalGap: Int = ComfortableRows.MIN_HORIZONTAL_GAP_DP,
): JustifiedLayout {
    if (aspects.isEmpty() || availableWidth <= 0) return JustifiedLayout.Empty
    val clean = object : AbstractList<Float>() {
        override val size: Int get() = aspects.size
        override fun get(index: Int): Float {
            val aspect = aspects[index]
            return if (aspect.isFinite() && aspect > 0f) aspect else 1f
        }
    }
    val gapPx = gap.coerceAtLeast(0)
    val lower = minOf(minRowHeight, maxRowHeight).coerceAtLeast(1)
    val upper = maxOf(minRowHeight, maxRowHeight).coerceAtLeast(lower)
    val target = targetRowHeight.coerceIn(lower, upper)
    val slop = minHorizontalGap.coerceAtLeast(0)
    val chosen = ArrayList<RowChoice>()
    var start = 0
    while (start < clean.size) {
        val options = candidates(clean, start, availableWidth, gapPx, lower, upper, target)
        var best = options[0]
        var bestCost = rowCost(best, clean.size, availableWidth, gapPx, target, slop)
        for (index in 1 until options.size) {
            val cost = rowCost(options[index], clean.size, availableWidth, gapPx, target, slop)
            if (cost < bestCost) {
                best = options[index]
                bestCost = cost
            }
        }
        chosen.add(best)
        val next = best.end + 1
        if (next <= start) break
        start = next
    }
    return place(clean, chosen, availableWidth, gapPx, lower, upper, slop)
}

private data class RowChoice(
    val start: Int,
    val end: Int,
    val aspectSum: Float,
    val height: Int,
)

private fun candidates(
    aspects: List<Float>,
    start: Int,
    availableWidth: Int,
    gap: Int,
    minHeight: Int,
    maxHeight: Int,
    target: Int,
): List<RowChoice> {
    val out = ArrayList<RowChoice>(4)
    var aspectSum = 0f
    var end = start
    while (end < aspects.size) {
        val aspect = aspects[end]
        aspectSum += aspect
        val count = end - start + 1
        val justified = justifiedHeight(aspectSum, count, availableWidth, gap)
        val hasNext = end < aspects.lastIndex
        when {
            justified > minHeight && justified < maxHeight ->
                out.add(RowChoice(start, end, aspectSum, justified))
            justified < minHeight -> {
                if (out.isEmpty() && end > start) {
                    val previousSum = aspectSum - aspect
                    val previousCount = count - 1
                    out.add(
                        RowChoice(
                            start,
                            end - 1,
                            previousSum,
                            justifiedHeight(previousSum, previousCount, availableWidth, gap),
                        ),
                    )
                }
                if (out.isEmpty()) out.add(RowChoice(start, end, aspectSum, justified))
                break
            }
            !hasNext -> out.add(RowChoice(start, end, aspectSum, target))
        }
        end++
    }
    if (out.isEmpty()) out.add(RowChoice(start, start, aspects[start], target))
    return out
}

private fun justifiedHeight(aspectSum: Float, count: Int, availableWidth: Int, gap: Int): Int {
    val usable = availableWidth - (count - 1) * gap
    if (aspectSum <= 0f || usable <= 0) return 0
    return (usable / aspectSum).roundToInt()
}

private fun rowCost(
    choice: RowChoice,
    itemCount: Int,
    availableWidth: Int,
    gap: Int,
    target: Int,
    slop: Int,
): Float {
    val ratio = choice.height.toFloat() / target.toFloat()
    val deviation = ratio - 1f
    var cost = deviation * deviation
    if (!fillsWidth(choice, itemCount, availableWidth, gap, slop)) cost += 1f
    return cost
}

/** Non-last rows fill. A last row fills when its natural width is within [slop]. */
private fun fillsWidth(
    choice: RowChoice,
    itemCount: Int,
    availableWidth: Int,
    gap: Int,
    slop: Int,
): Boolean {
    if (choice.end != itemCount - 1) return true
    val count = choice.end - choice.start + 1
    val usable = availableWidth - (count - 1) * gap
    return abs(choice.aspectSum * choice.height - usable) < slop
}

private fun place(
    aspects: List<Float>,
    choices: List<RowChoice>,
    availableWidth: Int,
    gap: Int,
    minHeight: Int,
    maxHeight: Int,
    slop: Int,
): JustifiedLayout {
    val placements = ArrayList<JustifiedPlacement>(aspects.size)
    val rows = ArrayList<JustifiedRow>(choices.size)
    var y = 0
    for ((rowIndex, choice) in choices.withIndex()) {
        val height = choice.height.coerceIn(minHeight, maxHeight)
        val count = choice.end - choice.start + 1
        val usable = (availableWidth - (count - 1) * gap).coerceAtLeast(0)
        val fill = fillsWidth(choice, aspects.size, availableWidth, gap, slop)
        val budget = if (fill) {
            usable
        } else {
            (choice.aspectSum * height).roundToInt().coerceAtLeast(1)
        }
        var cursor = 0
        var accum = 0f
        for (index in choice.start..choice.end) {
            accum += aspects[index]
            val gapsBefore = index - choice.start
            val right = if (index == choice.end) {
                budget + gapsBefore * gap
            } else {
                maxOf(
                    cursor + 1,
                    (budget * (accum / choice.aspectSum)).roundToInt() + gapsBefore * gap,
                )
            }
            val width = (right - cursor).coerceAtLeast(1)
            placements.add(
                JustifiedPlacement(
                    index = index,
                    row = rowIndex,
                    x = cursor,
                    y = y,
                    width = width,
                    height = height,
                ),
            )
            cursor = right + gap
        }
        rows.add(
            JustifiedRow(
                index = rowIndex,
                firstItem = choice.start,
                lastItem = choice.end,
                y = y,
                height = height,
            ),
        )
        y += height
        if (rowIndex < choices.lastIndex) y += gap
    }
    return JustifiedLayout(
        placements = placements,
        rows = rows,
        contentHeight = rows.lastOrNull()?.bottom ?: 0,
        availableWidth = availableWidth,
        gap = gap,
    )
}
