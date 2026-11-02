/*
 * Copyright (C) 2026 AkoShreyu
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.akoshreyu.seiri.ui.home

import com.akoshreyu.seiri.data.Album
import com.akoshreyu.seiri.data.AlbumSources
import com.akoshreyu.seiri.data.IndexStatus
import com.akoshreyu.seiri.data.LibraryBrowse
import com.akoshreyu.seiri.data.MediaItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AlbumsHomeMappingTest {
    @Test
    fun statusLineStaysUpWhileAlbumsAlreadyHaveCovers() {
        val cover = item(id = 7, path = "/storage/emulated/0/Twitter/new.jpg")
        val album = Album(
            path = "/storage/emulated/0/Twitter",
            name = "Twitter",
            count = 500,
            cover = cover,
            untaggedCount = -1,
        )
        val state = mapLibrary(
            LibraryBrowse(
                loading = false,
                allCount = 500,
                allCover = cover,
                albums = listOf(album),
            ),
            menuPath = null,
            indexStatus = IndexStatus(indexed = 500, total = 9372, running = true, firstScan = true),
            untagged = mapOf(album.path to 4),
        )
        assertTrue(state.indexStatus.showLine)
        assertEquals(500, state.indexStatus.indexed)
        assertEquals(9372, state.indexStatus.total)
        assertNotNull(state.shortcuts.first { it.key == AlbumSources.ALL }.cover)
        assertEquals(500, state.shortcuts.first { it.key == AlbumSources.ALL }.count)
        assertEquals(cover.id, state.albums.single().cover.id)
        assertEquals(4, state.albums.single().untaggedCount)
    }

    private fun item(id: Long, path: String) = MediaItem(
        id = id,
        path = path,
        displayName = path.substringAfterLast('/'),
        mimeType = "image/jpeg",
        dateTakenMillis = 20,
        dateModifiedMillis = 20,
        durationMillis = 0,
        isFavorite = false,
        isTrashed = false,
        contentUri = "content://media/external/file/$id",
    )
}
