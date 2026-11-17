/*
 * Copyright (C) 2026 AkoShreyu
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.akoshreyu.seiri.ui.justified

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class JustifiedRowsTest {
    @Test
    fun emptyInputHasNoRows() {
        val layout = packJustifiedRows(emptyList(), 360)
        assertTrue(layout.rows.isEmpty())
        assertTrue(layout.placements.isEmpty())
        assertEquals(0, layout.contentHeight)
        assertNull(layout.rowAtY(0))
        assertNull(layout.rowAtY(0f))
        assertNull(layout.rowOfItem(0))
    }

    @Test
    fun nonPositiveWidthIsEmpty() {
        assertTrue(packJustifiedRows(listOf(1f), 0).rows.isEmpty())
        assertTrue(packJustifiedRows(listOf(1f), -20).rows.isEmpty())
    }

    @Test
    fun unknownAspectIsSquare() {
        assertEquals(1f, aspectRatioOf(0, 0))
        assertEquals(1f, aspectRatioOf(-4, 100))
        assertEquals(1f, aspectRatioOf(100, 0))
        assertEquals(1920f / 1080f, aspectRatioOf(1920, 1080), 0f)
        val layout = packJustifiedRows(listOf(Float.NaN, Float.NEGATIVE_INFINITY, 0f), 360)
        val squares = packJustifiedRows(listOf(1f, 1f, 1f), 360)
        assertEquals(squares.placements, layout.placements)
    }

    @Test
    fun singleSquareStaysAtTheTargetAndDoesNotStretch() {
        val layout = packJustifiedRows(listOf(1f), 360)
        assertEquals(1, layout.rows.size)
        val photo = layout.placements.single()
        assertEquals(0, photo.x)
        assertEquals(0, photo.y)
        assertEquals(220, photo.width)
        assertEquals(220, photo.height)
        assertEquals(220, layout.contentHeight)
        assertTrue(photo.x + photo.width < 360)
    }

    @Test
    fun singlePortraitKeepsItsAspectAtTheTargetHeight() {
        val layout = packJustifiedRows(listOf(0.75f), 360)
        val photo = layout.placements.single()
        assertEquals(220, photo.height)
        assertEquals(165, photo.width)
        assertEquals(0, photo.x)
    }

    @Test
    fun twoSquaresFillOneRow() {
        val layout = packJustifiedRows(listOf(1f, 1f), 360)
        assertEquals(1, layout.rows.size)
        assertEquals(179, layout.rows.single().height)
        assertEquals(360, rightEdge(layout, layout.rows.single()))
        assertEquals(179, layout.placements[0].width)
        assertEquals(178, layout.placements[1].width)
        assertEquals(3, layout.placements[1].x - layout.placements[0].width)
    }

    @Test
    fun threeSquaresLeaveTheLastPhotoAtTheTarget() {
        val layout = packJustifiedRows(listOf(1f, 1f, 1f), 360)
        assertEquals(2, layout.rows.size)
        assertEquals(179, layout.rows[0].height)
        assertEquals(360, rightEdge(layout, layout.rows[0]))
        val tail = layout.placements[2]
        assertEquals(1, tail.row)
        assertEquals(0, tail.x)
        assertEquals(182, tail.y)
        assertEquals(220, tail.width)
        assertEquals(220, tail.height)
        assertEquals(402, layout.contentHeight)
        assertTrue(tail.x + tail.width < 360)
    }

    @Test
    fun portraitsShareARowInsideTheClamp() {
        val layout = packJustifiedRows(listOf(0.75f, 0.75f, 0.75f), 360)
        assertEquals(238, layout.rows[0].height)
        assertTrue(layout.rows[0].height in 165..275)
        assertEquals(360, rightEdge(layout, layout.rows[0]))
        assertEquals(0, layout.rows[0].firstItem)
        assertEquals(1, layout.rows[0].lastItem)
        assertEquals(220, layout.placements[2].height)
        assertEquals(165, layout.placements[2].width)
    }

    @Test
    fun panoramaClampsToTheMinimumAndFillsTheWidth() {
        val layout = packJustifiedRows(listOf(4f), 360)
        val photo = layout.placements.single()
        assertEquals(165, photo.height)
        assertEquals(360, photo.width)
        assertEquals(165, layout.contentHeight)
    }

    @Test
    fun panoramasEachTakeTheirOwnRow() {
        val layout = packJustifiedRows(listOf(4f, 4f), 360)
        assertEquals(2, layout.rows.size)
        assertEquals(165, layout.rows[0].height)
        assertEquals(165, layout.rows[1].height)
        assertEquals(360, rightEdge(layout, layout.rows[0]))
        assertEquals(360, rightEdge(layout, layout.rows[1]))
        assertEquals(333, layout.contentHeight)
        assertEquals(168, layout.rows[1].y)
    }

    @Test
    fun widerContainerPrefersTheCountCloserToTheTarget() {
        val layout = packJustifiedRows(List(5) { 1f }, 1000)
        assertEquals(1, layout.rows.size)
        assertEquals(198, layout.rows.single().height)
        assertEquals(1000, rightEdge(layout, layout.rows.single()))
        assertEquals(5, layout.placements.size)
    }

    @Test
    fun gapIsPartOfTheFilledWidth() {
        val layout = packJustifiedRows(listOf(1f, 1f), 400, gap = 4)
        val row = layout.rows.single()
        assertEquals(400, rightEdge(layout, row))
        assertEquals(4, layout.placements[1].x - (layout.placements[0].x + layout.placements[0].width))
    }

    @Test
    fun lastRowStretchesWhenItIsWithinTheHorizontalSlop() {
        val natural = packJustifiedRows(listOf(1f), 360, minHorizontalGap = 48)
        assertEquals(220, natural.placements.single().width)
        val stretched = packJustifiedRows(listOf(1f), 360, minHorizontalGap = 141)
        assertEquals(360, stretched.placements.single().width)
        assertEquals(220, stretched.placements.single().height)
        val stillShort = packJustifiedRows(listOf(1f), 360, minHorizontalGap = 140)
        assertEquals(220, stillShort.placements.single().width)
    }

    @Test
    fun aFullRowStaysPutWhenTheNextPhotoCannotJoin() {
        val two = packJustifiedRows(listOf(1f, 1f), 360)
        val three = packJustifiedRows(listOf(1f, 1f, 1f), 360)
        assertEquals(two.placements, three.placements.take(2))
    }

    @Test
    fun appendingDoesNotMoveClosedRows() {
        for (width in intArrayOf(360, 400, 800, 1080)) {
            val all = sample(80)
            val before = packJustifiedRows(all.take(50), width)
            val after = packJustifiedRows(all, width)
            val stableUntil = before.rows.last().firstItem
            for (index in 0 until stableUntil) {
                assertEquals(before.placements[index], after.placements[index])
            }
        }
    }

    @Test
    fun packingTwiceIsTheSameLayout() {
        val aspects = sample(40)
        assertEquals(packJustifiedRows(aspects, 390), packJustifiedRows(aspects, 390))
    }

    @Test
    fun mixedPhotosStayInsideTheWidthAndTheHeightClamp() {
        for (width in intArrayOf(320, 360, 480, 720, 1000)) {
            val aspects = sample(60)
            assertGeometry(aspects, width)
            assertLookups(packJustifiedRows(aspects, width))
        }
    }

    @Test
    fun mediaItemAspectUsesWidthAndHeight() {
        val square = previewLike(1, 1).comfortableAspect()
        val missing = previewLike(0, 0).comfortableAspect()
        assertEquals(1f, square, 0f)
        assertEquals(1f, missing, 0f)
        assertEquals(2f, previewLike(200, 100).comfortableAspect(), 0f)
    }

    private fun assertGeometry(aspects: List<Float>, width: Int, gap: Int = ComfortableRows.GAP_DP) {
        val layout = packJustifiedRows(aspects, width, gap = gap)
        assertEquals(aspects.size, layout.placements.size)
        assertEquals(width, layout.availableWidth)
        var y = 0
        for (row in layout.rows) {
            assertEquals(y, row.y)
            assertTrue(row.height in ComfortableRows.MIN_ROW_HEIGHT_DP..ComfortableRows.MAX_ROW_HEIGHT_DP)
            val items = (row.firstItem..row.lastItem).map { layout.placements[it] }
            assertEquals(0, items.first().x)
            var cursor = 0
            for ((offset, placement) in items.withIndex()) {
                assertEquals(cursor, placement.x)
                assertTrue(placement.width > 0)
                assertEquals(row.height, placement.height)
                assertEquals(row.y, placement.y)
                cursor += placement.width
                if (offset < items.lastIndex) cursor += gap
            }
            assertTrue(cursor <= width)
            if (row.index < layout.rows.lastIndex) assertEquals(width, cursor)
            y += row.height
            if (row.index < layout.rows.lastIndex) y += gap
        }
        assertEquals(layout.rows.lastOrNull()?.bottom ?: 0, layout.contentHeight)
    }

    private fun assertLookups(layout: JustifiedLayout) {
        for (row in layout.rows) {
            for (index in row.firstItem..row.lastItem) {
                assertEquals(row, layout.rowOfItem(index))
            }
            assertEquals(row, layout.rowAtY(row.y))
            assertEquals(row, layout.rowAtY(row.y + row.height / 2))
            assertEquals(row, layout.rowAtY(row.y.toFloat() + 0.9f))
            val next = layout.rows.getOrNull(row.index + 1)
            if (next != null) {
                assertEquals(next, layout.rowAtY(row.bottom))
            } else {
                assertEquals(row, layout.rowAtY(row.bottom))
                assertEquals(row, layout.rowAtY(row.bottom + 80))
            }
        }
        if (layout.rows.isNotEmpty()) assertEquals(layout.rows.first(), layout.rowAtY(-4))
        assertNull(layout.rowOfItem(-1))
        assertNull(layout.rowOfItem(layout.placements.size))
    }

    private fun rightEdge(layout: JustifiedLayout, row: JustifiedRow): Int {
        val last = layout.placements[row.lastItem]
        return last.x + last.width
    }

    private fun sample(count: Int): List<Float> {
        var state = 17
        return List(count) {
            state = (state * 1103515245 + 12345) and 0x7fffffff
            if (state % 19 == 0) {
                4.5f
            } else {
                when (state % 6) {
                    0 -> 0.66f
                    1 -> 0.75f
                    2 -> 1f
                    3 -> 1.33f
                    4 -> 1.5f
                    else -> 2.2f
                }
            }
        }
    }

    private fun previewLike(width: Int, height: Int) = com.akoshreyu.seiri.data.MediaItem(
        id = 1L,
        path = "/1.jpg",
        displayName = "1.jpg",
        mimeType = "image/jpeg",
        dateTakenMillis = 0L,
        dateModifiedMillis = 0L,
        durationMillis = 0L,
        isFavorite = false,
        isTrashed = false,
        contentUri = "content://1",
        width = width,
        height = height,
    )
}
