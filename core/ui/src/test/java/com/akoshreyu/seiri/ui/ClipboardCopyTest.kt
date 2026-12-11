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
import org.junit.Assert.assertNull
import org.junit.Test

class ClipboardCopyTest {
    @Test
    fun clipboardRequiresEverySelectedId() {
        val first = item(1)
        val second = item(2)
        val third = item(3)
        assertEquals(listOf(first, third), ClipboardCopy.itemsForClipboard(setOf(1L, 3L), listOf(first, third)))
        assertNull(ClipboardCopy.itemsForClipboard(setOf(1L, 2L, 3L), listOf(first)))
        assertNull(ClipboardCopy.itemsForClipboard(emptySet(), emptyList()))
        assertNull(ClipboardCopy.itemsForClipboard(setOf(1L), listOf(first, second)))
    }

    private fun item(id: Long) = MediaItem(
        id = id,
        path = "/p/$id",
        displayName = "$id.jpg",
        mimeType = "image/jpeg",
        dateTakenMillis = 1,
        dateModifiedMillis = 1,
        durationMillis = 0,
        isFavorite = false,
        isTrashed = false,
        contentUri = "content://media/$id",
    )
}
