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
 * Album summaries for the home screen. This never contains the photo list.
 * [Album.untaggedCount] is -1 until the tag index has a count for that folder.
 */
data class LibraryBrowse(
    val loading: Boolean = true,
    val allCount: Int = 0,
    val allSizeBytes: Long = 0L,
    val allCover: MediaItem? = null,
    val favoritesCount: Int = 0,
    val favoritesSizeBytes: Long = 0L,
    val favoritesCover: MediaItem? = null,
    val trashCount: Int = 0,
    val trashSizeBytes: Long = 0L,
    val trashCover: MediaItem? = null,
    val albums: List<Album> = emptyList(),
    val pinnedPaths: List<String> = emptyList(),
    val volumeRoots: List<VolumeRoot> = emptyList(),
    val internalStorageLabel: String = "",
)
