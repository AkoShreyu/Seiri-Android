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
import org.junit.Test

class AlbumSourcesTest {
    @Test
    fun specialAlbumsFilterTrashAndFavorites() {
        val plain = item(1, "/storage/emulated/0/DCIM/Camera/a.jpg", taken = 10, favorite = false, trashed = false)
        val favorite = item(2, "/storage/emulated/0/DCIM/Camera/b.jpg", taken = 30, favorite = true, trashed = false)
        val trashedFavorite = item(3, "/storage/emulated/0/DCIM/Camera/c.jpg", taken = 40, favorite = true, trashed = true)
        val trashed = item(4, "/storage/emulated/0/Pictures/d.jpg", taken = 20, favorite = false, trashed = true)
        val items = listOf(plain, favorite, trashedFavorite, trashed)

        assertEquals(listOf(2L, 1L), AlbumSources.items(AlbumSources.ALL, items).map { it.id })
        assertEquals(listOf(2L), AlbumSources.items(AlbumSources.FAVORITES, items).map { it.id })
        assertEquals(listOf(3L, 4L), AlbumSources.items(AlbumSources.TRASH, items).map { it.id })
        assertEquals(
            listOf(2L, 1L),
            AlbumSources.items(AlbumSources.folder("/storage/emulated/0/DCIM/Camera"), items).map { it.id },
        )
    }

    private fun item(
        id: Long,
        path: String,
        taken: Long,
        favorite: Boolean,
        trashed: Boolean,
    ) = MediaItem(
        id = id,
        path = path,
        displayName = path.substringAfterLast('/'),
        mimeType = "image/jpeg",
        dateTakenMillis = taken,
        dateModifiedMillis = 0,
        durationMillis = 0,
        isFavorite = favorite,
        isTrashed = trashed,
        contentUri = "content://media/external/file/$id",
    )
}
