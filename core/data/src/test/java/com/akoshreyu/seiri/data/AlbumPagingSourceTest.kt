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
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class AlbumPagingSourceTest {
    @Test
    fun refreshKeyReloadsTheAnchorPage() {
        val context = ApplicationProvider.getApplicationContext<Application>()
        val source = AlbumPagingSource(MediaStoreReader(context), "all", emptySet())
        val anchor = PagingState(
            pages = listOf(
                PagingSource.LoadResult.Page(
                    data = listOf(photo(200)),
                    prevKey = 120,
                    nextKey = 240,
                ),
            ),
            anchorPosition = 0,
            config = PagingConfig(pageSize = 60),
            leadingPlaceholderCount = 0,
        )
        assertEquals(180, source.getRefreshKey(anchor))
        val first = PagingState(
            pages = listOf(
                PagingSource.LoadResult.Page(
                    data = listOf(photo(1)),
                    prevKey = null,
                    nextKey = 60,
                ),
            ),
            anchorPosition = 0,
            config = PagingConfig(pageSize = 60),
            leadingPlaceholderCount = 0,
        )
        assertEquals(0, source.getRefreshKey(first))
        val detached = PagingState(
            pages = first.pages,
            anchorPosition = null,
            config = first.config,
            leadingPlaceholderCount = 0,
        )
        assertNull(source.getRefreshKey(detached))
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
