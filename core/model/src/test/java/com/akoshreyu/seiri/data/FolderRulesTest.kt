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

class FolderRulesTest {
    @Test
    fun dotSegmentAtAnyDepthIsHidden() {
        val hidden = emptySet<String>()
        assertFalse(FolderRules.isPathVisible("/storage/emulated/0/.hidden/photo.jpg", hidden))
        assertFalse(FolderRules.isPathVisible("/storage/emulated/0/DCIM/.secret/photo.jpg", hidden))
        assertFalse(FolderRules.isPathVisible("/storage/emulated/0/DCIM/Camera/.nested/deep/photo.jpg", hidden))
        assertFalse(FolderRules.isPathVisible("/storage/emulated/0/DCIM/Camera/.photo.jpg", hidden))
        assertTrue(FolderRules.isPathVisible("/storage/emulated/0/DCIM/Camera/photo.jpg", hidden))
        assertTrue(FolderRules.isPathVisible("/storage/emulated/0/DCIM/Camera/photo.backup.jpg", hidden))
    }

    @Test
    fun thumbnailFolderSegmentIsHiddenAtAnyDepthAndCase() {
        val hidden = emptySet<String>()
        assertFalse(FolderRules.isPathVisible("/storage/emulated/0/thumbnail/a.jpg", hidden))
        assertFalse(FolderRules.isPathVisible("/storage/emulated/0/DCIM/Thumbnail/a.jpg", hidden))
        assertFalse(FolderRules.isPathVisible("/storage/emulated/0/DCIM/THUMBNAIL/sub/a.jpg", hidden))
        assertTrue(FolderRules.isPathVisible("/storage/emulated/0/DCIM/thumbnail_cache/a.jpg", hidden))
        assertTrue(FolderRules.isPathVisible("/storage/emulated/0/DCIM/MyThumbnail/a.jpg", hidden))
        assertTrue(FolderRules.isPathVisible("/storage/emulated/0/DCIM/Camera/thumbnail.jpg", hidden))
    }

    @Test
    fun hiddenFolderHidesItselfAndSubfoldersButNotPrefixSiblings() {
        val hidden = setOf("/storage/emulated/0/Pictures/Twit/")
        assertFalse(FolderRules.isPathVisible("/storage/emulated/0/Pictures/Twit/a.jpg", hidden))
        assertFalse(FolderRules.isPathVisible("/storage/emulated/0/Pictures/Twit/nested/a.jpg", hidden))
        assertFalse(FolderRules.isPathVisible("/storage/emulated/0/Pictures/Twit", hidden))
        assertTrue(FolderRules.isPathVisible("/storage/emulated/0/Pictures/Twitter/a.jpg", hidden))
        assertTrue(FolderRules.isPathVisible("/storage/emulated/0/Pictures/TwitExtra/a.jpg", hidden))
    }

    @Test
    fun underscoreInHiddenFolderDoesNotMatchADifferentCharacter() {
        val hidden = setOf("/storage/emulated/0/Pictures/Twit_x")
        assertFalse(FolderRules.isPathVisible("/storage/emulated/0/Pictures/Twit_x/a.jpg", hidden))
        assertTrue(FolderRules.isPathVisible("/storage/emulated/0/Pictures/TwitAx/a.jpg", hidden))
    }

    @Test
    fun libraryScanKeepsTrashedRowsWhenThePathIsHidden() {
        val scan = FolderRules.libraryScanSelection("_data", "is_trashed", emptyList())
        assertTrue(scan.clause.contains("is_trashed != 0"))
        assertTrue(scan.clause.contains("_data NOT LIKE ?"))
        assertEquals("%/.%", scan.args[0])
        val hidden = FolderRules.libraryScanSelection(
            "_data",
            "is_trashed",
            listOf("/storage/emulated/0/Pictures/Twit"),
        )
        assertTrue(hidden.args.contains("/storage/emulated/0/Pictures/Twit/%"))
        assertFalse(FolderRules.isPathVisible("/storage/emulated/0/.trash-storage/.trashed-9-a.jpg", emptyList()))
    }

    @Test
    fun visibilitySelectionUsesSegmentBoundaries() {
        val selection = FolderRules.visibilitySelection(
            dataColumn = "_data",
            hiddenFolders = listOf("/storage/emulated/0/Pictures/Twit", "/storage/emulated/0/Pictures/Twit_x"),
        )
        assertTrue(selection.clause.contains("_data NOT LIKE ? ESCAPE '\\'"))
        assertEquals("%/.%", selection.args[0])
        assertEquals("%/thumbnail/%", selection.args[1])
        assertTrue(selection.args.contains("/storage/emulated/0/Pictures/Twit/%"))
        assertTrue(selection.args.contains("/storage/emulated/0/Pictures/Twit"))
        assertTrue(selection.args.contains("/storage/emulated/0/Pictures/Twit\\_x/%"))
        assertFalse(selection.args.contains("/storage/emulated/0/Pictures/Twit%"))
    }

    @Test
    fun rewriteRootMovesAFolderAndItsChildrenButNotAPrefixSibling() {
        val from = "/storage/emulated/0/Pictures/Twit"
        val to = "/storage/emulated/0/Pictures/Renamed"
        assertEquals(to, FolderRules.rewriteRoot(from, from, to))
        assertEquals("$to/nested", FolderRules.rewriteRoot("$from/nested", from, to))
        assertEquals("/storage/emulated/0/Pictures/Twitter", FolderRules.rewriteRoot("/storage/emulated/0/Pictures/Twitter", from, to))
        assertEquals("/storage/emulated/0/Pictures/TwitExtra", FolderRules.rewriteRoot("/storage/emulated/0/Pictures/TwitExtra", from, to))
        assertEquals("/storage/emulated/0/DCIM", FolderRules.rewriteRoot("/storage/emulated/0/DCIM", from, to))
    }
}
