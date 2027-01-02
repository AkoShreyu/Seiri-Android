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
    /** Item the current drag started on. Null when no drag is in progress. */
    val anchorId: Long? = null,
    /** Ids this drag added. Leaving the range drops these and leaves earlier picks. */
    val gestureAdded: Set<Long> = emptySet(),
) {
    fun longPress(id: Long): ItemSelection = copy(
        active = true,
        ids = ids + id,
        anchorId = id,
        gestureAdded = setOf(id),
    )

    fun tap(id: Long): ItemSelection {
        if (!active) return this
        val base = endDrag()
        val next = if (id in base.ids) base.ids - id else base.ids + id
        if (next.isEmpty()) return clear()
        return base.copy(ids = next)
    }

    fun enter(): ItemSelection = copy(active = true)

    fun clear(): ItemSelection = ItemSelection()

    /** Adds [more], including ids that are not loaded in the grid. */
    fun select(more: Set<Long>): ItemSelection {
        if (!active) return this
        if (more.isEmpty()) return this
        return copy(ids = ids + more)
    }

    /**
     * Inclusive run of [order] from the anchor to [underId].
     * [order] is the loaded ids in visual order.
     */
    fun dragTo(order: List<Long>, underId: Long): ItemSelection {
        val anchor = anchorId ?: return this
        val from = order.indexOf(anchor)
        val to = order.indexOf(underId)
        if (from < 0 || to < 0) return this
        val start = minOf(from, to)
        val end = maxOf(from, to)
        val range = order.subList(start, end + 1).toSet()
        val kept = ids - gestureAdded
        return copy(ids = kept + range, gestureAdded = range - kept)
    }

    fun endDrag(): ItemSelection {
        if (anchorId == null && gestureAdded.isEmpty()) return this
        return copy(anchorId = null, gestureAdded = emptySet())
    }

    /**
     * Drops ids from [checked] that are no longer in [stillPresent].
     * Ids selected after [checked] was captured are left alone.
     */
    fun pruneAbsent(checked: Set<Long>, stillPresent: Set<Long>): ItemSelection {
        if (!active || checked.isEmpty()) return this
        val gone = checked - stillPresent
        if (gone.isEmpty()) return this
        val next = ids - gone
        if (next.isEmpty()) return ItemSelection()
        return copy(
            ids = next,
            anchorId = anchorId?.takeIf { it in next },
            gestureAdded = gestureAdded - gone,
        )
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
