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

class RevealScrollTest {
    @Test
    fun visibleRowDoesNotScroll() {
        assertEquals(RevealMotion.Stay, motion(targetIndex = 6))
    }

    @Test
    fun rowAboveAlignsToTheStart() {
        assertEquals(RevealMotion.AlignToStart(4), motion(targetIndex = 4))
    }

    @Test
    fun rowBelowScrollsByTheOverflow() {
        val motion = motion(
            targetIndex = 8,
            targetTopPx = 300,
            targetBottomPx = 400,
        )
        assertEquals(RevealMotion.ScrollBy(100), motion)
    }

    @Test
    fun theSameIdScrollsOnce() {
        val gate = RevealGate()
        assertEquals(true, gate.allow(7L))
        assertEquals(false, gate.allow(7L))
        assertEquals(true, gate.allow(8L))
    }

    private fun motion(
        targetIndex: Int,
        targetTopPx: Int? = null,
        targetBottomPx: Int? = null,
    ) = revealMotion(
        targetIndex = targetIndex,
        firstVisibleIndex = 5,
        lastVisibleIndex = 7,
        columns = 1,
        rowStridePx = 100,
        targetTopPx = targetTopPx,
        targetBottomPx = targetBottomPx,
        viewportStartPx = 0,
        viewportEndPx = 300,
    )
}
