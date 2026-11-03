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
import com.akoshreyu.seiri.data.TagBadge
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DisplayedBadgeTest {
    @Test
    fun mediaStoreRowWithoutAnOverlayDrawsNothing() {
        assertNull(displayedBadge(item(tagsKnown = false), overlay = null))
    }

    @Test
    fun overlayWinsForAMediaStoreRow() {
        val overlay = TagBadge(tagCount = 6, hasSidecar = true)
        assertEquals(overlay, displayedBadge(item(tagsKnown = false), overlay))
    }

    @Test
    fun roomRowKeepsItsCountsWhenTheOverlayIsMissing() {
        assertEquals(
            TagBadge(tagCount = 4, hasSidecar = true),
            displayedBadge(item(tagCount = 4, hasSidecar = true, tagsKnown = true), overlay = null),
        )
    }

    private fun item(
        tagCount: Int = 0,
        hasSidecar: Boolean = false,
        tagsKnown: Boolean = false,
    ) = MediaItem(
        id = 1,
        path = "/storage/emulated/0/Pictures/a.jpg",
        displayName = "a.jpg",
        mimeType = "image/jpeg",
        dateTakenMillis = 1,
        dateModifiedMillis = 1,
        durationMillis = 0,
        isFavorite = false,
        isTrashed = false,
        contentUri = "content://media/external/file/1",
        tagCount = tagCount,
        hasSidecar = hasSidecar,
        tagsKnown = tagsKnown,
    )
}
