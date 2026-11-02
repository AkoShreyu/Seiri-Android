/*
 * Copyright (C) 2026 AkoShreyu
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.akoshreyu.seiri.tags

data class TagLabel(val name: String, val label: String)

data class ParsedSidecar(
    val rating: String?,
    val ratingLabel: String?,
    val characters: List<TagLabel>,
    val general: List<TagLabel>,
    val hasCharacterLine: Boolean,
) {
    /** Rating, character names, and general tags. Duplicates inside one file are already collapsed. */
    val tagCount: Int
        get() = (if (rating != null) 1 else 0) + characters.size + general.size
}

object SidecarParser {
    fun parse(text: String): ParsedSidecar {
        val characters = LinkedHashMap<String, String>()
        val general = LinkedHashMap<String, String>()
        var rating: String? = null
        var ratingLabel: String? = null
        var hasCharacterLine = false

        val body = text.removePrefix("\uFEFF")
        for (rawLine in body.split('\n')) {
            val line = rawLine.trim().trimEnd('\r').trim()
            if (line.isEmpty()) continue
            val ratingValue = headerValue(line, "rating")
            if (ratingValue != null) {
                val canonical = TagNormalizer.canonicalRating(ratingValue)
                if (canonical != null) {
                    rating = canonical
                    ratingLabel = ratingValue.trim()
                }
                continue
            }
            val characterValue = headerValue(line, "character")
            if (characterValue != null) {
                // The character line ends at the newline. The next line is general tags.
                hasCharacterLine = true
                addCommaSeparated(characterValue, characters)
                continue
            }
            addCommaSeparated(line, general)
        }

        return ParsedSidecar(
            rating = rating,
            ratingLabel = ratingLabel,
            characters = characters.map { TagLabel(it.key, it.value) },
            general = general.map { TagLabel(it.key, it.value) },
            hasCharacterLine = hasCharacterLine,
        )
    }

    private fun headerValue(line: String, name: String): String? {
        val prefix = "$name:"
        if (!line.startsWith(prefix, ignoreCase = true)) return null
        return line.substring(prefix.length)
    }

    private fun addCommaSeparated(line: String, into: LinkedHashMap<String, String>) {
        for (piece in line.split(',')) {
            val label = piece.trim()
            if (label.isEmpty()) continue
            val name = TagNormalizer.normalize(label)
            if (name.isEmpty()) continue
            into.putIfAbsent(name, label)
        }
    }
}
