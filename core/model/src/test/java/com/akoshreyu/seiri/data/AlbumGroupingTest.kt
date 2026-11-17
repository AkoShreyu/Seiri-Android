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
import org.junit.Assert.assertTrue
import org.junit.Test

class AlbumGroupingTest {
    @Test
    fun groupsByParentFolderAndUsesNewestCover() {
        val olderTaken = item(
            id = 1,
            path = "/storage/emulated/0/DCIM/Camera/old.jpg",
            taken = 10,
            modified = 900,
        )
        val fallbackModified = item(
            id = 2,
            path = "/storage/emulated/0/DCIM/Camera/new.jpg",
            taken = 0,
            modified = 50,
        )
        val screenshots = item(
            id = 3,
            path = "/storage/emulated/0/DCIM/Screenshots/s.jpg",
            taken = 40,
            modified = 1,
        )
        val albums = AlbumGrouping.group(listOf(olderTaken, screenshots, fallbackModified))
        assertEquals(listOf("Camera", "Screenshots"), albums.map { it.name })
        assertEquals("/storage/emulated/0/DCIM/Camera", albums[0].path)
        assertEquals(2, albums[0].count)
        assertEquals(2L, albums[0].cover.id)
        assertEquals(1, albums[1].count)
        assertEquals(3L, albums[1].cover.id)
    }

    @Test
    fun positiveDateTakenBeatsALaterDateModified() {
        val takenLater = item(id = 2, path = "/storage/emulated/0/A/b.jpg", taken = 30, modified = 1)
        val modifiedLater = item(id = 1, path = "/storage/emulated/0/A/a.jpg", taken = 10, modified = 500)
        val album = AlbumGrouping.group(listOf(modifiedLater, takenLater)).single()
        assertEquals(2L, album.cover.id)
        assertEquals(2, album.count)
    }

    @Test
    fun equalTimestampsPreferTheHigherIdAndAlbumsBreakTiesByPath() {
        val lowId = item(id = 1, path = "/storage/emulated/0/B/b.jpg", taken = 10, modified = 0)
        val highId = item(id = 5, path = "/storage/emulated/0/B/a.jpg", taken = 10, modified = 0)
        val other = item(id = 2, path = "/storage/emulated/0/A/a.jpg", taken = 10, modified = 0)
        val folder = AlbumGrouping.group(listOf(lowId, highId)).single()
        assertEquals(5L, folder.cover.id)
        val albums = AlbumGrouping.group(listOf(lowId, other))
        assertEquals(listOf("/storage/emulated/0/A", "/storage/emulated/0/B"), albums.map { it.path })
    }

    @Test
    fun sumsSizeAndCountsUntaggedItems() {
        val tagged = item(id = 1, path = "/storage/emulated/0/A/a.jpg", taken = 2, modified = 0)
            .copy(sizeBytes = 100, hasSidecar = true, tagCount = 4)
        val untagged = item(id = 2, path = "/storage/emulated/0/A/b.jpg", taken = 1, modified = 0)
            .copy(sizeBytes = 50, hasSidecar = false)
        val album = AlbumGrouping.group(listOf(tagged, untagged)).single()
        assertEquals(150L, album.totalSizeBytes)
        assertEquals(1, album.untaggedCount)
        assertEquals(2, album.count)
    }

    @Test
    fun nestedFolderIsItsOwnAlbumAndOrphansAreDropped() {
        val parent = item(id = 1, path = "/storage/emulated/0/DCIM/Camera/b.jpg", taken = 2, modified = 0)
        val nested = item(id = 2, path = "/storage/emulated/0/DCIM/Camera/sub/a.jpg", taken = 3, modified = 0)
        val orphan = item(id = 3, path = "orphan.jpg", taken = 9, modified = 0)
        val albums = AlbumGrouping.group(listOf(parent, nested, orphan))
        assertEquals(2, albums.size)
        assertTrue(albums.any { it.path == "/storage/emulated/0/DCIM/Camera" && it.count == 1 })
        assertTrue(albums.any { it.path == "/storage/emulated/0/DCIM/Camera/sub" && it.count == 1 })
    }

    @Test
    fun overlayCopiesColumnsAndBackdropAndLeavesAnUnknownPathAlone() {
        val known = item(id = 1, path = "/storage/emulated/0/Pictures/Known/a.jpg", taken = 1, modified = 0)
        val other = item(id = 8, path = "/storage/emulated/0/Pictures/Other/b.jpg", taken = 2, modified = 0)
        val albums = listOf(
            Album(path = "/storage/emulated/0/Pictures/Known", name = "Known", count = 1, cover = known),
            Album(
                path = "/storage/emulated/0/Pictures/Other",
                name = "Other",
                count = 1,
                cover = other,
                columns = 3,
                backdropItemId = 8L,
                backdrop = other,
            ),
        )
        val overlaid = overlayFolderLayout(
            albums,
            mapOf("/storage/emulated/0/Pictures/Known" to FolderLayout(columns = 4, backdropItemId = 9L)),
        )
        assertEquals(4, overlaid[0].columns)
        assertEquals(9L, overlaid[0].backdropItemId)
        assertEquals(3, overlaid[1].columns)
        assertEquals(8L, overlaid[1].backdropItemId)
        assertEquals(other, overlaid[1].backdrop)
    }

    private fun item(id: Long, path: String, taken: Long, modified: Long) = MediaItem(
        id = id,
        path = path,
        displayName = path.substringAfterLast('/'),
        mimeType = "image/jpeg",
        dateTakenMillis = taken,
        dateModifiedMillis = modified,
        durationMillis = 0,
        isFavorite = false,
        isTrashed = false,
        contentUri = "content://media/external/file/$id",
    )
}
