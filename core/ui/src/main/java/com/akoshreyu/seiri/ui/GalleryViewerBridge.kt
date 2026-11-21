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
    /** The window bounding box of the thumbnail that was tapped to open the viewer. */
    var originBounds by mutableStateOf<Rect?>(null)

    /** Map of active thumbnail IDs to their window coordinate evaluators. */
    private val thumbnailBoundsProviders = mutableMapOf<Long, () -> Rect?>()

    /** Registers a thumbnail's dynamic window bounds provider. */
    fun registerThumbnail(id: Long, boundsProvider: () -> Rect?) {
        thumbnailBoundsProviders[id] = boundsProvider
    }

    /** Unregisters a thumbnail when unmounted or recycled. */
    fun unregisterThumbnail(id: Long) {
        thumbnailBoundsProviders.remove(id)
    }

    /** Returns the current window bounds for the given media ID, or null if off-screen. */
    fun getThumbnailBounds(id: Long): Rect? = thumbnailBoundsProviders[id]?.invoke()
}

val LocalGalleryViewerBridge = staticCompositionLocalOf { GalleryViewerBridge() }
