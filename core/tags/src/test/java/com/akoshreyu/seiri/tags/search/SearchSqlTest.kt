/*
 * Copyright (C) 2026 AkoShreyu
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.akoshreyu.seiri.tags.search

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SearchSqlTest {
    private val ids = mapOf(
        ("hatsune miku" to "character") to listOf(4L),
        ("long hair" to "general") to listOf(10L),
        ("solo" to "general") to listOf(8L),
        ("smile" to "general") to listOf(3L),
        ("blush" to "general") to listOf(9L),
        ("miku" to null) to listOf(4L, 15L),
    )

    @Test
    fun compilesIncludesExcludesAnyOfAndMetaFilters() {
        val chips = listOf(
            SearchChip.Tag("hatsune miku", "character", ChipPolarity.Include),
            SearchChip.Tag("long hair", "general", ChipPolarity.Include),
            SearchChip.Tag("solo", "general", ChipPolarity.Exclude),
            SearchChip.Tag("smile", "general", ChipPolarity.AnyOf),
            SearchChip.Tag("blush", "general", ChipPolarity.AnyOf),
            SearchChip.Rating("general", ChipPolarity.Include),
            SearchChip.Rating("sensitive", ChipPolarity.Include),
            SearchChip.Rating("explicit", ChipPolarity.Exclude),
            SearchChip.FileName("mi_ku%", ChipPolarity.Include),
            SearchChip.Type("image", ChipPolarity.Include),
            SearchChip.Format("jpg", ChipPolarity.Include),
            SearchChip.Size(ValueBounds(lower = 1024L * 1024, upper = 5L * 1024 * 1024)),
            SearchChip.Taken(ValueBounds(lower = 1_704_067_200_000L)),
            SearchChip.Folder("Twitter", ChipPolarity.Include),
            SearchChip.TagStatus(tagged = true),
            SearchChip.TagCount(ValueBounds(lower = 2)),
        )
        val bound = SearchSql.bind(chips, SearchScope.Folder("/storage/Twitter"), 12L, SearchSort.Newest, ::lookup)!!
        val sql = SearchSql.compile(bound, limit = 60, offset = 0)
        assertTrue(sql.statement.contains("INTERSECT"))
        assertTrue(sql.statement.contains("NOT EXISTS"))
        assertTrue(sql.statement.contains("EXISTS"))
        assertTrue(sql.statement.contains("items.rating IS NULL OR items.rating NOT IN"))
        assertTrue(sql.statement.contains("items.date_taken > 0"))
        assertTrue(sql.statement.contains("items.sidecar_path IS NOT NULL"))
        assertTrue(sql.statement.contains("ORDER BY CASE WHEN items.date_taken > 0 THEN items.date_taken ELSE items.date_modified END DESC, items.id DESC"))
        assertTrue(sql.statement.endsWith("LIMIT ? OFFSET ?"))
        assertFalse(sql.countStatement.contains("ORDER BY"))
        assertFalse(sql.countStatement.contains("LIMIT"))
        assertEquals(
            listOf(
                12L, 4L, 10L, 8L, 3L, 9L,
                "general", "sensitive", "explicit",
                "%mi\\_ku\\%%",
                "image", ".jpg", ".jpg",
                1024L * 1024, 5L * 1024 * 1024,
                1_704_067_200_000L,
                "twitter",
                2L,
                60, 0,
            ),
            sql.args,
        )
        assertEquals(sql.args.dropLast(2), sql.countArgs)
    }

    @Test
    fun oneIncludeOmitsIntersectAndABareNameUsesIn() {
        val chips = listOf(SearchChip.Tag("miku", null, ChipPolarity.Include))
        val bound = SearchSql.bind(chips, SearchScope.Global, null, SearchSort.Name, ::lookup)!!
        val sql = SearchSql.compile(bound)
        assertFalse(sql.statement.contains("INTERSECT"))
        assertTrue(sql.statement.contains("tag_id IN (?, ?)"))
        assertTrue(sql.statement.contains("items.is_trashed = 0"))
        assertFalse(sql.statement.contains("LIMIT"))
        assertTrue(sql.statement.contains("items.name COLLATE NOCASE ASC, items.id ASC"))
        assertEquals(listOf(4L, 15L), sql.args)
    }

    @Test
    fun sortsAndScopes() {
        val empty = BoundQuery(scope = BoundScope.Favorites, sort = SearchSort.Oldest)
        val oldest = SearchSql.compile(empty)
        assertTrue(oldest.statement.contains("items.is_favorite = 1"))
        assertTrue(oldest.statement.contains("ASC, items.id ASC"))
        val trash = SearchSql.compile(BoundQuery(scope = BoundScope.Trash, sort = SearchSort.Size))
        assertTrue(trash.statement.contains("items.is_trashed = 1"))
        assertTrue(trash.statement.contains("items.size DESC, items.id DESC"))
        val rating = SearchSql.compile(BoundQuery(scope = BoundScope.Library, sort = SearchSort.Rating))
        assertTrue(rating.statement.contains("WHEN 'explicit' THEN 0"))
        assertTrue(rating.statement.contains("ELSE 4 END ASC, items.id DESC"))
        val tags = SearchSql.compile(BoundQuery(scope = BoundScope.Library, sort = SearchSort.TagCount))
        assertTrue(tags.statement.contains("items.tag_count DESC, items.id DESC"))
        val tagsAsc = SearchSql.compile(BoundQuery(scope = BoundScope.Library, sort = SearchSort.TagCountAsc))
        assertTrue(tagsAsc.statement.contains("items.tag_count ASC, items.id ASC"))
        val ratingAsc = SearchSql.compile(BoundQuery(scope = BoundScope.Library, sort = SearchSort.RatingAsc))
        assertTrue(ratingAsc.statement.contains("WHEN 'general' THEN 0"))
        val dims = SearchSql.compile(BoundQuery(scope = BoundScope.Library, sort = SearchSort.Dimensions))
        assertTrue(dims.statement.contains("items.width AS INTEGER) * CAST(items.height AS INTEGER)) DESC"))
        val favOnly = SearchSql.compile(BoundQuery(scope = BoundScope.Library, favorite = true))
        assertTrue(favOnly.statement.contains("items.is_favorite = 1"))
        val nonFav = SearchSql.compile(BoundQuery(scope = BoundScope.Library, favorite = false))
        assertTrue(nonFav.statement.contains("items.is_favorite = 0"))
    }

    @Test
    fun splitMix64IsDeterministicAndSeedSensitive() {
        val ids = (1L..50L).toList()
        val orderA1 = ids.sortedBy { splitMix64(it xor 111L).toULong() }
        val orderA2 = ids.sortedBy { splitMix64(it xor 111L).toULong() }
        val orderB = ids.sortedBy { splitMix64(it xor 222L).toULong() }
        assertEquals(orderA1, orderA2)
        assertFalse(orderA1 == orderB)
        assertFalse(orderA1 == ids)
    }

    @Test
    fun missingTagIdDoesNotCompile() {
        val chips = listOf(SearchChip.Tag("missing", null, ChipPolarity.Include))
        assertNull(SearchSql.bind(chips, SearchScope.All, null, SearchSort.Newest) { _, _ -> emptyList() })
        assertNull(SearchSql.bind(emptyList(), SearchScope.Folder("/missing"), null, SearchSort.Newest, ::lookup))
    }

    @Test
    fun omittedFiltersLeaveTheStatement() {
        val sql = SearchSql.compile(BoundQuery(scope = BoundScope.Library))
        val where = sql.statement.substringAfter("WHERE ").substringBefore(" ORDER BY")
        assertFalse(where.contains("item_tags"))
        assertFalse(where.contains("rating"))
        assertFalse(where.contains("sidecar_path"))
        assertFalse(where.contains("tag_count"))
        assertEquals(emptyList<Any>(), sql.countArgs)
    }

    private fun lookup(name: String, category: String?): List<Long> = ids[name to category].orEmpty()
}
