/*
 * Copyright (C) 2026 AkoShreyu
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.akoshreyu.seiri.data

import android.content.IntentSender

/** One MediaStore row after a rename, scan, or flag change. */
data class StoredFile(
    val id: Long,
    val path: String,
    val name: String,
    val favorite: Boolean,
    val trashed: Boolean,
    val mime: String = "",
)

/** An indexed item passed to a MediaStore favorite, trash, or delete request. */
data class MediaRef(val id: Long, val mime: String)

/** What the media store did, or a system request the screen still has to launch. */
sealed interface MediaStep {
    data class Applied(val rows: List<StoredFile>) : MediaStep
    data class Launch(val sender: IntentSender) : MediaStep
    data class Failed(val message: String) : MediaStep
}

/**
 * MediaStore favourite, trash, delete, and display-name update.
 * A fake applies the change itself. The Android port returns [MediaStep.Launch].
 */
interface MediaPort {
    /** Display-name update that keeps or replaces the id. Null when the store did not change the row. */
    fun tryRename(id: Long, displayName: String): StoredFile?

    /**
     * Moves the row by [relativePath] (with a trailing slash). Null when the store did not move it,
     * so the caller falls back to a filesystem move plus [scan].
     */
    fun tryMove(id: Long, displayName: String, relativePath: String): StoredFile? = null

    /** Id and path after a filesystem rename. Null when the store does not see [path]. */
    fun scan(path: String): StoredFile?

    fun snapshot(id: Long): StoredFile?

    fun favorite(items: List<MediaRef>, favorite: Boolean): MediaStep

    fun trash(items: List<MediaRef>, trash: Boolean): MediaStep

    fun delete(items: List<MediaRef>): MediaStep
}
