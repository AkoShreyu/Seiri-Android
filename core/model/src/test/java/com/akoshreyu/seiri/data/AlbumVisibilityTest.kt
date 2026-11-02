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
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AlbumVisibilityTest {
    @Test
    fun hideRemovesTheAlbumImmediatelyAndAdjustsAll() {
        val twitter = album("/storage/emulated/0/Twitter", count = 935, size = 9_000, coverId = 9, taken = 50)
        val camera = album("/storage/emulated/0/DCIM/Camera", count = 4, size = 40, coverId = 2, taken = 10)
        val catalog = catalog(listOf(twitter, camera), allCover = twitter.cover, favoritesCover = twitter.cover)
        val shown = AlbumVisibility.apply(
            catalog = catalog,
            hidden = setOf(twitter.path),
            pinned = listOf(twitter.path, camera.path),
            stashed = listOf(twitter),
        )
        assertEquals(listOf(camera.path), shown.albums.map { it.path })
        assertEquals(4, shown.allCount)
        assertEquals(40L, shown.allSizeBytes)
        assertEquals(camera.cover.id, shown.allCover?.id)
        assertEquals(listOf(camera.path), shown.pinnedPaths)
        assertNull(shown.favoritesCover)
        assertEquals(2, shown.favoritesCount)
    }

    @Test
    fun hideDoesNotMatchAPrefixSibling() {
        val twit = album("/storage/emulated/0/Pictures/Twit", count = 3, size = 30, coverId = 1, taken = 5)
        val twitter = album("/storage/emulated/0/Pictures/Twitter", count = 8, size = 80, coverId = 2, taken = 9)
        val shown = AlbumVisibility.apply(
            catalog = catalog(listOf(twit, twitter), allCover = twitter.cover, favoritesCover = null),
            hidden = setOf(twit.path + "/"),
            pinned = emptyList(),
            stashed = emptyList(),
        )
        assertEquals(listOf(twitter.path), shown.albums.map { it.path })
        assertEquals(8, shown.allCount)
    }

    @Test
    fun unhideRestoresAStashedAlbumWithoutWaitingForTheCatalog() {
        val twitter = album("/storage/emulated/0/Twitter", count = 935, size = 9_000, coverId = 9, taken = 50)
        val camera = album("/storage/emulated/0/DCIM/Camera", count = 4, size = 40, coverId = 2, taken = 10)
        val catalog = catalog(listOf(camera), allCover = camera.cover, favoritesCover = camera.cover)
            .copy(allCount = 4, allSizeBytes = 40)
        val shown = AlbumVisibility.apply(
            catalog = catalog,
            hidden = emptySet(),
            pinned = listOf(camera.path),
            stashed = listOf(twitter),
        )
        assertEquals(listOf(twitter.path, camera.path), shown.albums.map { it.path })
        assertEquals(939, shown.allCount)
        assertEquals(9_040L, shown.allSizeBytes)
        assertEquals(twitter.cover.id, shown.allCover?.id)
        assertEquals(listOf(camera.path), shown.pinnedPaths)
    }

    @Test
    fun pinOrderChangesWithoutTouchingAlbumCounts() {
        val first = album("/a", count = 1, size = 1, coverId = 1, taken = 1)
        val second = album("/b", count = 2, size = 2, coverId = 2, taken = 2)
        val catalog = catalog(listOf(second, first), allCover = second.cover, favoritesCover = null)
        val pinned = AlbumVisibility.apply(
            catalog = catalog,
            hidden = emptySet(),
            pinned = listOf(first.path, second.path),
            stashed = emptyList(),
        )
        assertEquals(listOf(first.path, second.path), pinned.pinnedPaths)
        assertEquals(catalog.allCount, pinned.allCount)
        assertEquals(catalog.albums.map { it.path }, pinned.albums.map { it.path })
        val unpinned = AlbumVisibility.apply(catalog, emptySet(), listOf(second.path), emptyList())
        assertEquals(listOf(second.path), unpinned.pinnedPaths)
        assertTrue(unpinned.albums.containsAll(catalog.albums))
    }

    private fun catalog(albums: List<Album>, allCover: MediaItem, favoritesCover: MediaItem?) = LibraryBrowse(
        loading = false,
        allCount = albums.sumOf { it.count },
        allSizeBytes = albums.sumOf { it.totalSizeBytes },
        allCover = allCover,
        favoritesCount = 2,
        favoritesSizeBytes = 20,
        favoritesCover = favoritesCover,
        trashCount = 1,
        trashSizeBytes = 5,
        trashCover = albums.last().cover,
        albums = albums,
    )

    private fun album(path: String, count: Int, size: Long, coverId: Long, taken: Long) = Album(
        path = path,
        name = path.substringAfterLast('/'),
        count = count,
        totalSizeBytes = size,
        untaggedCount = -1,
        cover = MediaItem(
            id = coverId,
            path = "$path/a.jpg",
            displayName = "a.jpg",
            mimeType = "image/jpeg",
            dateTakenMillis = taken,
            dateModifiedMillis = taken,
            durationMillis = 0,
            isFavorite = false,
            isTrashed = false,
            contentUri = "content://media/$coverId",
            sizeBytes = size,
        ),
    )
}
