/*
 * Copyright (C) 2026 AkoShreyu
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.akoshreyu.seiri.ui.search.tags

import com.akoshreyu.seiri.tags.search.ChipPolarity
import com.akoshreyu.seiri.tags.search.SearchGrammar
import java.util.PriorityQueue

/** A tag the directory can filter, sort, and turn into a search token. */
data class TagRef(
    val name: String,
    val displayName: String,
    val category: String,
    val count: Int,
)

data class TagDirectoryView(
    val chips: List<TagRef>,
    val tiles: List<TagRef>,
)

enum class TagSort {
    Count,
    Name,
}

/**
 * Most-used chips stay ordered by count. The tile grid follows [TagSort].
 * A search opens every selected tag at once; space-separated tokens are AND.
 */
object TagDirectory {
    const val CHIP_LIMIT = 12

    fun present(
        tags: List<TagRef>,
        query: String,
        sort: TagSort,
        chipLimit: Int = CHIP_LIMIT,
    ): TagDirectoryView {
        val positive = if (tags.all { it.count > 0 }) tags else tags.filter { it.count > 0 }
        val filtered = filter(positive, query)
        return TagDirectoryView(
            chips = mostUsed(filtered, chipLimit),
            tiles = sorted(filtered, sort),
        )
    }

    fun filter(tags: List<TagRef>, query: String): List<TagRef> {
        val needle = query.trim()
        if (needle.isEmpty()) return tags
        return tags.filter { tag -> matchesQuery(tag.displayName, tag.name, needle) }
    }

    internal fun matchesQuery(displayName: String, name: String, needle: String): Boolean {
        val shown = displayName.ifBlank { name }
        if (shown.contains(needle, ignoreCase = true)) return true
        if (name != shown && name.contains(needle, ignoreCase = true)) return true
        return name.contains('_') && name.replace('_', ' ').contains(needle, ignoreCase = true)
    }

    fun sorted(tags: List<TagRef>, sort: TagSort): List<TagRef> = when (sort) {
        TagSort.Count -> tags.sortedWith(byCount)
        TagSort.Name -> tags.sortedWith(byName)
    }

    fun mostUsed(tags: List<TagRef>, limit: Int): List<TagRef> {
        if (limit <= 0 || tags.isEmpty()) return emptyList()
        if (tags.size <= limit) return tags.sortedWith(byCount)
        val heap = PriorityQueue(limit, byCount.reversed())
        for (tag in tags) {
            if (heap.size < limit) {
                heap.add(tag)
            } else {
                val worst = heap.peek()
                if (worst != null && byCount.compare(tag, worst) < 0) {
                    heap.poll()
                    heap.add(tag)
                }
            }
        }
        return heap.sortedWith(byCount)
    }

    /** Stable AND query. Category, then name, so the same set always produces the same text. */
    fun andQuery(tags: Collection<TagRef>): String =
        tags.sortedWith(compareBy<TagRef> { it.category }.thenBy { it.name })
            .joinToString(" ") { SearchGrammar.tagToken(it.category, it.name) }

    /** Builds query honoring [ChipPolarity] for each selected tag: Include (""), Exclude ("-"), AnyOf ("~"). */
    fun buildQuery(selected: Map<TagRef, ChipPolarity>): String {
        if (selected.isEmpty()) return ""
        return selected.entries
            .sortedWith(compareBy<Map.Entry<TagRef, ChipPolarity>> { it.key.category }.thenBy { it.key.name })
            .joinToString(" ") { (ref, polarity) ->
                val token = SearchGrammar.tagToken(ref.category, ref.name)
                when (polarity) {
                    ChipPolarity.Include -> token
                    ChipPolarity.Exclude -> "-$token"
                    ChipPolarity.AnyOf -> "~$token"
                }
            }
    }

    private fun label(tag: TagRef): String = tag.displayName.ifBlank { tag.name }

    private val byCount = Comparator<TagRef> { a, b ->
        val countCmp = b.count.compareTo(a.count)
        if (countCmp != 0) return@Comparator countCmp
        val labelCmp = String.CASE_INSENSITIVE_ORDER.compare(label(a), label(b))
        if (labelCmp != 0) return@Comparator labelCmp
        val catCmp = a.category.compareTo(b.category)
        if (catCmp != 0) return@Comparator catCmp
        a.name.compareTo(b.name)
    }

    private val byName = Comparator<TagRef> { a, b ->
        val labelCmp = String.CASE_INSENSITIVE_ORDER.compare(label(a), label(b))
        if (labelCmp != 0) return@Comparator labelCmp
        val catCmp = a.category.compareTo(b.category)
        if (catCmp != 0) return@Comparator catCmp
        a.name.compareTo(b.name)
    }
}
