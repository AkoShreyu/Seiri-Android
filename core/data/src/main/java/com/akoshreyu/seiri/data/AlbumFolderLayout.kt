/*
 * Copyright (C) 2026 AkoShreyu
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.akoshreyu.seiri.data

import com.akoshreyu.seiri.data.db.ItemEntity
import com.akoshreyu.seiri.data.db.LibraryDao

internal fun ItemEntity.toMediaItem(): MediaItem = MediaItem(
    id = id,
    path = path,
    displayName = name,
    mimeType = mime,
    dateTakenMillis = dateTaken,
    dateModifiedMillis = dateModified,
    durationMillis = duration,
    isFavorite = isFavorite,
    isTrashed = isTrashed,
    contentUri = MediaUris.file(id),
    sizeBytes = size,
    width = width,
    height = height,
    sidecarPath = sidecarPath,
    sidecarMtimeMillis = sidecarMtime,
    sidecarSizeBytes = sidecarSize,
    rating = rating,
    tagCount = tagCount,
    hasSidecar = sidecarPath != null,
    tagsKnown = true,
)

/** Null columns means Auto. Values other than null or 2..8 are ignored. */
internal suspend fun LibraryDao.setAlbumColumns(path: String, columns: Int?): Boolean {
    val folder = FolderRules.normalizeFolderPath(path)
    if (folder.isEmpty() || (columns != null && columns !in 2..8)) return false
    val row = folderByPath(folder) ?: return false
    if (row.columns != columns) updateFolder(row.copy(columns = columns))
    return true
}

/** Null clears the backdrop. An item from another folder is ignored. */
internal suspend fun LibraryDao.setAlbumBackdrop(path: String, itemId: Long?): Boolean {
    val folder = FolderRules.normalizeFolderPath(path)
    if (folder.isEmpty()) return false
    val row = folderByPath(folder) ?: return false
    if (itemId != null) {
        val item = item(itemId) ?: return false
        val parent = AlbumGrouping.parentFolderPath(item.path)?.let(FolderRules::normalizeFolderPath)
        if (item.isTrashed || parent != folder) return false
    }
    if (row.backdropItemId != itemId) updateFolder(row.copy(backdropItemId = itemId))
    return true
}
