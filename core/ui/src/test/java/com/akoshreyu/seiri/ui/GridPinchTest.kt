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
import org.junit.Test

class GridPinchTest {
    @Test
    fun identityZoomStays() {
        assertEquals(100, cellDpAfterPinch(100, 1f))
    }

    @Test
    fun zoomInGrowsTheCell() {
        assertEquals(150, cellDpAfterPinch(100, 1.5f))
    }

    @Test
    fun clampsAtBothEnds() {
        assertEquals(72, cellDpAfterPinch(80, 0.5f))
        assertEquals(220, cellDpAfterPinch(200, 1.5f))
    }
}
