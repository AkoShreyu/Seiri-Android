/*
 * Copyright (C) 2026 AkoShreyu
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.akoshreyu.seiri.data

data class ScannedMedia(
    val id: Long,
    val path: String,
    val displayName: String,
    val mimeType: String,
    val sizeBytes: Long,
    val width: Int,
    val height: Int,
    val dateTakenMillis: Long,
    val dateModifiedMillis: Long,
    val durationMillis: Long,
    val isFavorite: Boolean,
    val isTrashed: Boolean,
)

data class SidecarStat(
    val path: String?,
    val mtimeMillis: Long,
    val sizeBytes: Long,
) {
    val exists: Boolean get() = path != null
}

interface SidecarStore {
    fun stat(mediaPath: String): SidecarStat
    fun read(mediaPath: String): String
}

data class FolderSync(
    val hiddenPaths: Set<String>,
    val pinnedPaths: List<String>,
)
