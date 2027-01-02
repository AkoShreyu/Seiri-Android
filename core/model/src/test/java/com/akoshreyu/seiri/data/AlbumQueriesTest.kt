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
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AlbumQueriesTest {
    @Test
    fun folderPageIsDirectChildrenAndEscapesLikeWildcards() {
        val folder = "/storage/emulated/0/Pictures/Twit_x"
        val selection = AlbumQueries.pageSelection(
            key = AlbumSources.folder(folder),
            hiddenFolders = emptyList(),
            imageType = "1",
            videoType = "3",
        )!!
        assertEquals(listOf("1", "3"), selection.args.take(2))
        assertTrue(selection.clause.contains("_data LIKE ? ESCAPE '\\'"))
        assertTrue(selection.clause.contains("_data NOT LIKE ? ESCAPE '\\'"))
        assertTrue(selection.args.contains("/storage/emulated/0/Pictures/Twit\\_x/%"))
        assertTrue(selection.args.contains("/storage/emulated/0/Pictures/Twit\\_x/%/%"))
        assertTrue(selection.clause.contains("is_trashed = 0"))
        assertFalse(selection.clause.contains("is_favorite"))
        assertEquals(folder, AlbumSources.folderPath(AlbumSources.folder("$folder/")))
    }

    @Test
    fun virtualAlbumsSelectTrashAndFavoritesSeparately() {
        val all = AlbumQueries.pageSelection(AlbumSources.ALL, emptyList(), "1", "3")!!
        val favorites = AlbumQueries.pageSelection(AlbumSources.FAVORITES, emptyList(), "1", "3")!!
        val trash = AlbumQueries.pageSelection(AlbumSources.TRASH, emptyList(), "1", "3")!!
        assertTrue(all.clause.contains("is_trashed = 0"))
        assertFalse(all.clause.contains("is_favorite"))
        assertTrue(favorites.clause.contains("is_favorite != 0"))
        assertTrue(favorites.clause.contains("is_trashed = 0"))
        assertTrue(trash.clause.contains("is_trashed != 0"))
        assertFalse(trash.clause.contains("is_trashed = 0"))
        assertFalse(trash.clause.contains("NOT LIKE"))
        assertTrue(all.clause.contains("NOT LIKE"))
        assertNull(AlbumQueries.pageSelection("nope", emptyList(), "1", "3"))
    }

    @Test
    fun explicitHiddenFolderBypassesVisibilityFilterWhileAllAndFavoritesStillExcludeIt() {
        val hidden = "/storage/emulated/0/Pictures/Secret"
        val folder = AlbumQueries.pageSelection(AlbumSources.folder(hidden), listOf(hidden), "1", "3")!!
        val all = AlbumQueries.pageSelection(AlbumSources.ALL, listOf(hidden), "1", "3")!!
        val favs = AlbumQueries.pageSelection(AlbumSources.FAVORITES, listOf(hidden), "1", "3")!!
        assertFalse(folder.args.any { it.contains("Secret") && it == hidden })
        assertTrue(all.args.contains(hidden))
        assertTrue(favs.args.contains(hidden))
    }

    @Test
    fun likePrefixEscapesUnderscore() {
        assertEquals(
            "/storage/emulated/0/Pictures/Twit\\_x/%",
            FolderRules.likePrefix("/storage/emulated/0/Pictures/Twit_x/"),
        )
    }
}
