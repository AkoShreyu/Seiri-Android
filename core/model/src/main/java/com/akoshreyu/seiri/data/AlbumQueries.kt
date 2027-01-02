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
 * SQL selection for one album page. Column names are passed in so this stays free of Android APIs.
 * Returns null when [key] is not an album this gallery can open.
 */
object AlbumQueries {
    fun pageSelection(
        key: String,
        hiddenFolders: Collection<String>,
        imageType: String,
        videoType: String,
        dataColumn: String = "_data",
        mediaTypeColumn: String = "media_type",
        favoriteColumn: String = "is_favorite",
        trashedColumn: String = "is_trashed",
    ): SqlSelection? {
        // Trash lives under dot paths on API 35–37. The trashed flag is the filter.
        // An explicit folder:<path> shortcut may open a hidden album directly.
        val visibility = if (key == AlbumSources.TRASH || AlbumSources.folderPath(key) != null) {
            null
        } else {
            FolderRules.visibilitySelection(dataColumn, hiddenFolders)
        }
        val type = SqlSelection("$mediaTypeColumn IN (?, ?)", listOf(imageType, videoType))
        val favorite = if (key == AlbumSources.FAVORITES) {
            SqlSelection("$favoriteColumn != 0", emptyList())
        } else {
            null
        }
        val trashed = if (key == AlbumSources.TRASH) {
            SqlSelection("$trashedColumn != 0", emptyList())
        } else {
            SqlSelection("$trashedColumn = 0", emptyList())
        }
        val folder = when (key) {
            AlbumSources.ALL, AlbumSources.FAVORITES, AlbumSources.TRASH -> null
            else -> {
                val path = AlbumSources.folderPath(key) ?: return null
                FolderRules.directChildrenSelection(dataColumn, path)
            }
        }
        return listOfNotNull(type, favorite, trashed, folder, visibility).reduce(SqlSelection::and)
    }
}

internal fun SqlSelection.and(other: SqlSelection): SqlSelection = SqlSelection(
    "($clause) AND (${other.clause})",
    args + other.args,
)
