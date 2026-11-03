/*
 * Copyright (C) 2026 AkoShreyu
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.akoshreyu.seiri.tags

/** Category plus the normalized prefix used to query indexed tags. */
data class TagPrefix(
    val category: String,
    val prefix: String,
)

/** One tag to add. [name] is already normalized, and a rating name is canonical. */
data class TagEntry(
    val category: String,
    val name: String,
)

sealed interface ParsedTagInput {
    data class Apply(val entries: List<TagEntry>) : ParsedTagInput
    data object Empty : ParsedTagInput
    data object UnknownRating : ParsedTagInput
}

object TagInput {
    /**
     * Each comma-separated entry is parsed on its own. `character:`, `rating:`, and `general:`
     * apply only to that entry; an entry without a prefix is a general tag. One field can
     * therefore add several categories. An unknown rating rejects the whole input. When several
     * ratings are present, the last one is kept.
     */
    fun parse(raw: String): ParsedTagInput {
        if (raw.isBlank()) return ParsedTagInput.Empty
        val entries = ArrayList<TagEntry>()
        var ratingIndex = -1
        for (part in raw.split(',')) {
            val split = splitEntry(part)
            if (split.category == TagCategory.RATING) {
                if (split.value.isBlank()) continue
                val canonical = TagNormalizer.canonicalRating(split.value) ?: return ParsedTagInput.UnknownRating
                if (ratingIndex >= 0) entries.removeAt(ratingIndex)
                ratingIndex = entries.size
                entries += TagEntry(TagCategory.RATING, canonical)
                continue
            }
            val name = TagNormalizer.normalize(split.value)
            if (name.isEmpty()) continue
            val entry = TagEntry(split.category, name)
            if (entry in entries) continue
            entries += entry
        }
        if (entries.isEmpty()) return ParsedTagInput.Empty
        return ParsedTagInput.Apply(entries)
    }

    /**
     * Prefix the suggestion list should match. Only the entry after the last comma is used, and
     * only that entry's own prefix selects the category. An explicit prefix with nothing after
     * the colon still selects that category.
     */
    fun suggestionQuery(raw: String): TagPrefix? {
        if (raw.isBlank()) return null
        val split = splitEntry(raw.substringAfterLast(','))
        val prefix = TagNormalizer.normalize(split.value)
        if (!split.explicit && prefix.isEmpty()) return null
        return TagPrefix(split.category, prefix)
    }

    private data class Split(val category: String, val value: String, val explicit: Boolean)

    private fun splitEntry(raw: String): Split {
        val trimmed = raw.trim()
        val colon = trimmed.indexOf(':')
        if (colon > 0) {
            val head = trimmed.substring(0, colon).trim().lowercase()
            val value = trimmed.substring(colon + 1)
            if (head == TagCategory.CHARACTER || head == TagCategory.RATING || head == TagCategory.GENERAL) {
                return Split(head, value, explicit = true)
            }
        }
        return Split(TagCategory.GENERAL, raw, explicit = false)
    }
}
