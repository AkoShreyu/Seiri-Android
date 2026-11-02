/*
 * Copyright (C) 2026 AkoShreyu
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.akoshreyu.seiri.ui

import com.akoshreyu.seiri.data.MediaItem
import org.junit.Assert.assertEquals
import org.junit.Test

class MediaThumbnailTest {
    @Test
    fun coverLoadsFromTheMediaStoreUriNotTheFilesystemPath() {
        val item = MediaItem(
            id = 4,
            path = "/storage/emulated/0/Twitter/a.jpg",
            displayName = "a.jpg",
            mimeType = "image/jpeg",
            dateTakenMillis = 9,
            dateModifiedMillis = 9,
            durationMillis = 0,
            isFavorite = false,
            isTrashed = false,
            contentUri = "content://media/external/file/4",
        )
        assertEquals("content://media/external/file/4", thumbnailModel(item))
        assertEquals("4:9", thumbnailCacheKey(item))
    }
}
