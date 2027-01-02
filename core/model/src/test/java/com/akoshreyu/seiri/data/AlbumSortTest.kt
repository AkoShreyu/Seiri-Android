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

class AlbumSortTest {
    private fun album(name: String, count: Int, size: Long, time: Long): Album = Album(
        path = "/storage/emulated/0/Pictures/$name",
        name = name,
        count = count,
        totalSizeBytes = size,
        cover = MediaItem(
            id = time,
            path = "/storage/emulated/0/Pictures/$name/a.jpg",
            displayName = "a.jpg",
            mimeType = "image/jpeg",
            dateTakenMillis = time,
            dateModifiedMillis = time,
            durationMillis = 0L,
            isFavorite = false,
            isTrashed = false,
            contentUri = "content://test/$time",
        ),
    )

    private val sample = listOf(
        album("Beta", count = 5, size = 300L, time = 100L),
        album("alpha", count = 20, size = 100L, time = 300L),
        album("Gamma", count = 1, size = 500L, time = 200L),
    )

    @Test
    fun sortsByDateNameSizeCount() {
        assertEquals(listOf("alpha", "Gamma", "Beta"), sample.orderedBy(AlbumSort.LastEdited).map { it.name })
        assertEquals(listOf("Beta", "Gamma", "alpha"), sample.orderedBy(AlbumSort.Oldest).map { it.name })
        assertEquals(listOf("alpha", "Beta", "Gamma"), sample.orderedBy(AlbumSort.NameAsc).map { it.name })
        assertEquals(listOf("Gamma", "Beta", "alpha"), sample.orderedBy(AlbumSort.NameDesc).map { it.name })
        assertEquals(listOf("Gamma", "Beta", "alpha"), sample.orderedBy(AlbumSort.SizeDesc).map { it.name })
        assertEquals(listOf("alpha", "Beta", "Gamma"), sample.orderedBy(AlbumSort.SizeAsc).map { it.name })
        assertEquals(listOf("alpha", "Beta", "Gamma"), sample.orderedBy(AlbumSort.CountDesc).map { it.name })
        assertEquals(listOf("Gamma", "Beta", "alpha"), sample.orderedBy(AlbumSort.CountAsc).map { it.name })
    }

    @Test
    fun manualOrderPlacesListedAlbumsFirstAndFallsBackToLastEdited() {
        val order = listOf(
            "/storage/emulated/0/Pictures/Missing",
            "/storage/emulated/0/Pictures/Gamma",
        )
        assertEquals(listOf("Gamma", "alpha", "Beta"), sample.orderedBy(AlbumSort.Manual, order).map { it.name })
    }
}
