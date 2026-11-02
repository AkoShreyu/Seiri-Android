/*
 * Copyright (C) 2026 AkoShreyu
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.akoshreyu.seiri.tags

/**
 * Canonical sidecar. Names are already normalized: underscores are spaces, and that is how they
 * are written back. Line 1 is the rating, then an optional character line, then general tags.
 */
data class SidecarDocument(
    val rating: String?,
    val characters: List<String>,
    val general: List<String>,
) {
    fun add(category: String, names: List<String>): SidecarDocument = when (category) {
        TagCategory.RATING -> {
            val rating = names.singleOrNull()?.let(TagNormalizer::canonicalRating) ?: return this
            copy(rating = rating)
        }
        TagCategory.CHARACTER -> copy(characters = appendUnique(characters, names))
        TagCategory.GENERAL -> copy(general = appendUnique(general, names))
        else -> this
    }

    fun remove(category: String, name: String): SidecarDocument {
        val normalized = TagNormalizer.normalize(name)
        if (normalized.isEmpty()) return this
        return when (category) {
            TagCategory.CHARACTER -> copy(characters = characters.filterNot { it == normalized })
            TagCategory.GENERAL -> copy(general = general.filterNot { it == normalized })
            else -> this
        }
    }

    companion object {
        fun create(rating: String): SidecarDocument? {
            val canonical = TagNormalizer.canonicalRating(rating) ?: return null
            return SidecarDocument(rating = canonical, characters = emptyList(), general = emptyList())
        }

        fun fromParsed(parsed: ParsedSidecar) = SidecarDocument(
            rating = parsed.rating,
            characters = parsed.characters.map { it.name },
            general = parsed.general.map { it.name },
        )
    }
}

object SidecarSerializer {
    fun serialize(document: SidecarDocument): String = buildString {
        val rating = document.rating
        if (rating != null) {
            append("rating: ")
            append(rating)
            append('\n')
        }
        if (document.characters.isNotEmpty()) {
            append("character: ")
            append(document.characters.joinToString(", "))
            append('\n')
        }
        if (document.general.isNotEmpty()) {
            append(document.general.joinToString(", "))
            append('\n')
        }
    }
}

private fun appendUnique(existing: List<String>, names: List<String>): List<String> {
    if (names.isEmpty()) return existing
    val result = ArrayList<String>(existing.size + names.size)
    result += existing
    for (raw in names) {
        val name = TagNormalizer.normalize(raw)
        if (name.isEmpty() || name in result) continue
        result += name
    }
    return if (result.size == existing.size) existing else result
}
