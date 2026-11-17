/*
 * Copyright (C) 2026 AkoShreyu
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.akoshreyu.seiri.ui.viewer

import com.akoshreyu.seiri.data.MediaItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VideoPlayerTest {
    @Test
    fun shouldPlayIsTrueOnlyForASettledVideo() {
        val video = item("video/mp4")
        val photo = item("image/jpeg")
        assertTrue(shouldPlay(video, pageSettled = true))
        assertFalse(shouldPlay(video, pageSettled = false))
        assertFalse(shouldPlay(photo, pageSettled = true))
        assertFalse(shouldPlay(photo, pageSettled = false))
    }

    @Test
    fun formatClockMapsZeroAndSixtyFiveSeconds() {
        assertEquals("0:00", formatClock(0))
        assertEquals("1:05", formatClock(65_000))
    }

    private fun item(mime: String) = MediaItem(
        id = 1,
        path = "/storage/emulated/0/DCIM/Camera/item",
        displayName = "item",
        mimeType = mime,
        dateTakenMillis = 0,
        dateModifiedMillis = 0,
        durationMillis = 65_000,
        isFavorite = false,
        isTrashed = false,
        contentUri = "content://media/external/file/1",
    )
}
