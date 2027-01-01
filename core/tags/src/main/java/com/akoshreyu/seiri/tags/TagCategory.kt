/*
 * Copyright (C) 2026 AkoShreyu
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.akoshreyu.seiri.tags

object TagCategory {
    const val GENERAL = "general"
    const val ARTIST = "artist"
    const val FRANCHISE = "franchise"
    const val CHARACTER = "character"
    const val META = "meta"
    const val RATING = "rating"

    /** Non-rating tag categories used for indexing, search, and tag counts. */
    val TAG_CATEGORIES: List<String> = listOf(CHARACTER, FRANCHISE, ARTIST, META, GENERAL)

    /** Display order for viewer and catalog UI. */
    val DISPLAY_ORDER: List<String> = listOf(RATING, ARTIST, FRANCHISE, CHARACTER, META, GENERAL)

    /** Every canonical category including rating. */
    val ALL: List<String> = listOf(RATING) + TAG_CATEGORIES

    fun isTagCategory(category: String): Boolean = category in TAG_CATEGORIES

    /** Maps a user-typed prefix (`franchise:` / `series:` / etc.) to its canonical category. */
    fun canonicalInput(raw: String): String? = when (raw.trim().lowercase()) {
        RATING -> RATING
        ARTIST -> ARTIST
        FRANCHISE, "series" -> FRANCHISE
        CHARACTER -> CHARACTER
        META -> META
        GENERAL -> GENERAL
        else -> null
    }
}
