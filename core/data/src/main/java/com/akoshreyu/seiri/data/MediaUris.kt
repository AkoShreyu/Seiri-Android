/*
 * Copyright (C) 2026 AkoShreyu
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.akoshreyu.seiri.data

import android.content.ContentUris
import android.net.Uri
import android.provider.MediaStore

object MediaUris {
    fun file(id: Long): String = ContentUris.withAppendedId(
        MediaStore.Files.getContentUri(MediaStore.VOLUME_EXTERNAL),
        id,
    ).toString()

    /**
     * Favorite, trash, and delete requests reject [MediaStore.Files] URIs.
     * Images and videos each need their own collection, chosen from the mime type.
     */
    fun request(id: Long, mime: String): Uri {
        val collection = if (mime.startsWith("video/", ignoreCase = true)) {
            MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL)
        } else {
            MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL)
        }
        return ContentUris.withAppendedId(collection, id)
    }
}
