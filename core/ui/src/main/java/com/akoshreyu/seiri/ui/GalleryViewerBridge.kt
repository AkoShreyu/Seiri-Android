/*
 * Copyright (C) 2026 AkoShreyu
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.akoshreyu.seiri.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.geometry.Rect

/**
 * High-performance, zero-recomposition bridge connecting the persistent gallery grid
 * with the viewer overlay to drive fluid shared-element expand and shrink animations.
 */
class GalleryViewerBridge {
    /** The window bounding box of the thumbnail in its grid slot (used for enter fallback and exit shrink). */
    var originBounds by mutableStateOf<Rect?>(null)

    /** Optional live-scaled window bounds when handing off mid-pinch into the viewer. */
    var enterBounds by mutableStateOf<Rect?>(null)

    /** Corner radius (in dp) of the origin thumbnail slot (e.g. 12.dp in Masonry, 0.dp otherwise). */
    var originCornerDp by mutableStateOf(0f)

    /** Map of active thumbnail IDs to their window coordinates. */
    private val thumbnailBounds = mutableMapOf<Long, Rect>()

    /** Updates a thumbnail's window bounds. */
    fun setThumbnailBounds(id: Long, bounds: Rect) {
        thumbnailBounds[id] = bounds
    }

    /** Removes a thumbnail's recorded bounds when unmounted. */
    fun removeThumbnailBounds(id: Long) {
        thumbnailBounds.remove(id)
    }

    /** Returns the current window bounds for the given media ID, or null if off-screen. */
    fun getThumbnailBounds(id: Long): Rect? = thumbnailBounds[id]

    /** Legacy helper for closure registration. */
    fun registerThumbnail(id: Long, boundsProvider: () -> Rect?) {
        boundsProvider()?.let { thumbnailBounds[id] = it }
    }

    fun unregisterThumbnail(id: Long) {
        thumbnailBounds.remove(id)
    }
}

val LocalGalleryViewerBridge = staticCompositionLocalOf { GalleryViewerBridge() }
