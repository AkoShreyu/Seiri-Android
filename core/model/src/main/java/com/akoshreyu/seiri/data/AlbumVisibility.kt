/*
 * Copyright (C) 2026 AkoShreyu
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.akoshreyu.seiri.data

/**
 * Applies optimistic hide and pin state to a MediaStore catalog.
 * [stashed] albums were hidden in this session and can return without another query.
 * Favorites and trash counts stay on the catalog until the next aggregate query.
 */
object AlbumVisibility {
    fun apply(
        catalog: LibraryBrowse,
        hidden: Set<String>,
        pinned: List<String>,
        stashed: List<Album>,
    ): LibraryBrowse {
        val hiddenFolders = hidden.map(FolderRules::normalizeFolderPath).filter { it.isNotEmpty() }.toSet()
        fun covered(path: String): Boolean {
            val normal = FolderRules.normalizeFolderPath(path)
            return hiddenFolders.any { folder -> normal == folder || normal.startsWith("$folder/") }
        }

        val removed = catalog.albums.filter { covered(it.path) }
        val visible = LinkedHashMap<String, Album>(catalog.albums.size)
        for (album in catalog.albums) {
            if (!covered(album.path)) visible[album.path] = album
        }
        val catalogPaths = catalog.albums.map { it.path }.toSet()
        val extras = ArrayList<Album>()
        for (album in stashed) {
            if (covered(album.path) || album.path in catalogPaths || album.path in visible) continue
            visible[album.path] = album
            extras += album
        }
        val albums = visible.values.sortedWith(
            compareByDescending<Album> { it.cover.sortTimeMillis() }.thenBy { it.path },
        )
        val allCount = (catalog.allCount - removed.sumOf { it.count } + extras.sumOf { it.count }).coerceAtLeast(0)
        val allSize = (
            catalog.allSizeBytes - removed.sumOf { it.totalSizeBytes } + extras.sumOf { it.totalSizeBytes }
            ).coerceAtLeast(0L)
        val pinnedPaths = pinned
            .map(FolderRules::normalizeFolderPath)
            .filter { it.isNotEmpty() && !covered(it) }
            .distinct()
        return catalog.copy(
            allCount = allCount,
            allSizeBytes = allSize,
            allCover = newestVisibleCover(catalog.allCover, albums, ::covered),
            favoritesCover = dropIfCovered(catalog.favoritesCover, ::covered),
            trashCover = dropIfCovered(catalog.trashCover, ::covered),
            albums = albums,
            pinnedPaths = pinnedPaths,
        )
    }

    private fun newestVisibleCover(
        current: MediaItem?,
        albums: List<Album>,
        covered: (String) -> Boolean,
    ): MediaItem? {
        val candidates = ArrayList<MediaItem>(albums.size + 1)
        if (current != null && !itemCovered(current, covered)) candidates += current
        for (album in albums) candidates += album.cover
        return candidates.maxWithOrNull(compareBy<MediaItem> { it.sortTimeMillis() }.thenBy { it.id })
    }

    private fun dropIfCovered(item: MediaItem?, covered: (String) -> Boolean): MediaItem? {
        if (item == null || itemCovered(item, covered)) return null
        return item
    }

    private fun itemCovered(item: MediaItem, covered: (String) -> Boolean): Boolean {
        val parent = AlbumGrouping.parentFolderPath(item.path) ?: return false
        return covered(parent)
    }
}
