/*
 * Copyright (C) 2026 AkoShreyu
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.akoshreyu.seiri.ui

/** How far a grid should move to bring one row on screen. */
internal sealed interface RevealMotion {
    data object Stay : RevealMotion
    data class AlignToStart(val index: Int) : RevealMotion
    data class ScrollBy(val deltaPx: Int) : RevealMotion
}

/**
 * [targetTopPx] and [targetBottomPx] are in the same coordinates as the viewport offsets.
 * When they are missing and the row is below the viewport, the delta is one stride per row,
 * which is the overflow for uniform rows packed against the viewport end.
 */
internal fun revealMotion(
    targetIndex: Int,
    firstVisibleIndex: Int,
    lastVisibleIndex: Int,
    columns: Int,
    rowStridePx: Int,
    targetTopPx: Int?,
    targetBottomPx: Int?,
    viewportStartPx: Int,
    viewportEndPx: Int,
): RevealMotion {
    if (targetIndex in firstVisibleIndex..lastVisibleIndex) {
        if (targetTopPx == null || targetBottomPx == null) return RevealMotion.Stay
        if (targetTopPx >= viewportStartPx && targetBottomPx <= viewportEndPx) return RevealMotion.Stay
        if (targetTopPx < viewportStartPx) return RevealMotion.AlignToStart(targetIndex)
        return RevealMotion.ScrollBy((targetBottomPx - viewportEndPx).coerceAtLeast(0))
    }
    if (targetIndex < firstVisibleIndex) return RevealMotion.AlignToStart(targetIndex)
    if (targetTopPx != null && targetBottomPx != null) {
        return RevealMotion.ScrollBy((targetBottomPx - viewportEndPx).coerceAtLeast(0))
    }
    val cols = columns.coerceAtLeast(1)
    val rows = ((targetIndex - lastVisibleIndex) + cols - 1) / cols
    return RevealMotion.ScrollBy(rows * rowStridePx.coerceAtLeast(0))
}

/** One reveal id scrolls once. A repeat of the same id does not scroll again. */
internal class RevealGate {
    private var consumed: Long? = null

    fun allow(id: Long): Boolean {
        if (consumed == id) return false
        consumed = id
        return true
    }
}
