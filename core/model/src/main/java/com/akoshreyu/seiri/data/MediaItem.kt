/*
 * Copyright (C) 2026 AkoShreyu
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.akoshreyu.seiri.data

data class MediaItem(
    val id: Long,
    val path: String,
    val displayName: String,
    val mimeType: String,
    val dateTakenMillis: Long,
    val dateModifiedMillis: Long,
    val durationMillis: Long,
    val isFavorite: Boolean,
    val isTrashed: Boolean,
    val contentUri: String,
    val sizeBytes: Long = 0L,
    val width: Int = 0,
    val height: Int = 0,
    val sidecarPath: String? = null,
    val sidecarMtimeMillis: Long = 0L,
    val sidecarSizeBytes: Long = 0L,
    val rating: String? = null,
    val tagCount: Int = 0,
    val hasSidecar: Boolean = false,
    /**
     * True when [tagCount] and [hasSidecar] came from the index.
     * A MediaStore row leaves this false, so a zero count is not a real "untagged" result.
     */
    val tagsKnown: Boolean = false,
) {
    val isVideo: Boolean get() = mimeType.startsWith("video/")

    /** [dateTakenMillis] when MediaStore has one, otherwise [dateModifiedMillis]. */
    fun sortTimeMillis(): Long = if (dateTakenMillis > 0L) dateTakenMillis else dateModifiedMillis
}

/** Older captures compare as less. Equal timestamps break ties toward the lower id. */
internal val BY_CAPTURE_TIME: Comparator<MediaItem> =
    compareBy<MediaItem> { it.sortTimeMillis() }.thenBy { it.id }

/** Newest capture first. Equal timestamps break ties toward the higher id. */
val NEWEST_FIRST: Comparator<MediaItem> = BY_CAPTURE_TIME.reversed()

fun Iterable<MediaItem>.newestOrNull(): MediaItem? = maxWithOrNull(BY_CAPTURE_TIME)
