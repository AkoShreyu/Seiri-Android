/*
 * Copyright (C) 2026 AkoShreyu
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.akoshreyu.seiri.tags.search

/** Scope after the album path has been resolved to a folder id. */
sealed interface BoundScope {
    data object Library : BoundScope
    data object Favorites : BoundScope
    data object Trash : BoundScope
    data class Folder(val folderId: Long) : BoundScope
}

/** Filters with tag ids already resolved. User text is carried as values, never spliced into SQL. */
data class BoundQuery(
    val scope: BoundScope,
    val includeGroups: List<List<Long>> = emptyList(),
    val excludeGroups: List<List<Long>> = emptyList(),
    val anyOfIds: List<Long> = emptyList(),
    val ratingsInclude: List<String> = emptyList(),
    val ratingsExclude: List<String> = emptyList(),
    val fileInclude: List<String> = emptyList(),
    val fileExclude: List<String> = emptyList(),
    val typesInclude: List<String> = emptyList(),
    val typesExclude: List<String> = emptyList(),
    val extensionsInclude: List<String> = emptyList(),
    val extensionsExclude: List<String> = emptyList(),
    val size: ValueBounds = ValueBounds(),
    val modified: ValueBounds = ValueBounds(),
    val taken: ValueBounds = ValueBounds(),
    val foldersInclude: List<String> = emptyList(),
    val foldersExclude: List<String> = emptyList(),
    val tagged: Boolean? = null,
    val tagCount: ValueBounds = ValueBounds(),
    val favorite: Boolean? = null,
    val sort: SearchSort = SearchSort.Newest,
)

data class CompiledSql(
    val statement: String,
    val args: List<Any>,
    val countStatement: String,
    val countArgs: List<Any>,
)

object SearchSql {
    private val columns = listOf(
        "items.id", "items.path", "items.name", "items.mime", "items.type", "items.size",
        "items.width", "items.height", "items.date_taken", "items.date_modified",
        "items.duration", "items.is_favorite", "items.is_trashed",
        "items.sidecar_path", "items.rating", "items.tag_count",
    ).joinToString(", ")

    /**
     * Resolves tag names to ids. Returns null when a tag chip has no id, so the caller can
     * refuse the query instead of running a weaker one.
     */
    fun bind(
        chips: List<SearchChip>,
        scope: SearchScope,
        folderId: Long?,
        sort: SearchSort,
        tagIds: (name: String, category: String?) -> List<Long>,
    ): BoundQuery? {
        val boundScope = when (scope) {
            SearchScope.Global, SearchScope.All -> BoundScope.Library
            SearchScope.Favorites -> BoundScope.Favorites
            SearchScope.Trash -> BoundScope.Trash
            is SearchScope.Folder -> folderId?.let { BoundScope.Folder(it) } ?: return null
        }
        val includes = ArrayList<List<Long>>()
        val excludes = ArrayList<List<Long>>()
        val anyOf = ArrayList<Long>()
        for (chip in chips.filterIsInstance<SearchChip.Tag>()) {
            val ids = tagIds(chip.name, chip.category).distinct()
            if (ids.isEmpty()) return null
            when (chip.polarity) {
                ChipPolarity.Include -> includes += ids
                ChipPolarity.Exclude -> excludes += ids
                ChipPolarity.AnyOf -> anyOf += ids
            }
        }
        val size = fold(chips.filterIsInstance<SearchChip.Size>().map { it.bounds }) ?: return null
        val modified = fold(chips.filterIsInstance<SearchChip.Modified>().map { it.bounds }) ?: return null
        val taken = fold(chips.filterIsInstance<SearchChip.Taken>().map { it.bounds }) ?: return null
        val tagCount = fold(chips.filterIsInstance<SearchChip.TagCount>().map { it.bounds }) ?: return null
        val statuses = chips.filterIsInstance<SearchChip.TagStatus>().map { it.effectiveTagged() }.toSet()
        if (statuses.size > 1) return null
        val favorites = chips.filterIsInstance<SearchChip.Favorite>().map { it.effectiveFavorite() }.toSet()
        if (favorites.size > 1) return null
        return BoundQuery(
            scope = boundScope,
            includeGroups = includes,
            excludeGroups = excludes,
            anyOfIds = anyOf.distinct(),
            ratingsInclude = chips.filterIsInstance<SearchChip.Rating>().filter { it.polarity == ChipPolarity.Include }.map { it.rating }.distinct(),
            ratingsExclude = chips.filterIsInstance<SearchChip.Rating>().filter { it.polarity == ChipPolarity.Exclude }.map { it.rating }.distinct(),
            fileInclude = chips.filterIsInstance<SearchChip.FileName>().filter { it.polarity == ChipPolarity.Include }.map { it.text }.distinct(),
            fileExclude = chips.filterIsInstance<SearchChip.FileName>().filter { it.polarity == ChipPolarity.Exclude }.map { it.text }.distinct(),
            typesInclude = chips.filterIsInstance<SearchChip.Type>().filter { it.polarity == ChipPolarity.Include }.map { it.type }.distinct(),
            typesExclude = chips.filterIsInstance<SearchChip.Type>().filter { it.polarity == ChipPolarity.Exclude }.map { it.type }.distinct(),
            extensionsInclude = chips.filterIsInstance<SearchChip.Format>().filter { it.polarity == ChipPolarity.Include }.map { it.extension }.distinct(),
            extensionsExclude = chips.filterIsInstance<SearchChip.Format>().filter { it.polarity == ChipPolarity.Exclude }.map { it.extension }.distinct(),
            size = size,
            modified = modified,
            taken = taken,
            foldersInclude = chips.filterIsInstance<SearchChip.Folder>().filter { it.polarity == ChipPolarity.Include }.map { it.name.lowercase() }.distinct(),
            foldersExclude = chips.filterIsInstance<SearchChip.Folder>().filter { it.polarity == ChipPolarity.Exclude }.map { it.name.lowercase() }.distinct(),
            tagged = statuses.singleOrNull(),
            tagCount = tagCount,
            favorite = favorites.singleOrNull(),
            sort = sort,
        )
    }

