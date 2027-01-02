/*
 * Copyright (C) 2026 AkoShreyu
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.akoshreyu.seiri.data

import androidx.sqlite.db.SimpleSQLiteQuery
import com.akoshreyu.seiri.data.db.LibraryDao
import com.akoshreyu.seiri.data.db.SearchHit
import com.akoshreyu.seiri.data.db.TagSuggestion
import com.akoshreyu.seiri.tags.search.BoundQuery
import com.akoshreyu.seiri.tags.search.CompiledSql
import com.akoshreyu.seiri.tags.search.SearchChip
import com.akoshreyu.seiri.tags.search.SearchGrammar
import com.akoshreyu.seiri.tags.search.SearchLexicon
import com.akoshreyu.seiri.tags.search.SearchScope
import com.akoshreyu.seiri.tags.search.SearchSort
import com.akoshreyu.seiri.tags.search.SearchSql
import com.akoshreyu.seiri.tags.search.splitMix64

/** Runs a compiled search against the Room index. Callers stay off the main thread via Room. */
class SearchRunner(private val dao: LibraryDao) {
    /**
     * Returns null when the chips are not runnable or a tag id disappeared.
     * The database is not queried in that case.
     */
    fun prepare(
        chips: List<SearchChip>,
        lexicon: SearchLexicon,
        scope: SearchScope,
        folderId: Long?,
        sort: SearchSort,
        tagIds: (name: String, category: String?) -> List<Long>,
    ): BoundQuery? {
        val contradictions = SearchGrammar.contradictions(chips, lexicon)
        if (!SearchGrammar.canRun(chips, contradictions, scope)) return null
        if (chips.any { it is SearchChip.Invalid }) return null
        return SearchSql.bind(chips, scope, folderId, sort, tagIds)
    }

    suspend fun list(query: BoundQuery, randomSeed: Long = 0L): List<MediaItem> {
        val items = hits(SearchSql.compile(query))
        return if (query.sort == SearchSort.Random) {
            items.sortedWith(compareBy<MediaItem> { splitMix64(it.id xor randomSeed).toULong() }.thenBy { it.id })
        } else {
            items
        }
    }

    /**
     * Ids in [scope] with no sidecar. Uses the same binder as the search bar
     * (`tag_status:untagged`), so rows that are not loaded in the pager are included.
     */
    suspend fun untaggedIds(
        scope: SearchScope,
        folderId: Long?,
        lexicon: SearchLexicon,
        tagIds: (name: String, category: String?) -> List<Long>,
    ): List<Long> {
        val bound = prepare(
            chips = listOf(SearchChip.TagStatus(tagged = false)),
            lexicon = lexicon,
            scope = scope,
            folderId = folderId,
            sort = SearchSort.Newest,
            tagIds = tagIds,
        ) ?: return emptyList()
        return list(bound).map { it.id }
    }

    suspend fun page(query: BoundQuery, limit: Int, offset: Int): List<MediaItem> =
        hits(SearchSql.compile(query, limit, offset))

    suspend fun count(query: BoundQuery): Long {
        val compiled = SearchSql.compile(query)
        return dao.searchCount(SimpleSQLiteQuery(compiled.countStatement, compiled.countArgs.toTypedArray())).count
    }

    suspend fun suggest(
        category: String?,
        prefix: String,
        limit: Int = 8,
        scope: SearchScope = SearchScope.Global,
        folderId: Long? = null,
    ): List<TagSuggestion> {
        val (prefixLike, wordLike) = SearchSql.suggestionLikes(prefix)
        val mode = when (scope) {
            SearchScope.Favorites -> "favorites"
            SearchScope.Trash -> "trash"
            is SearchScope.Folder -> "folder"
            SearchScope.Global, SearchScope.All -> null
        }
        if (mode == null) {
            return dao.searchTagSuggestions(
                category = category.orEmpty(),
                prefix = prefix,
                prefixLike = prefixLike,
                wordLike = wordLike,
                limit = limit,
            )
        }
        if (mode == "folder" && folderId == null) return emptyList()
        return dao.searchTagSuggestionsInScope(
            category = category.orEmpty(),
            prefix = prefix,
            prefixLike = prefixLike,
            wordLike = wordLike,
            mode = mode,
            folderId = folderId ?: -1L,
            limit = limit,
        )
    }

    private suspend fun hits(compiled: CompiledSql): List<MediaItem> =
        dao.searchHits(SimpleSQLiteQuery(compiled.statement, compiled.args.toTypedArray())).map { it.toMediaItem() }
}

fun SearchHit.toMediaItem(): MediaItem = MediaItem(
    id = id,
    path = path,
    displayName = name,
    mimeType = mime,
    dateTakenMillis = dateTaken,
    dateModifiedMillis = dateModified,
    durationMillis = duration,
    isFavorite = isFavorite,
    isTrashed = isTrashed,
    contentUri = MediaUris.file(id),
    sizeBytes = size,
    width = width,
    height = height,
    sidecarPath = sidecarPath,
    rating = rating,
    tagCount = tagCount,
    hasSidecar = sidecarPath != null,
    tagsKnown = true,
)
