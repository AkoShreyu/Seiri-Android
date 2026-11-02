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

sealed interface ParsedTagInput {
    data class Apply(val category: String, val names: List<String>) : ParsedTagInput
    data object Empty : ParsedTagInput
    data object UnknownRating : ParsedTagInput
}

object TagInput {
    /**
     * Plain text adds general tags. `character:x` adds characters. `rating:x` replaces the rating.
     * Short ratings (g/s/q/e) and full names are accepted. Commas separate tags in one entry.
     */
    fun parse(raw: String): ParsedTagInput {
        if (raw.isBlank()) return ParsedTagInput.Empty
        val split = split(raw)
        if (split.category == TagCategory.RATING) {
            if (split.value.isBlank()) return ParsedTagInput.Empty
            val canonical = TagNormalizer.canonicalRating(split.value) ?: return ParsedTagInput.UnknownRating
            return ParsedTagInput.Apply(TagCategory.RATING, listOf(canonical))
        }
        val names = split.value.split(',').map(TagNormalizer::normalize).filter { it.isNotEmpty() }.distinct()
        if (names.isEmpty()) return ParsedTagInput.Empty
        return ParsedTagInput.Apply(split.category, names)
    }

    /**
     * Prefix the suggestion list should match. An explicit `character:` or `rating:` with nothing
     * after the colon still selects that category. The token after the last comma is the prefix
     * while the user is adding several tags.
     */
    fun suggestionQuery(raw: String): TagPrefix? {
        if (raw.isBlank()) return null
        val split = split(raw)
        val token = if (split.category == TagCategory.RATING) {
            split.value
        } else {
            split.value.substringAfterLast(',')
        }
        val prefix = TagNormalizer.normalize(token)
        if (!split.explicit && prefix.isEmpty()) return null
        return TagPrefix(split.category, prefix)
    }

    private data class Split(val category: String, val value: String, val explicit: Boolean)

    private fun split(raw: String): Split {
        val trimmed = raw.trimStart()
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
