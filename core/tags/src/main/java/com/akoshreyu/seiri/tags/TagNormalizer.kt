/*
 * Copyright (C) 2026 AkoShreyu
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.akoshreyu.seiri.tags

object TagNormalizer {
    private val whitespace = Regex("\\s+")
    private val ratings = mapOf(
        "g" to "general",
        "general" to "general",
        "s" to "sensitive",
        "sensitive" to "sensitive",
        "q" to "questionable",
        "questionable" to "questionable",
        "e" to "explicit",
        "explicit" to "explicit",
    )

    fun normalize(raw: String): String =
        raw.trim().lowercase().replace('_', ' ').replace(whitespace, " ").trim()

    /** Canonical rating, or null when [raw] is not one of the four ratings. */
    fun canonicalRating(raw: String): String? = ratings[normalize(raw)]
}
