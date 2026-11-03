/*
 * Copyright (C) 2026 AkoShreyu
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.akoshreyu.seiri.data

import androidx.paging.PagingSource
import androidx.paging.PagingState
import com.akoshreyu.seiri.tags.search.SearchSort
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** One MediaStore page of an album, keyed by row offset. */
class AlbumPagingSource(
    private val reader: MediaStoreReader,
    private val albumKey: String,
    private val hiddenFolders: Set<String>,
    private val sort: SearchSort = SearchSort.Newest,
) : PagingSource<Int, MediaItem>() {
    override suspend fun load(params: LoadParams<Int>): LoadResult<Int, MediaItem> {
        val offset = params.key ?: 0
        return try {
            val items = withContext(Dispatchers.IO) {
                reader.page(albumKey, hiddenFolders, params.loadSize, offset, sort)
            }
            val prev = if (offset == 0) null else (offset - params.loadSize).coerceAtLeast(0)
            val next = if (items.size < params.loadSize) null else offset + items.size
            LoadResult.Page(data = items, prevKey = prev, nextKey = next)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            LoadResult.Error(error)
        }
    }

    override fun getRefreshKey(state: PagingState<Int, MediaItem>): Int? {
        val anchor = state.anchorPosition ?: return null
        val page = state.closestPageToPosition(anchor) ?: return null
        return page.prevKey?.plus(state.config.pageSize)
            ?: page.nextKey?.minus(state.config.pageSize)?.coerceAtLeast(0)
    }
}
