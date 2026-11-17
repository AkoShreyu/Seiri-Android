/*
 * Copyright (C) 2026 AkoShreyu
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.akoshreyu.seiri.ui

import androidx.compose.ui.geometry.Offset
import org.junit.Assert.assertEquals
import org.junit.Test

class GridDragMathTest {
    @Test
    fun layoutShiftUnderAStillFingerIsNotMovement() {
        val origin = Offset(40f, 300f)
        val originRoot = Offset(0f, 200f)
        val shiftedRoot = Offset(0f, 326f)
        val shiftedLocal = Offset(40f, 174f)
        val adjusted = pointerAdjustedForLayoutShift(shiftedLocal, shiftedRoot, originRoot)
        assertEquals(origin.x, adjusted.x, 0f)
        assertEquals(origin.y, adjusted.y, 0f)
    }

    @Test
    fun realFingerMovementSurvivesTheSameShift() {
        val originRoot = Offset(0f, 200f)
        val shiftedRoot = Offset(0f, 326f)
        val moved = Offset(40f, 174f + 80f)
        val adjusted = pointerAdjustedForLayoutShift(moved, shiftedRoot, originRoot)
        assertEquals(300f + 80f, adjusted.y, 0f)
    }
}
