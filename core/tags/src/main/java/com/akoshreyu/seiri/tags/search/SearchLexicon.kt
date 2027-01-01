/*
 * Copyright (C) 2026 AkoShreyu
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.akoshreyu.seiri.tags.search

import com.akoshreyu.seiri.tags.TagNormalizer

/** Tag names and visible folder segments the parser is allowed to accept. */
class SearchLexicon(
    tags: Collection<TagHit>,
    folders: Collection<String> = emptyList(),
    private val folderLabels: Map<String, String> = emptyMap(),
) {
    data class TagHit(val name: String, val category: String)

    private val stored: List<TagHit> = tags.map {
        TagHit(TagNormalizer.normalize(it.name), it.category)
    }.distinct()
    private val byName: Map<String, Set<String>> = stored.groupBy { it.name }.mapValues { entry ->
        entry.value.map { it.category }.toSet()
    }
    private val folderNames: List<String> = folders.map { it.trim() }.filter { it.isNotEmpty() }.distinct()

    fun hasExact(name: String, category: String?): Boolean {
        val categories = byName[TagNormalizer.normalize(name)] ?: return false
        return category == null || category in categories
    }

    fun categoriesOf(name: String): Set<String> = byName[TagNormalizer.normalize(name)].orEmpty()

    /** Some stored tag name starts with [name] and continues past it. */
    fun hasLongerNamePrefix(name: String, category: String?): Boolean {
        val normalized = TagNormalizer.normalize(name)
        if (normalized.isEmpty()) return false
        return stored.any { hit ->
            (category == null || hit.category == category) &&
                hit.name.length > normalized.length &&
                hit.name.startsWith(normalized)
        }
    }

    /** [words] are already normalized. Returns how many form an existing tag, or 0. */
    fun longestWordCount(words: List<String>, category: String?): Int {
        if (words.isEmpty()) return 0
        for (length in words.size downTo 1) {
            if (hasExact(words.take(length).joinToString(" "), category)) return length
        }
        return 0
    }

    /** Remaining words are a proper name prefix of some tag, and not themselves a tag. */
    fun isProperPrefix(words: List<String>, category: String?): Boolean {
        if (words.isEmpty()) return false
        val name = words.joinToString(" ")
        if (name.isEmpty() || hasExact(name, category)) return false
        return hasLongerNamePrefix(name, category)
    }

    fun folderExists(name: String): Boolean {
        val wanted = name.trim().lowercase()
        if (wanted.isEmpty()) return false
        return folderNames.any { it.lowercase() == wanted }
    }

    /** Visible folder names the filter sheet can toggle. The value is the stored folder name. */
    fun folders(): List<String> = folderNames

    /** Every stored tag, for the Collections pin editor. */
    fun tagHits(): List<TagHit> = stored

    /** Chip text for [name]. Storage roots use their volume label; other folders keep [name]. */
    fun folderLabel(name: String): String = folderLabels[name] ?: name

    companion object {
        val EMPTY = SearchLexicon(emptyList())

        fun of(vararg tags: String, folders: List<String> = emptyList()): SearchLexicon {
            val hits = tags.map { raw ->
                val colon = raw.indexOf(':')
                val head = if (colon > 0) raw.substring(0, colon).lowercase() else ""
                val canonical = if (colon > 0) com.akoshreyu.seiri.tags.TagCategory.canonicalInput(head) else null
                if (canonical != null) {
                    TagHit(raw.substring(colon + 1), canonical)
                } else {
                    TagHit(raw, "general")
                }
            }
            return SearchLexicon(hits, folders)
        }
    }
}
