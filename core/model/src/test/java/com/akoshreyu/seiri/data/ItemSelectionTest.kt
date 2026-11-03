/*
 * Copyright (C) 2026 AkoShreyu
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.akoshreyu.seiri.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ItemSelectionTest {
    @Test
    fun longPressStartsSelectionAndTapToggles() {
        val started = ItemSelection().longPress(1L)
        assertTrue(started.active)
        assertEquals(setOf(1L), started.ids)
        val added = started.tap(2L)
        assertEquals(setOf(1L, 2L), added.ids)
        val removed = added.tap(1L)
        assertEquals(setOf(2L), removed.ids)
        assertTrue(removed.active)
    }

    @Test
    fun tapDoesNothingUntilLongPress() {
        val idle = ItemSelection().tap(4L)
        assertFalse(idle.active)
        assertTrue(idle.ids.isEmpty())
    }

    @Test
    fun clearDropsTheModeAndTheIds() {
        val cleared = ItemSelection().longPress(1L).tap(2L).clear()
        assertEquals(ItemSelection(), cleared)
    }

    @Test
    fun selectAddsIdsThatAreNotOnScreen() {
        val selected = ItemSelection().longPress(1L).select(setOf(8L, 9L))
        assertEquals(setOf(1L, 8L, 9L), selected.ids)
        assertEquals(selected, selected.select(emptySet()))
    }
}
