/*
 * Copyright (C) 2026 AkoShreyu
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.akoshreyu.seiri.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.akoshreyu.seiri.data.MediaItem
import kotlin.math.roundToInt

/**
 * High-performance, zero-recomposition overlay for Google Photos-style real-time
 * connected layout morphing during pinch gestures.
 *
 * During active touch movement, items dynamically adjust their position, scale,
 * and aspect ratio via lambda-based [Modifier.offset] and [Modifier.graphicsLayer]
 * running directly on the render thread.
 */
@Composable
fun GridMorphOverlay(
    sourceGeometry: SectionGeometry,
    destGeometry: SectionGeometry?,
    anchorIndex: Int,
    anchorViewportY: Float,
    visibleIndices: List<Int> = emptyList(),
    sourceScrollY: Float = 0f,
    progress: () -> Float,
    panOffset: () -> Offset,
    rubberScale: () -> Float,
    viewportWidthPx: Float,
    viewportHeightPx: Float,
    count: Int,
    spans: List<SectionSpan>,
    sourceCornerDp: Float = 0f,
    destCornerDp: Float = 0f,
    headerPx: Float = 48f,
    headerContent: (@Composable (sectionIndex: Int) -> Unit)? = null,
    cell: @Composable (mediaIndex: Int) -> Unit,
) {
    if (count <= 0 || viewportWidthPx <= 0f || sourceGeometry.cellRects.isEmpty()) return
    val density = LocalDensity.current
    val anchor = anchorIndex.coerceIn(0, count - 1)
    val anchorSource = sourceGeometry.cellRects.getOrNull(anchor) ?: sourceGeometry.cellRects.firstOrNull() ?: return
    val anchorDest = destGeometry?.cellRects?.getOrNull(anchor) ?: destGeometry?.cellRects?.firstOrNull() ?: anchorSource

    val visibleItems = remember(sourceGeometry, destGeometry, anchor, anchorViewportY, visibleIndices, viewportHeightPx) {
        val set = LinkedHashSet<Int>()
        set.addAll(visibleIndices)
        val start = (anchor - 60).coerceAtLeast(0)
        val end = (anchor + 60).coerceAtMost(count - 1)
        for (i in start..end) {
            val sRect = sourceGeometry.cellRects.getOrNull(i) ?: continue
            val top0 = (sRect.top - anchorSource.top) + anchorViewportY
            val bottom0 = top0 + sRect.height
            if (destGeometry != null) {
                val dRect = destGeometry.cellRects.getOrNull(i) ?: sRect
                val top1 = (dRect.top - anchorDest.top) + anchorViewportY
                val bottom1 = top1 + dRect.height
                val topMin = minOf(top0, top1)
                val bottomMax = maxOf(bottom0, bottom1)
                if (bottomMax >= -200f && topMin <= viewportHeightPx + 200f) {
                    set.add(i)
                }
            } else {
                if (bottom0 >= -200f && top0 <= viewportHeightPx + 200f) {
                    set.add(i)
                }
            }
        }
        if (set.isEmpty() && sourceGeometry.cellRects.isNotEmpty()) {
            val fallbackStart = (anchor - 20).coerceAtLeast(0)
            val fallbackEnd = (anchor + 20).coerceAtMost(count - 1)
            for (i in fallbackStart..fallbackEnd) {
                if (i in sourceGeometry.cellRects.indices) set.add(i)
            }
        }
        set.sorted()
    }

    val visibleSections = remember(sourceGeometry, destGeometry, anchor, anchorViewportY, viewportHeightPx, spans) {
        val list = ArrayList<Int>()
        for (s in spans.indices) {
            val sTop = sourceGeometry.headerTops.getOrNull(s) ?: Float.NaN
            if (sTop.isNaN()) continue
            val top0 = (sTop - anchorSource.top) + anchorViewportY
            val bottom0 = top0 + headerPx
            if (destGeometry != null) {
                val dTop = destGeometry.headerTops.getOrNull(s) ?: sTop
                val top1 = if (!dTop.isNaN()) (dTop - anchorDest.top) + anchorViewportY else top0
                val bottom1 = top1 + headerPx
                val topMin = minOf(top0, top1)
                val bottomMax = maxOf(bottom0, bottom1)
                if (bottomMax >= -100f && topMin <= viewportHeightPx + 100f) {
                    list.add(s)
                }
            } else {
                if (bottom0 >= -100f && top0 <= viewportHeightPx + 100f) {
                    list.add(s)
                }
            }
        }
        list
    }

    Box(Modifier.fillMaxSize()) {
        // Section headers
        for (s in visibleSections) {
            val sTop = sourceGeometry.headerTops.getOrNull(s) ?: continue
            val dTop = destGeometry?.headerTops?.getOrNull(s)?.takeUnless { it.isNaN() } ?: sTop
            val topSrc = (sTop - anchorSource.top) + anchorViewportY
            val topDst = (dTop - anchorDest.top) + anchorViewportY
            Box(
                Modifier
                    .offset {
                        val p = progress()
                        val pan = panOffset()
                        val rubber = rubberScale()
                        val y = if (destGeometry == null) {
                            (topSrc - anchorViewportY) * rubber + anchorViewportY + pan.y
                        } else {
                            topSrc + (topDst - topSrc) * p + pan.y
                        }
                        IntOffset(0, y.roundToInt())
                    }
                    .fillMaxWidth()
                    .height(with(density) { headerPx.toDp() }),
            ) {
                headerContent?.invoke(s)
            }
        }

        // Gallery tiles
        for (index in visibleItems) {
            val source = sourceGeometry.cellRects.getOrNull(index) ?: continue
            val dest = destGeometry?.cellRects?.getOrNull(index) ?: source
            val baseWidth = (destGeometry?.let { dest.width } ?: source.width).coerceAtLeast(1f)
            val baseHeight = (destGeometry?.let { dest.height } ?: source.height).coerceAtLeast(1f)

            Box(
                Modifier
                    .offset {
                        val p = progress()
                        val pan = panOffset()
                        val rubber = rubberScale()
                        val shown = if (destGeometry == null) {
                            val topSrc = (source.top - anchorSource.top) + anchorViewportY
                            val sLeft = (source.left - anchorSource.left) * rubber + anchorSource.left + pan.x
                            val sTop = (topSrc - anchorViewportY) * rubber + anchorViewportY + pan.y
                            IntOffset(sLeft.roundToInt(), sTop.roundToInt())
                        } else {
                            val r = anchoredCellRect(
                                source = source,
                                dest = dest,
                                anchorSource = anchorSource,
                                anchorDest = anchorDest,
                                progress = p,
                                anchorViewportY = anchorViewportY,
                            )
                            IntOffset((r.left + pan.x).roundToInt(), (r.top + pan.y).roundToInt())
                        }
                        shown
                    }
                    .size(
                        width = with(density) { baseWidth.toDp() },
                        height = with(density) { baseHeight.toDp() },
                    )
                    .graphicsLayer {
                        val p = progress()
                        val rubber = rubberScale()
                        if (destGeometry == null) {
                            scaleX = rubber
                            scaleY = rubber
                            transformOrigin = TransformOrigin(0f, 0f)
                        } else {
                            val r = anchoredCellRect(
                                source = source,
                                dest = dest,
                                anchorSource = anchorSource,
                                anchorDest = anchorDest,
                                progress = p,
                                anchorViewportY = anchorViewportY,
                            )
                            scaleX = r.width / baseWidth
                            scaleY = r.height / baseHeight
                            transformOrigin = TransformOrigin(0f, 0f)
                            val corner = sourceCornerDp + (destCornerDp - sourceCornerDp) * p
                            if (corner > 0.5f) {
                                shape = RoundedCornerShape(corner.dp)
                                clip = true
                            }
                        }
                    },
            ) {
                cell(index)
            }
        }
    }
}

/**
 * Lightweight, zero-side-effect thumbnail cell specifically designed for [GridMorphOverlay].
 * Reuses Coil's memory-cached image without creating duplicate shared transitions
 * or viewer bridge coordinates.
 */
@Composable
fun MorphThumbnailCell(
    item: MediaItem?,
    modifier: Modifier = Modifier,
) {
    if (item == null) {
        Box(
            modifier = modifier
                .fillMaxSize()
                .background(gridPlaceholderColor()),
        )
        return
    }
    MediaThumbnail(
        item = item,
        modifier = modifier.fillMaxSize(),
        contentScale = ContentScale.Crop,
    )
}