    fun compile(query: BoundQuery, limit: Int? = null, offset: Int? = null): CompiledSql {
        val where = ArrayList<String>()
        val args = ArrayList<Any>()
        when (val scope = query.scope) {
            BoundScope.Library -> where += "items.is_trashed = 0"
            BoundScope.Favorites -> where += "items.is_trashed = 0 AND items.is_favorite = 1"
            BoundScope.Trash -> where += "items.is_trashed = 1"
            is BoundScope.Folder -> {
                where += "items.is_trashed = 0 AND items.folder_id = ?"
                args += scope.folderId
            }
        }
        if (query.includeGroups.isNotEmpty()) {
            val arms = query.includeGroups.joinToString(" INTERSECT ") { group ->
                args.addAll(group)
                "SELECT item_id FROM item_tags WHERE tag_id IN (${marks(group.size)})"
            }
            where += "items.id IN ($arms)"
        }
        for (group in query.excludeGroups) {
            args.addAll(group)
            where += "NOT EXISTS (SELECT 1 FROM item_tags WHERE item_tags.item_id = items.id AND item_tags.tag_id IN (${marks(group.size)}))"
        }
        if (query.anyOfIds.isNotEmpty()) {
            args.addAll(query.anyOfIds)
            where += "EXISTS (SELECT 1 FROM item_tags WHERE item_tags.item_id = items.id AND item_tags.tag_id IN (${marks(query.anyOfIds.size)}))"
        }
        if (query.ratingsInclude.isNotEmpty()) {
            args.addAll(query.ratingsInclude)
            where += "items.rating IN (${marks(query.ratingsInclude.size)})"
        }
        if (query.ratingsExclude.isNotEmpty()) {
            args.addAll(query.ratingsExclude)
            where += "(items.rating IS NULL OR items.rating NOT IN (${marks(query.ratingsExclude.size)}))"
        }
        for (text in query.fileInclude) {
            args += likePattern(text)
            where += "lower(items.name) LIKE ? ESCAPE '\\'"
        }
        for (text in query.fileExclude) {
            args += likePattern(text)
            where += "lower(items.name) NOT LIKE ? ESCAPE '\\'"
        }
        if (query.typesInclude.isNotEmpty()) {
            args.addAll(query.typesInclude)
            where += "items.type IN (${marks(query.typesInclude.size)})"
        }
        if (query.typesExclude.isNotEmpty()) {
            args.addAll(query.typesExclude)
            where += "items.type NOT IN (${marks(query.typesExclude.size)})"
        }
        if (query.extensionsInclude.isNotEmpty()) {
            val ors = query.extensionsInclude.joinToString(" OR ") {
                args += ".$it"
                args += ".$it"
                "lower(substr(items.name, -length(?))) = ?"
            }
            where += "($ors)"
        }
        for (extension in query.extensionsExclude) {
            args += ".$extension"
            args += ".$extension"
            where += "lower(substr(items.name, -length(?))) <> ?"
        }
        addBounds(where, args, "items.size", query.size)
        addBounds(where, args, "items.date_modified", query.modified)
        if (query.taken.lower != null || query.taken.upper != null) {
            where += "items.date_taken > 0"
            addBounds(where, args, "items.date_taken", query.taken)
        }
        if (query.foldersInclude.isNotEmpty()) {
            args.addAll(query.foldersInclude)
            where += "items.folder_id IN (SELECT id FROM folders WHERE hidden = 0 AND lower(name) IN (${marks(query.foldersInclude.size)}))"
        }
        if (query.foldersExclude.isNotEmpty()) {
            args.addAll(query.foldersExclude)
            where += "items.folder_id NOT IN (SELECT id FROM folders WHERE hidden = 0 AND lower(name) IN (${marks(query.foldersExclude.size)}))"
        }
        when (query.tagged) {
            true -> where += "items.sidecar_path IS NOT NULL"
            false -> where += "items.sidecar_path IS NULL"
            null -> Unit
        }
        when (query.favorite) {
            true -> where += "items.is_favorite = 1"
            false -> where += "items.is_favorite = 0"
            null -> Unit
        }
        addBounds(where, args, "items.tag_count", query.tagCount)
        val whereSql = where.joinToString(" AND ")
        val count = "SELECT COUNT(*) AS count FROM items WHERE $whereSql"
        val order = orderBy(query.sort)
        val pageArgs = ArrayList<Any>(args)
        val limitSql = if (limit != null) {
            pageArgs += limit
            pageArgs += offset ?: 0
            " LIMIT ? OFFSET ?"
        } else {
            ""
        }
        val statement = "SELECT $columns FROM items WHERE $whereSql ORDER BY $order$limitSql"
        return CompiledSql(statement, pageArgs, count, args.toList())
    }

