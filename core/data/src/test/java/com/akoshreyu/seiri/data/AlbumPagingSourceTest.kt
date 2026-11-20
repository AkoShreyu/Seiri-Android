/*
 * Copyright (C) 2026 AkoShreyu
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.akoshreyu.seiri.data

import android.app.Application
import androidx.paging.PagingConfig
import androidx.paging.PagingSource
import androidx.paging.PagingState
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class AlbumPagingSourceTest {
    @Test
    fun refreshKeyIncludesThePageAboveTheAnchor() {
        val context = ApplicationProvider.getApplicationContext<Application>()
        val source = AlbumPagingSource(MediaStoreReader(context), "all", emptySet())
        val config = PagingConfig(pageSize = 60, initialLoadSize = 120, prefetchDistance = 30, enablePlaceholders = true)
        val anchor = PagingState(
            pages = listOf(
                PagingSource.LoadResult.Page(
                    data = List(60) { photo(180L + it) },
                    prevKey = 120,
                    nextKey = 240,
                    itemsBefore = 180,
                ),
            ),
            anchorPosition = 200,
            config = config,
            leadingPlaceholderCount = 180,
        )
        // Anchor 200 sits 20 items into the page at 180. Start one page earlier so the row above stays loaded.
        assertEquals(120, source.getRefreshKey(anchor))
        val first = PagingState(
            pages = anchor.pages,
            anchorPosition = 10,
            config = config,
            leadingPlaceholderCount = 0,
        )
        assertEquals(0, source.getRefreshKey(first))
        val boundary = PagingState(
            pages = anchor.pages,
            anchorPosition = 180,
            config = config,
            leadingPlaceholderCount = 180,
        )
        assertEquals(120, source.getRefreshKey(boundary))
        val detached = PagingState(
            pages = anchor.pages,
            anchorPosition = null,
            config = config,
            leadingPlaceholderCount = 180,
        )
        assertNull(source.getRefreshKey(detached))
    }

    @Test
    fun refreshWindowKeepsTheAnchorIndexAndTilesOnPageSize() {
        val anchor = 200
        val key = 120
        val page = albumPage(
            offset = key,
            loadSize = 120,
            pageSize = 60,
            items = List(120) { photo(it.toLong()) },
            placeholders = true,
        )
        assertEquals(key, page.itemsBefore)
        assertEquals(60, page.prevKey)
        assertEquals(240, page.nextKey)
        assertTrue(anchor in key until key + page.data.size)
        val end = albumPage(
            offset = 180,
            loadSize = 120,
            pageSize = 60,
            items = List(40) { photo(it.toLong()) },
            placeholders = true,
        )
        assertNull(end.nextKey)
        assertEquals(0, end.itemsAfter)
        assertEquals(120, end.prevKey)
        assertEquals(180, end.itemsBefore)
        val open = albumPage(
            offset = 0,
            loadSize = 120,
            pageSize = 60,
            items = List(120) { photo(it.toLong()) },
            placeholders = true,
            totalCount = 1471,
        )
        assertEquals(0, open.itemsBefore)
        assertEquals(1471 - 120, open.itemsAfter)
    }

    @Test
    fun supportsJumpingForJumpThresholdPaging() {
        val context = ApplicationProvider.getApplicationContext<Application>()
        val source = AlbumPagingSource(MediaStoreReader(context), "all", emptySet())
        assertTrue(source.jumpingSupported)
    }

    private fun photo(id: Long) = MediaItem(
        id = id,
        path = "/storage/emulated/0/$id.jpg",
        displayName = "$id.jpg",
        mimeType = "image/jpeg",
        dateTakenMillis = id,
        dateModifiedMillis = id,
        durationMillis = 0,
        isFavorite = false,
        isTrashed = false,
        contentUri = "content://media/external/file/$id",
    )
}
