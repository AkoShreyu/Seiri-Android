/*
 * Copyright (C) 2026 AkoShreyu
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.akoshreyu.seiri.data

sealed interface AlbumTitle {
    data object All : AlbumTitle
    data object Favorites : AlbumTitle
    data object Trash : AlbumTitle
    data class Folder(val name: String) : AlbumTitle
}

object AlbumSources {
    const val ALL = "all"
    const val FAVORITES = "favorites"
    const val TRASH = "trash"
    private const val FOLDER_PREFIX = "folder:"

    fun folder(path: String): String = FOLDER_PREFIX + FolderRules.normalizeFolderPath(path)

    fun folderPath(key: String): String? {
        if (!key.startsWith(FOLDER_PREFIX)) return null
        return FolderRules.normalizeFolderPath(key.removePrefix(FOLDER_PREFIX)).takeIf { it.isNotEmpty() }
    }

    fun titleOf(
        key: String,
        volumes: List<VolumeRoot> = emptyList(),
        internalStorageLabel: String = "",
    ): AlbumTitle = when (key) {
        ALL -> AlbumTitle.All
        FAVORITES -> AlbumTitle.Favorites
        TRASH -> AlbumTitle.Trash
        else -> {
            val path = FolderRules.normalizeFolderPath(key.removePrefix(FOLDER_PREFIX))
            AlbumTitle.Folder(AlbumNames.displayName(path, volumes, internalStorageLabel))
        }
    }

    fun items(key: String, items: List<MediaItem>): List<MediaItem> {
        val filtered = when (key) {
            ALL -> items.filter { !it.isTrashed }
            FAVORITES -> items.filter { it.isFavorite && !it.isTrashed }
            TRASH -> items.filter { it.isTrashed }
            else -> {
                if (!key.startsWith(FOLDER_PREFIX)) return emptyList()
                val folder = FolderRules.normalizeFolderPath(key.removePrefix(FOLDER_PREFIX))
                items.filter { item ->
                    !item.isTrashed && AlbumGrouping.parentFolderPath(item.path) == folder
                }
            }
        }
        return filtered.sortedWith(NEWEST_FIRST)
    }
}
