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
 * Long-press turns selection on. Tap toggles only while it is on.
 * Deselecting the last id, back, or clear turns it off.
 */
data class ItemSelection(
    val active: Boolean = false,
    val ids: Set<Long> = emptySet(),
) {
    fun longPress(id: Long): ItemSelection = copy(active = true, ids = ids + id)

    fun tap(id: Long): ItemSelection {
        if (!active) return this
        val next = if (id in ids) ids - id else ids + id
        if (next.isEmpty()) return clear()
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

/** Album paths chosen on the home grid. Same gestures as [ItemSelection]. */
data class AlbumSelection(
    val active: Boolean = false,
    val paths: Set<String> = emptySet(),
) {
    fun longPress(path: String): AlbumSelection = copy(active = true, paths = paths + path)

    fun tap(path: String): AlbumSelection {
        if (!active) return this
        val next = if (path in paths) paths - path else paths + path
        if (next.isEmpty()) return clear()
        return copy(paths = next)
    }

    fun clear(): AlbumSelection = AlbumSelection()
}
