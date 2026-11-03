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

/**
 * Badge for a search cell.
 * The index overlay wins. A Room row uses its own counts when the overlay has not arrived.
 * A MediaStore row has [MediaItem.tagsKnown] false and must not paint a fake zero.
 */
fun displayedBadge(item: MediaItem, overlay: TagBadge?): TagBadge? {
    if (overlay != null) return overlay
    if (item.tagsKnown) return TagBadge(item.tagCount, item.hasSidecar)
    return null
}
