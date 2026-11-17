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
import android.provider.MediaStore
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class MediaUrisTest {
    @Test
    fun requestUsesTheImageOrVideoCollection() {
        val images = MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL)
        val videos = MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL)
        assertEquals(ContentUris.withAppendedId(images, 7), MediaUris.request(7, "image/jpeg"))
        assertEquals(ContentUris.withAppendedId(videos, 8), MediaUris.request(8, "video/mp4"))
        assertEquals(ContentUris.withAppendedId(videos, 9), MediaUris.request(9, "VIDEO/MP4"))
        val files = MediaStore.Files.getContentUri(MediaStore.VOLUME_EXTERNAL)
        assertEquals(false, MediaUris.request(7, "image/png").toString().startsWith(files.toString()))
    }
}
