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
import androidx.compose.foundation.clickable
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.click
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Album grids put [photoDragSelect] on the parent of a spanned lazy grid.
 * A long-press must select the cell under the finger, not fall through as a click.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w360dp-h640dp-mdpi")
class GridDragSelectTest {
    @get:Rule
    val rule = createComposeRule()

    @Test
    fun longPressOnParentSelectsTheSpannedGridCell() {
        var selected by mutableStateOf<Long?>(null)
        var opened by mutableStateOf<Long?>(null)
        rule.setContent {
            val density = LocalDensity.current
            val gridState = rememberLazyGridState()
            var width by remember { mutableFloatStateOf(0f) }
            val gapPx = with(density) { GridZoomMotion.GUTTER_DP.dp.toPx() }
            val headerPx = with(density) { GridHeaderMotion.HEIGHT_DP.dp.toPx() }
            val ids = listOf(1L, 2L, 3L, 4L, 5L)
            val spans = sectionSpans(List(ids.size) { 1L })
            val geometry = layoutSquareSections(
                spans,
                columns = 4,
                cellPx = squareCellSize(width, 4, gapPx),
                gapPx = gapPx,
                headerPx = headerPx,
            )
            Box(
                Modifier
                    .fillMaxSize()
                    .onSizeChanged { width = it.width.toFloat() }
                    .gridLevelPinch(
                        enabled = true,
                        canGoLarger = true,
                        canGoSmaller = true,
                        onFrame = {},
                        onCommit = {},
                    )
                    .photoDragSelect(
                        itemAt = { position ->
                            val hit = gridState.layoutInfo.visibleItemsInfo.firstOrNull { info ->
                                position.x >= info.offset.x &&
                                    position.x < info.offset.x + info.size.width &&
                                    position.y >= info.offset.y &&
                                    position.y < info.offset.y + info.size.height
                            } ?: return@photoDragSelect null
                            val slot = geometry.slots.getOrNull(hit.index) as? GridSlot.Cell ?: return@photoDragSelect null
                            ids.getOrNull(slot.mediaIndex)
                        },
                        viewportHeightPx = { 640f },
                        scrollBy = { gridState.scrollBy(it) },
                        onLongPress = { selected = it },
                        onMove = {},
                        onEnd = {},
                    ),
            ) {
                Box(Modifier.fillMaxSize().graphicsLayer { }) {
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(4),
                        state = gridState,
                        modifier = Modifier.fillMaxSize(),
                        horizontalArrangement = Arrangement.spacedBy(GridZoomMotion.GUTTER_DP.dp),
                        verticalArrangement = Arrangement.spacedBy(GridZoomMotion.GUTTER_DP.dp),
                    ) {
                        items(
                            count = geometry.slots.size,
                            span = { index ->
                                if (geometry.slots[index] is GridSlot.Header) {
                                    GridItemSpan(maxLineSpan)
                                } else {
                                    GridItemSpan(1)
                                }
                            },
                        ) { index ->
                            when (val slot = geometry.slots[index]) {
                                is GridSlot.Header -> Box(
                                    Modifier.fillMaxWidth().height(GridHeaderMotion.HEIGHT_DP.dp).testTag("header"),
                                )
                                is GridSlot.Cell -> Box(
                                    Modifier
                                        .aspectRatio(1f)
                                        .background(Color.Red)
                                        .testTag("cell-${ids[slot.mediaIndex]}")
                                        .clickable { opened = ids[slot.mediaIndex] },
                                )
                                is GridSlot.Row -> Unit
                            }
                        }
                    }
                }
            }
        }
        rule.onNodeWithTag("cell-1").performTouchInput { longClick() }
        assertEquals(1L, selected)
        assertEquals(null, opened)
    }

    @Test
    fun hiddenScrubberLeavesTheRightEdgeClickable() {
        var clicks = 0
        rule.setContent {
            Box(
                Modifier
                    .fillMaxSize()
                    .testTag("grid")
                    .clickable { clicks += 1 },
            ) {
                DateScrubber(
                    visible = false,
                    dragging = false,
                    fraction = 0.9f,
                    bubble = null,
                    onDragStart = {},
                    onDrag = {},
                    onDragEnd = {},
                )
            }
        }
        rule.onNodeWithTag("grid").performTouchInput {
            click(Offset(width - 8f, height / 2f))
        }
        assertEquals(1, clicks)
    }

    @Test
    fun visibleScrubberOnlyCoversTheThumb() {
        var clicks = 0
        rule.setContent {
            Box(
                Modifier
                    .fillMaxSize()
                    .testTag("grid")
                    .clickable { clicks += 1 },
            ) {
                DateScrubber(
                    visible = true,
                    dragging = false,
                    fraction = 0f,
                    bubble = null,
                    onDragStart = {},
                    onDrag = {},
                    onDragEnd = {},
                )
            }
        }
        rule.onNodeWithTag("grid").performTouchInput {
            click(Offset(width - 8f, height - 20f))
        }
        assertEquals(1, clicks)
    }

    @Test
    fun visibleScrubberDragsDownAndUp() {
        var dragging by mutableStateOf(false)
        var fraction by mutableStateOf(0f)
        var startCount = 0
        var endCount = 0
        rule.setContent {
            Box(Modifier.fillMaxSize().testTag("grid")) {
                DateScrubber(
                    visible = true,
                    dragging = dragging,
                    fraction = { fraction },
                    bubble = "Nov 2026",
                    onDragStart = {
                        dragging = true
                        fraction = it
                        startCount += 1
                    },
                    onDrag = { fraction = it },
                    onDragEnd = {
                        dragging = false
                        endCount += 1
                    },
                )
            }
        }
        rule.onNodeWithTag("grid").performTouchInput {
            down(Offset(width - 12f, 24f))
            moveBy(Offset(0f, height * 0.5f))
            up()
        }
        assertEquals(1, startCount)
        assertEquals(1, endCount)
        assertTrue(fraction > 0.3f)
    }
}
