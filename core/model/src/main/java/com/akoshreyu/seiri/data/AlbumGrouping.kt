/*
 * Copyright (C) 2026 AkoShreyu
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.akoshreyu.seiri.data

data class Album(
    val path: String,
    val name: String,
    val count: Int,
    val cover: MediaItem,
    val totalSizeBytes: Long = 0L,
    val untaggedCount: Int = 0,
    val columns: Int? = null,
    val backdropItemId: Long? = null,
    /** Set when [backdropItemId] still belongs to this folder. Otherwise the cover is shown. */
    val backdrop: MediaItem? = null,
)

/** Columns and backdrop stored on a folder row. */
data class FolderLayout(
    val columns: Int?,
    val backdropItemId: Long?,
)

/** Copies folder columns and backdrop onto matching albums. Paths missing from [byPath] stay as they are. */
fun overlayFolderLayout(albums: List<Album>, byPath: Map<String, FolderLayout>): List<Album> {
    if (byPath.isEmpty() || albums.isEmpty()) return albums
    val layouts = byPath.entries.associate { (path, layout) ->
        FolderRules.normalizeFolderPath(path) to layout
    }
    return albums.map { album ->
        val layout = layouts[FolderRules.normalizeFolderPath(album.path)] ?: return@map album
        val image = album.backdrop?.takeIf { it.id == layout.backdropItemId }
        album.copy(columns = layout.columns, backdropItemId = layout.backdropItemId, backdrop = image)
    }
}

object AlbumGrouping {
    fun parentFolderPath(path: String): String? {
        val normalized = FolderRules.normalizeFolderPath(path)
        val slash = normalized.lastIndexOf('/')
        if (slash <= 0) return null
        return normalized.substring(0, slash)
    }

    /** Groups [items] by parent folder. Cover is the newest item. Albums are newest-first. */
    fun group(
        items: List<MediaItem>,
        volumes: List<VolumeRoot> = emptyList(),
        internalStorageLabel: String = "",
    ): List<Album> {
        val grouped = LinkedHashMap<String, MutableList<MediaItem>>()
        for (item in items) {
            val parent = parentFolderPath(item.path) ?: continue
            grouped.getOrPut(parent) { mutableListOf() }.add(item)
        }
        return grouped.map { (path, group) ->
            val cover = group.maxWith(BY_CAPTURE_TIME)
            Album(
                path = path,
                name = AlbumNames.displayName(path, volumes, internalStorageLabel),
                count = group.size,
                cover = cover,
                totalSizeBytes = group.sumOf { it.sizeBytes },
                untaggedCount = group.count { !it.hasSidecar },
            )
        }.sortedWith(
            compareByDescending<Album> { it.cover.sortTimeMillis() }.thenBy { it.path },
        )
    }
}
