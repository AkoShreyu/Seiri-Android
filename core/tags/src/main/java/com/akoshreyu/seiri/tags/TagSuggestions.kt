/*
 * Copyright (C) 2026 AkoShreyu
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.akoshreyu.seiri.tags

object TagSuggestions {
    /**
     * FTS4 MATCH expression. Each word of [prefix] must be the start of a token,
     * so `blue` matches `blue eyes` and `ganyu` matches `ganyu (genshin impact)`.
     */
    fun matchExpression(prefix: String): String? {
        val normalized = TagNormalizer.normalize(prefix)
        if (normalized.isEmpty()) return null
        val terms = normalized.split(' ').mapNotNull { word ->
            val cleaned = word.replace(Regex("""["*:^]"""), "")
            if (cleaned.isEmpty()) null else "$cleaned*"
        }
        if (terms.isEmpty()) return null
        return terms.joinToString(" ")
    }
}
