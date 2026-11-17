/*
 * Copyright (C) 2026 AkoShreyu
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.akoshreyu.seiri.ui.justified

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.paging.PagingData
import androidx.paging.compose.LazyPagingItems
import androidx.paging.compose.collectAsLazyPagingItems
import com.akoshreyu.seiri.data.MediaItem
import kotlinx.coroutines.flow.flowOf

/**
 * Comfortable rows for a paged photo list. The parent must bound the height.
 * [onLayout] receives pixel geometry after each composition; [JustifiedLayout.rowAtY]
 * is measured from the top of the first row and does not include [contentPadding].
 * A null page is packed as a square until its aspect arrives.
 */
@Composable
fun <T : Any> JustifiedPagingRows(
    pages: LazyPagingItems<T>,
    aspectOf: (T) -> Float,
    modifier: Modifier = Modifier,
    gap: Dp = ComfortableRows.GAP_DP.dp,
    targetRowHeight: Dp = ComfortableRows.TARGET_ROW_HEIGHT_DP.dp,
    minRowHeight: Dp = ComfortableRows.MIN_ROW_HEIGHT_DP.dp,
    maxRowHeight: Dp = ComfortableRows.MAX_ROW_HEIGHT_DP.dp,
    minHorizontalGap: Dp = ComfortableRows.MIN_HORIZONTAL_GAP_DP.dp,
    contentPadding: PaddingValues = PaddingValues(0.dp),
    state: LazyListState = rememberLazyListState(),
    onLayout: (JustifiedLayout) -> Unit = {},
    cell: @Composable (item: T?, index: Int) -> Unit,
) {
    val density = LocalDensity.current
    val direction = LocalLayoutDirection.current
    BoxWithConstraints(modifier) {
        val startPad = with(density) { contentPadding.calculateStartPadding(direction).roundToPx() }
        val endPad = with(density) { contentPadding.calculateEndPadding(direction).roundToPx() }
        val widthPx = (constraints.maxWidth - startPad - endPad).coerceAtLeast(0)
        val gapPx = with(density) { gap.roundToPx() }
        val targetPx = with(density) { targetRowHeight.roundToPx() }
        val minPx = with(density) { minRowHeight.roundToPx() }
        val maxPx = with(density) { maxRowHeight.roundToPx() }
        val slopPx = with(density) { minHorizontalGap.roundToPx() }
        val count = pages.itemCount
        val snapshot = pages.itemSnapshotList
        val aspects = remember(count, snapshot, aspectOf) {
            List(count) { index ->
                val item = snapshot.getOrNull(index) ?: return@List 1f
                val raw = aspectOf(item)
                if (raw.isFinite() && raw > 0f) raw else 1f
            }
        }
        val layout = remember(aspects, widthPx, gapPx, targetPx, minPx, maxPx, slopPx) {
            packJustifiedRows(aspects, widthPx, gapPx, targetPx, minPx, maxPx, slopPx)
        }
        SideEffect { onLayout(layout) }
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            state = state,
            contentPadding = contentPadding,
            verticalArrangement = Arrangement.spacedBy(gap),
        ) {
            items(
                count = layout.rows.size,
                key = { rowIndex -> layout.rows[rowIndex].firstItem },
            ) { rowIndex ->
                val row = layout.rows[rowIndex]
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(with(density) { row.height.toDp() }),
                ) {
                    for (index in row.firstItem..row.lastItem) {
                        val placement = layout.placements[index]
                        Box(
                            Modifier
                                .offset { IntOffset(placement.x, 0) }
                                .size(
                                    with(density) { placement.width.toDp() },
                                    with(density) { placement.height.toDp() },
                                ),
                        ) {
                            cell(pages[index], index)
                        }
                    }
                }
            }
        }
    }
}

@Preview(showBackground = true, widthDp = 360, heightDp = 640)
@Composable
private fun JustifiedPagingRowsPreview() {
    val items = remember {
        listOf(
            previewPhoto(0, 3000, 2000),
            previewPhoto(1, 4000, 3000),
            previewPhoto(2, 3000, 4000),
            previewPhoto(3, 2000, 3000),
            previewPhoto(4, 5000, 1500),
            previewPhoto(5, 3000, 3000),
            previewPhoto(6, 1800, 3000),
            previewPhoto(7, 4000, 2200),
        )
    }
    val pages = remember { flowOf(PagingData.from(items)) }.collectAsLazyPagingItems()
    JustifiedPagingRows(
        pages = pages,
        aspectOf = { it.comfortableAspect() },
        modifier = Modifier.fillMaxSize(),
        gap = ComfortableRows.GAP_DP.dp,
    ) { _, index ->
        val color = if (index % 2 == 0) Color(0xFFDADCE0) else Color(0xFFBDC1C6)
        Box(Modifier.fillMaxSize().background(color))
    }
}

private fun previewPhoto(id: Long, width: Int, height: Int) = MediaItem(
    id = id,
    path = "/$id.jpg",
    displayName = "$id.jpg",
    mimeType = "image/jpeg",
    dateTakenMillis = 0L,
    dateModifiedMillis = 0L,
    durationMillis = 0L,
    isFavorite = false,
    isTrashed = false,
    contentUri = "content://$id",
    width = width,
    height = height,
)
