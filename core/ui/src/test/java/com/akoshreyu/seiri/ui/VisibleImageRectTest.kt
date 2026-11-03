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
import org.junit.Assert.assertTrue
import org.junit.Test

class VisibleImageRectTest {
    @Test
    fun landscapeFitIsCenteredAndSmallerThanThePage() {
        val rect = visibleImageRect(1080f, 2400f, 2000f, 1000f)
        assertEquals(1080f, rect.width, 0.01f)
        assertEquals(540f, rect.height, 0.01f)
        assertEquals(0f, rect.left, 0.01f)
        assertEquals(930f, rect.top, 0.01f)
        assertTrue(rect.width * rect.height < 1080f * 2400f)
    }

    @Test
    fun matchingAspectFillsTheContainer() {
        val rect = visibleImageRect(400f, 400f, 1000f, 1000f)
        assertEquals(0f, rect.left, 0.01f)
        assertEquals(0f, rect.top, 0.01f)
        assertEquals(400f, rect.width, 0.01f)
        assertEquals(400f, rect.height, 0.01f)
    }

    @Test
    fun zoomAndPanStayInsideTheContainer() {
        val rect = visibleImageRect(1080f, 2400f, 2000f, 1000f, userScale = 2f, panX = 40f, panY = -30f)
        assertEquals(0f, rect.left, 0.01f)
        assertEquals(630f, rect.top, 0.01f)
        assertEquals(1080f, rect.width, 0.01f)
        assertEquals(1080f, rect.height, 0.01f)
        assertTrue(rect.right <= 1080f)
        assertTrue(rect.bottom <= 2400f)
        assertTrue(rect.unclippedWidth > rect.width)
        val unpanned = visibleImageRect(1080f, 2400f, 2000f, 1000f, userScale = 2f)
        assertTrue(rect.top != unpanned.top)
    }

    @Test
    fun portraitFitDoesNotGrowPastTheFittedWidth() {
        val rect = visibleImageRect(1080f, 2400f, 1000f, 2000f)
        assertEquals(1080f, rect.width, 0.01f)
        assertEquals(2160f, rect.height, 0.01f)
        assertTrue(rect.width <= 1080f)
        assertTrue(rect.height < 2400f)
    }
}
