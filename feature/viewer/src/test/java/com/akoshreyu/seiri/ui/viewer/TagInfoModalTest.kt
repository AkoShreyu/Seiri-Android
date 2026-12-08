/*
 * Copyright (C) 2026 AkoShreyu
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.akoshreyu.seiri.ui.viewer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TagInfoModalTest {
    @Test
    fun newCandidateShowsWhenQueryNotExactMatchInOwnedStagedExistingOrDb() {
        val candidate = resolveNewTagCandidate(
            rawQuery = "ga",
            ownedTags = emptySet(),
            stagedTags = emptySet(),
            existingNames = setOf("ganyu (genshin impact)"),
            referenceNames = setOf("gawr gura"),
        )
        assertEquals("ga", candidate)
    }

    @Test
    fun tagDeleteUndoIsShownByTheViewerNotTheSheet() {
        assertEquals(TagUndoHost.Viewer, tagUndoHost(TagSheetEvent.Deleted("solo", "old")))
        assertEquals(TagUndoHost.Sheet, tagUndoHost(TagSheetEvent.Conflict))
        assertEquals(TagUndoHost.Sheet, tagUndoHost(TagSheetEvent.WriteFailed))
        assertEquals(TagUndoHost.Sheet, tagUndoHost(TagSheetEvent.UnknownRating))
    }

    @Test
    fun newCandidateHiddenWhenExactMatchOrBlank() {
        assertNull(
            resolveNewTagCandidate(
                rawQuery = "   ",
                ownedTags = emptySet(),
                stagedTags = emptySet(),
                existingNames = emptySet(),
                referenceNames = emptySet(),
            ),
        )
        assertNull(
            resolveNewTagCandidate(
                rawQuery = "Gawr_Gura",
                ownedTags = emptySet(),
                stagedTags = emptySet(),
                existingNames = emptySet(),
                referenceNames = setOf("gawr gura"),
            ),
        )
        assertNull(
            resolveNewTagCandidate(
                rawQuery = "solo",
                ownedTags = setOf("solo"),
                stagedTags = emptySet(),
                existingNames = emptySet(),
                referenceNames = emptySet(),
            ),
        )
    }
}
