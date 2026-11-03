/*
 * Copyright (C) 2026 AkoShreyu
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.akoshreyu.seiri.data

/**
 * MediaStore ids chosen from a grid.
 * Long-press turns selection on. Tap toggles only while it is on. Back or clear turns it off.
 */
data class ItemSelection(
    val active: Boolean = false,
    val ids: Set<Long> = emptySet(),
) {
    fun longPress(id: Long): ItemSelection = copy(active = true, ids = ids + id)

    fun tap(id: Long): ItemSelection {
        if (!active) return this
        val next = if (id in ids) ids - id else ids + id
        return copy(ids = next)
    }

    fun clear(): ItemSelection = ItemSelection()

    /** Adds [more], including ids that are not loaded in the grid. */
    fun select(more: Set<Long>): ItemSelection {
        if (!active) return this
        if (more.isEmpty()) return this
        return copy(ids = ids + more)
    }
}