    private fun fold(bounds: List<ValueBounds>): ValueBounds? {
        var folded = ValueBounds()
        for (bound in bounds) {
            folded = intersect(folded, bound) ?: return null
        }
        return folded
    }

    private fun addBounds(where: MutableList<String>, args: MutableList<Any>, column: String, bounds: ValueBounds) {
        bounds.lower?.let { value ->
            where += "$column ${if (bounds.lowerExclusive) ">" else ">="} ?"
            args += value
        }
        bounds.upper?.let { value ->
            where += "$column ${if (bounds.upperExclusive) "<" else "<="} ?"
            args += value
        }
    }

    private fun orderBy(sort: SearchSort): String {
        val capture = "CASE WHEN items.date_taken > 0 THEN items.date_taken ELSE items.date_modified END"
        return when (sort) {
            SearchSort.Newest -> "$capture DESC, items.id DESC"
            SearchSort.Oldest -> "$capture ASC, items.id ASC"
            SearchSort.Name -> "items.name COLLATE NOCASE ASC, items.id ASC"
            SearchSort.NameDesc -> "items.name COLLATE NOCASE DESC, items.id DESC"
            SearchSort.Size -> "items.size DESC, items.id DESC"
            SearchSort.SizeAsc -> "items.size ASC, items.id ASC"
            SearchSort.Dimensions -> "(CAST(items.width AS INTEGER) * CAST(items.height AS INTEGER)) DESC, items.id DESC"
            SearchSort.DimensionsAsc -> "(CAST(items.width AS INTEGER) * CAST(items.height AS INTEGER)) ASC, items.id ASC"
            SearchSort.TagCount -> "items.tag_count DESC, items.id DESC"
            SearchSort.TagCountAsc -> "items.tag_count ASC, items.id ASC"
            SearchSort.Rating ->
                "CASE items.rating WHEN 'explicit' THEN 0 WHEN 'questionable' THEN 1 " +
                    "WHEN 'sensitive' THEN 2 WHEN 'general' THEN 3 ELSE 4 END ASC, items.id DESC"
            SearchSort.RatingAsc ->
                "CASE items.rating WHEN 'general' THEN 0 WHEN 'sensitive' THEN 1 " +
                    "WHEN 'questionable' THEN 2 WHEN 'explicit' THEN 3 ELSE 4 END ASC, items.id ASC"
            SearchSort.Random -> "$capture DESC, items.id DESC"
        }
    }

    private fun marks(count: Int): String = List(count) { "?" }.joinToString(", ")

    fun suggestionLikes(prefix: String): Pair<String, String> {
        val escaped = escapeLike(prefix.lowercase())
        return "$escaped%" to "% $escaped%"
    }

    private fun likePattern(text: String): String = "%" + escapeLike(text.lowercase()) + "%"

    private fun escapeLike(literal: String): String = buildString(literal.length) {
        for (character in literal) {
            if (character == '\\' || character == '%' || character == '_') append('\\')
            append(character)
        }
    }
}
