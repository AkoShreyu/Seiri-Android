/*
 * Copyright (C) 2026 AkoShreyu
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.akoshreyu.seiri.data

import com.akoshreyu.seiri.data.db.LibraryDao
import com.akoshreyu.seiri.data.db.TagHit
import com.akoshreyu.seiri.tags.TagSuggestions

class TagIndex(private val dao: LibraryDao) {
    suspend fun itemsWithTag(name: String, category: String): List<Long> = dao.itemIdsWithTag(name, category)

    suspend fun suggest(prefix: String, limit: Int = 12): List<TagHit> {
        val match = TagSuggestions.matchExpression(prefix) ?: return emptyList()
        return dao.suggest(match, limit)
    }
}
