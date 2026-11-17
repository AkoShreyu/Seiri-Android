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
    fun tapOnTheLastIdLeavesSelection() {
        val cleared = ItemSelection().longPress(1L).tap(2L).tap(1L).tap(2L)
        assertEquals(ItemSelection(), cleared)
        assertFalse(cleared.active)
    }

    @Test
    fun dragKeepsEarlierPicksAndDropsOnlyThisGesture() {
        val before = ItemSelection(active = true, ids = setOf(1L))
        val dragging = before.longPress(3L)
        val order = listOf(1L, 2L, 3L, 4L, 5L)
        val extended = dragging.dragTo(order, 5L)
        assertEquals(setOf(1L, 3L, 4L, 5L), extended.ids)
        val pulledBack = extended.dragTo(order, 3L)
        assertEquals(setOf(1L, 3L), pulledBack.ids)
        val ended = pulledBack.endDrag()
        assertEquals(setOf(1L, 3L), ended.ids)
        assertEquals(null, ended.anchorId)
    }

    @Test
    fun pruneDropsIdsMissingFromTheLibraryAndKeepsNewOnes() {
        val selected = ItemSelection().longPress(1L).tap(2L).tap(3L)
        val pruned = selected.pruneAbsent(checked = setOf(1L, 2L), stillPresent = setOf(1L))
        assertEquals(setOf(1L, 3L), pruned.ids)
        assertTrue(pruned.active)
        val cleared = pruned.pruneAbsent(setOf(1L, 3L), emptySet())
        assertEquals(ItemSelection(), cleared)
        assertEquals(selected, selected.pruneAbsent(setOf(1L, 2L, 3L), setOf(1L, 2L, 3L)))
    }

    @Test
    fun selectAddsIdsThatAreNotOnScreen() {
        val selected = ItemSelection().longPress(1L).select(setOf(8L, 9L))
        assertEquals(setOf(1L, 8L, 9L), selected.ids)
        assertEquals(selected, selected.select(emptySet()))
    }

    @Test
    fun albumLongPressStartsSelectionAndTapToggles() {
        val started = AlbumSelection().longPress("/albums/a")
        assertTrue(started.active)
        assertEquals(setOf("/albums/a"), started.paths)
        val added = started.tap("/albums/b")
        assertEquals(setOf("/albums/a", "/albums/b"), added.paths)
        val removed = added.tap("/albums/a")
        assertEquals(setOf("/albums/b"), removed.paths)
        assertTrue(removed.active)
    }

    @Test
    fun albumTapDoesNothingUntilLongPress() {
        val idle = AlbumSelection().tap("/albums/a")
        assertFalse(idle.active)
        assertTrue(idle.paths.isEmpty())
    }

    @Test
    fun albumTapOnTheLastPathLeavesSelection() {
        val cleared = AlbumSelection().longPress("/albums/a").tap("/albums/a")
        assertEquals(AlbumSelection(), cleared)
        assertFalse(cleared.active)
    }

    @Test
    fun albumClearDropsTheModeAndThePaths() {
        val cleared = AlbumSelection().longPress("/albums/a").tap("/albums/b").clear()
        assertEquals(AlbumSelection(), cleared)
    }
}
