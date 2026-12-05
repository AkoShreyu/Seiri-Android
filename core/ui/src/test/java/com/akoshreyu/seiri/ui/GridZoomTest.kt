/*
 * Copyright (C) 2026 AkoShreyu
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.akoshreyu.seiri.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GridZoomTest {
    @Test
    fun columnLadderFollowsSmallestWidthAndTruncatesLandscape() {
        assertEquals(3, dayColumnCount(360))
        assertEquals(3, dayColumnCount(400))
        assertEquals(5, dayColumnCount(700))
        assertEquals(5, monthColumnCount(360))
        assertEquals(5, monthColumnCount(400))
        assertEquals(7, monthColumnCount(700))
        assertEquals(6, landscapeColumnCount(800, 360, 3))
        assertEquals(3, squareColumnCount(GridZoomLevel.Day, 360, 1080, 2400))
        assertEquals(6, squareColumnCount(GridZoomLevel.Day, 360, 800, 360))
    }

    @Test
    fun savedCellSizeAndAlbumColumnsMapOntoLevels() {
        assertEquals(GridZoomLevel.Day, gridLevelFromCellDp(100))
        assertEquals(GridZoomLevel.Month, gridLevelFromCellDp(72))
        assertEquals(GridZoomLevel.Comfortable, gridLevelFromCellDp(220))
        assertEquals(100, cellDpForGridLevel(GridZoomLevel.Day))
        assertNull(gridLevelForAlbumColumns(null, 360))
        assertEquals(GridZoomLevel.Comfortable, gridLevelForAlbumColumns(2, 360))
        assertEquals(GridZoomLevel.Day, gridLevelForAlbumColumns(3, 360))
        assertEquals(GridZoomLevel.Month, gridLevelForAlbumColumns(5, 360))
    }

    @Test
    fun pinchProgressHitsFullAtTheSpecScalesAndCancelsAtTwentyPercent() {
        assertEquals(0f, gridPinchProgress(1f, towardLarger = true), 0f)
        assertEquals(1f, gridPinchProgress(1.8f, towardLarger = true), 1e-4f)
        assertEquals(1f, gridPinchProgress(0.36f, towardLarger = false), 1e-4f)
        assertFalse(gridPinchCommits(0.2f))
        assertTrue(gridPinchCommits(0.21f))
        assertEquals(GridZoomLevel.Day, gridLevelNeighbour(GridZoomLevel.Month, towardLarger = true))
        assertNull(gridLevelNeighbour(GridZoomLevel.Month, towardLarger = false))
        assertEquals(GridZoomLevel.Comfortable, gridLevelNeighbour(GridZoomLevel.Day, towardLarger = true))
        assertEquals(GridZoomLevel.Month, gridLevelNeighbour(GridZoomLevel.Day, towardLarger = false))
        assertNull(gridLevelNeighbour(GridZoomLevel.Comfortable, towardLarger = true))
    }

    @Test
    fun rubberBandStaysAtOneAndShrinksPastTheEnd() {
        assertEquals(1f, gridRubberBand(1f), 1e-4f)
        assertTrue(gridRubberBand(0.5f) < 1f)
        assertTrue(gridRubberBand(1.5f) < 1f)
        assertTrue(gridRubberBand(0.2f) > 0.66f)
    }

    @Test
    fun anchorCellStaysPutWhileNeighboursMove() {
        val source = squareCellRect(4, columns = 3, cellPx = 100f, gapPx = 3f)
        val dest = squareCellRect(4, columns = 4, cellPx = 70f, gapPx = 3f)
        val neighbourSource = squareCellRect(5, columns = 3, cellPx = 100f, gapPx = 3f)
        val neighbourDest = squareCellRect(5, columns = 4, cellPx = 70f, gapPx = 3f)
        val placed = anchoredCellRect(source, dest, source, dest, progress = 0.5f, anchorViewportY = source.top - 40f)
        val expectedLeft = source.left + (dest.left - source.left) * 0.5f
        assertEquals(expectedLeft, placed.left, 1e-3f)
        assertEquals(source.top - 40f, placed.top, 1e-3f)
        val moved = anchoredCellRect(neighbourSource, neighbourDest, source, dest, progress = 1f, anchorViewportY = source.top)
        val shiftY = source.top - dest.top
        assertEquals(neighbourDest.left, moved.left, 1e-3f)
        assertEquals(neighbourDest.top + shiftY, moved.top, 1e-3f)
    }

    @Test
    fun anchoredCellRectWithViewportYInterpolatesCleanly() {
        val sAnchor = GridRect(0f, 1000f, 300f, 300f)
        val dAnchor = GridRect(0f, 800f, 500f, 500f)
        val sItem = GridRect(310f, 1000f, 300f, 300f)
        val dItem = GridRect(0f, 1310f, 500f, 500f)
        val vpY = 250f

        val at0 = anchoredCellRect(sItem, dItem, sAnchor, dAnchor, progress = 0f, anchorViewportY = vpY)
        assertEquals(310f, at0.left, 1e-3f)
        assertEquals(250f, at0.top, 1e-3f)
        assertEquals(300f, at0.width, 1e-3f)

        val at1 = anchoredCellRect(sItem, dItem, sAnchor, dAnchor, progress = 1f, anchorViewportY = vpY)
        assertEquals(0f, at1.left, 1e-3f)
        assertEquals(250f + 510f, at1.top, 1e-3f)
        assertEquals(500f, at1.width, 1e-3f)
    }

    @Test
    fun edgeScrollIsZeroInTheMiddleAndFullAtTheOuterEdge() {
        assertEquals(0f, edgeAutoScrollPxPerSec(100f, 800f, 56f, 600f), 0f)
        assertEquals(-600f, edgeAutoScrollPxPerSec(0f, 800f, 56f, 600f), 1e-3f)
        assertEquals(600f, edgeAutoScrollPxPerSec(800f, 800f, 56f, 600f), 1e-3f)
        assertEquals(-300f, edgeAutoScrollPxPerSec(28f, 800f, 56f, 600f), 1e-3f)
    }

    @Test
    fun squareHitSkipsTheGutterAndScrollOffsetPlacesTheTop() {
        assertEquals(0, squareIndexAt(50f, 50f, columns = 3, cellPx = 100f, gapPx = 3f, count = 9))
        assertNull(squareIndexAt(101f, 50f, columns = 3, cellPx = 100f, gapPx = 3f, count = 9))
        assertEquals(1, squareIndexAt(110f, 50f, columns = 3, cellPx = 100f, gapPx = 3f, count = 9))
        assertEquals(4, squareIndexAt(110f, 150f, columns = 3, cellPx = 100f, gapPx = 3f, count = 9))
        assertNull(squareIndexAt(50f, 101f, columns = 3, cellPx = 100f, gapPx = 3f, count = 9))
        assertEquals(-200, scrollOffsetForViewportTop(200f))
        assertEquals(10, scrollOffsetForViewportTop(-10f))
    }

    @Test
    fun spanIsTwiceTheMeanDistanceFromTheCentroid() {
        val span = pointerSpan(listOf(0f to 0f, 10f to 0f))
        assertEquals(10f, span, 1e-3f)
    }

    @Test
    fun anchoredCellRectPinsAnchorAndTransitionsFluidly() {
        val sAnchor = GridRect(left = 0f, top = 200f, width = 350f, height = 350f)
        val dAnchor = GridRect(left = 0f, top = 100f, width = 210f, height = 210f)
        val vpY = 150f

        // Progress 0: anchor matches anchorViewportY and source width/height
        val at0 = anchoredCellRect(sAnchor, dAnchor, sAnchor, dAnchor, progress = 0f, anchorViewportY = vpY)
        assertEquals(0f, at0.left, 1e-3f)
        assertEquals(vpY, at0.top, 1e-3f)
        assertEquals(350f, at0.width, 1e-3f)
        assertEquals(350f, at0.height, 1e-3f)

        // Progress 1: anchor still pinned at anchorViewportY and dest width/height
        val at1 = anchoredCellRect(sAnchor, dAnchor, sAnchor, dAnchor, progress = 1f, anchorViewportY = vpY)
        assertEquals(0f, at1.left, 1e-3f)
        assertEquals(vpY, at1.top, 1e-3f)
        assertEquals(210f, at1.width, 1e-3f)
        assertEquals(210f, at1.height, 1e-3f)

        // Midpoint
        val atMid = anchoredCellRect(sAnchor, dAnchor, sAnchor, dAnchor, progress = 0.5f, anchorViewportY = vpY)
        assertEquals(vpY, atMid.top, 1e-3f)
        assertEquals(280f, atMid.width, 1e-3f)
    }

    @Test
    fun pinchOpenSelectionRespectsSamePicMovementAndRandomTieBreak() {
        // Same picture under both fingers always picks it even if one finger moves more.
        assertEquals(
            7,
            selectPinchOpenMediaIndex(
                firstHit = 7,
                firstMovePx = 1f,
                secondHit = 7,
                secondMovePx = 90f,
            ),
        )
        // Two different pictures: finger with greater movement wins immediately.
        assertEquals(
            12,
            selectPinchOpenMediaIndex(
                firstHit = 4,
                firstMovePx = 12f,
                secondHit = 12,
                secondMovePx = 40f,
            ),
        )
        assertEquals(
            4,
            selectPinchOpenMediaIndex(
                firstHit = 4,
                firstMovePx = 42f,
                secondHit = 12,
                secondMovePx = 8f,
            ),
        )
        // Tied movement chooses randomly between the two finger pics.
        assertEquals(
            4,
            selectPinchOpenMediaIndex(
                firstHit = 4,
                firstMovePx = 10f,
                secondHit = 12,
                secondMovePx = 11f,
                tieSlopPx = 2f,
                randomChoice = { true },
            ),
        )
        assertEquals(
            12,
            selectPinchOpenMediaIndex(
                firstHit = 4,
                firstMovePx = 10f,
                secondHit = 12,
                secondMovePx = 11f,
                tieSlopPx = 2f,
                randomChoice = { false },
            ),
        )
        // Single hit wins immediately over header/gap miss; fallback nearest handles double miss.
        assertEquals(9, selectPinchOpenMediaIndex(firstHit = null, firstMovePx = 5f, secondHit = 9, secondMovePx = 1f))
        assertEquals(
            3,
            selectPinchOpenMediaIndex(
                firstHit = null,
                firstMovePx = 20f,
                secondHit = null,
                secondMovePx = 5f,
                fallbackFirstNearest = 3,
                fallbackSecondNearest = 8,
            ),
        )
    }

    @Test
    fun verticalGiveDampsAndBoundsWhileSlotPositionAvoidsNegativeOffsets() {
        val maxGive = 18f
        assertEquals(0f, dampPinchVerticalGive(0f, maxGive), 1e-4f)
        assertTrue(dampPinchVerticalGive(500f, maxGive) < maxGive)
        assertTrue(dampPinchVerticalGive(500f, maxGive) > 0f)
        assertTrue(dampPinchVerticalGive(-500f, maxGive) > -maxGive)

        // Header at 0 (48px), 3 items at 52px, header at 400px, 2 items at 452px
        val slotTops = listOf(0f, 52f, 52f, 52f, 400f, 452f, 452f)
        assertEquals(0 to 0, slotPositionForScrollY(slotTops, 0f))
        assertEquals(0 to 0, slotPositionForScrollY(slotTops, -25f))
        assertEquals(1 to 28, slotPositionForScrollY(slotTops, 80f))
        assertEquals(4 to 10, slotPositionForScrollY(slotTops, 410f))
        assertEquals(5 to 0, slotPositionForScrollY(slotTops, 452f))
    }
}
