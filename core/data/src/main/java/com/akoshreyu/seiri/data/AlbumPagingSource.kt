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
    private val pageSize: Int = PAGE_SIZE,
    private val randomSeed: Long = 0L,
    private val roomLoader: (suspend (limit: Int, offset: Int) -> List<MediaItem>)? = null,
    private val roomCount: (suspend () -> Int)? = null,
) : PagingSource<Int, MediaItem>() {
    @Volatile private var totalCount: Int = -1
    @Volatile private var shuffledCache: List<MediaItem>? = null

    override val jumpingSupported: Boolean get() = true

    override suspend fun load(params: LoadParams<Int>): LoadResult<Int, MediaItem> {
        val offset = params.key ?: 0
        return try {
            val (items, total) = withContext(Dispatchers.IO) {
                if (sort == SearchSort.Random) {
                    val ordered = shuffledCache ?: reader.listAlbum(albumKey, hiddenFolders, sort, randomSeed)
                        .also { shuffledCache = it }
                    val start = offset.coerceIn(0, ordered.size)
                    val end = (start + params.loadSize).coerceAtMost(ordered.size)
                    ordered.subList(start, end) to ordered.size
                } else if (sort.usesRoomIndex && roomLoader != null && roomCount != null) {
                    val known = totalCount
                    val total = if (known >= 0) known else roomCount.invoke().also { totalCount = it }
                    roomLoader.invoke(params.loadSize, offset) to total
                } else {
                    val known = totalCount
                    val total = if (known > 0) {
                        known
                    } else {
                        reader.countAlbum(albumKey, hiddenFolders).also { if (it > 0) totalCount = it }
                    }
                    val items = reader.page(albumKey, hiddenFolders, params.loadSize, offset, sort, randomSeed)
                    items to total
                }
            }
            albumPage(offset, params.loadSize, pageSize, items, params.placeholdersEnabled, total)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            LoadResult.Error(error)
        }
    }

    /**
     * Reloads the anchor's page and the page above it. [albumPage] reports [itemsBefore] as that
     * start, so the anchor keeps its absolute index and the grid keeps its scroll offset.
     */
    override fun getRefreshKey(state: PagingState<Int, MediaItem>): Int? {
        val anchor = state.anchorPosition ?: return null
        val size = state.config.pageSize
        if (size <= 0) return 0
        val aligned = anchor / size * size
        return (aligned - size).coerceAtLeast(0)
    }

    private companion object {
        const val PAGE_SIZE = 100
    }
}

/**
 * Tiles on [pageSize], not on [loadSize]. A refresh may load two pages; the following prepend
 * still asks for one [pageSize] page, so the previous key has to be one page back.
 * [itemsBefore] is the absolute offset when placeholders are on, which keeps scroll indexes.
 */
internal fun albumPage(
    offset: Int,
    loadSize: Int,
    pageSize: Int,
    items: List<MediaItem>,
    placeholders: Boolean,
    totalCount: Int = -1,
): PagingSource.LoadResult.Page<Int, MediaItem> {
    val prev = if (offset == 0) null else (offset - pageSize).coerceAtLeast(0)
    val next = if (items.size < loadSize) null else offset + items.size
    val before = if (placeholders) offset else PagingSource.LoadResult.Page.COUNT_UNDEFINED
    val after = when {
        next == null -> 0
        !placeholders || totalCount <= 0 -> PagingSource.LoadResult.Page.COUNT_UNDEFINED
        else -> (totalCount - offset - items.size).coerceAtLeast(0)
    }
    return PagingSource.LoadResult.Page(
        data = items,
        prevKey = prev,
        nextKey = next,
        itemsBefore = before,
        itemsAfter = after,
    )
}
