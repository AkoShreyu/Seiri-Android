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
import com.akoshreyu.seiri.data.MediaItem
import com.akoshreyu.seiri.data.MediaLibrary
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
        )
        val state = mapLibrary(
            MediaLibrary(
                loading = false,
                items = listOf(cover),
                albums = listOf(album),
                indexStatus = IndexStatus(indexed = 500, total = 9372, running = true, firstScan = true),
            ),
            menuPath = null,
        )
        assertTrue(state.indexStatus.showLine)
        assertEquals(500, state.indexStatus.indexed)
        assertEquals(9372, state.indexStatus.total)
        assertNotNull(state.shortcuts.first { it.key == AlbumSources.ALL }.cover)
        assertEquals(cover.id, state.albums.single().cover.id)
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
