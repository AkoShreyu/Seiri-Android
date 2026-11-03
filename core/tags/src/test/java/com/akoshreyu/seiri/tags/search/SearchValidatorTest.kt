/*
 * Copyright (C) 2026 AkoShreyu
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.akoshreyu.seiri.tags.search

import com.akoshreyu.seiri.tags.TagCategory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SearchValidatorTest {
    private val lexicon = SearchLexicon.of(
        "solo",
        "smile",
        "blush",
        "character:hatsune miku",
        "general:hatsune miku",
        folders = listOf("Twitter"),
    )

    @Test
    fun includeAndExcludeOfTheSameTagContradict() {
        val chips = listOf(
            SearchChip.Tag("solo", null, ChipPolarity.Include),
            SearchChip.Tag("solo", null, ChipPolarity.Exclude),
        )
        assertEquals(listOf(SearchReasons.TAG_BOTH), SearchGrammar.contradictions(chips, lexicon))
        assertFalse(SearchGrammar.canRun(chips, SearchGrammar.contradictions(chips, lexicon), SearchScope.Global))
    }

    @Test
    fun bareExcludeCoversACategoryInclude() {
        val chips = listOf(
            SearchChip.Tag("hatsune miku", TagCategory.CHARACTER, ChipPolarity.Include),
            SearchChip.Tag("hatsune miku", null, ChipPolarity.Exclude),
        )
        assertEquals(listOf(SearchReasons.TAG_BOTH), SearchGrammar.contradictions(chips, lexicon))
    }

    @Test
    fun categoryExcludeLeavesTheOtherCategoryOfABareInclude() {
        val chips = listOf(
            SearchChip.Tag("hatsune miku", null, ChipPolarity.Include),
            SearchChip.Tag("hatsune miku", TagCategory.CHARACTER, ChipPolarity.Exclude),
        )
        assertTrue(SearchGrammar.contradictions(chips, lexicon).isEmpty())
    }

    @Test
    fun anyOfStaysRunnableWhenAnotherMemberRemains() {
        val blocked = listOf(
            SearchChip.Tag("smile", null, ChipPolarity.AnyOf),
            SearchChip.Tag("smile", null, ChipPolarity.Exclude),
        )
        assertEquals(listOf(SearchReasons.TAG_BOTH), SearchGrammar.contradictions(blocked, lexicon))
        val open = blocked + SearchChip.Tag("blush", null, ChipPolarity.AnyOf)
        assertTrue(SearchGrammar.contradictions(open, lexicon).isEmpty())
    }

    @Test
    fun tagStatusSizeAndUntaggedContradictions() {
        val status = SearchGrammar.parse("tag_status:tagged tag_status:untagged", lexicon, SearchGrammar.UTC)
        assertEquals(listOf(SearchReasons.STATUS_BOTH), SearchGrammar.contradictions(status, lexicon))
        val negated = SearchGrammar.parse("tag_status:tagged -tag_status:tagged", lexicon, SearchGrammar.UTC)
        assertEquals(listOf(SearchReasons.STATUS_BOTH), SearchGrammar.contradictions(negated, lexicon))
        val sizes = listOf(
            SearchChip.Size(ValueBounds(lower = 10, upper = null)),
            SearchChip.Size(ValueBounds(lower = null, upper = 5, upperExclusive = true)),
        )
        assertEquals(listOf(SearchReasons.SIZE_OVERLAP), SearchGrammar.contradictions(sizes, lexicon))
        val untagged = listOf(
            SearchChip.TagStatus(tagged = false),
            SearchChip.TagCount(ValueBounds(lower = 0, lowerExclusive = true)),
        )
        assertEquals(listOf(SearchReasons.UNTAGGED_COUNT), SearchGrammar.contradictions(untagged, lexicon))
    }

    @Test
    fun everyTypeExcludedIsAContradictionAndEmptyQueryDoesNotRun() {
        val types = SearchGrammar.parse("-type:image -type:video", lexicon, SearchGrammar.UTC)
        assertEquals(listOf(SearchReasons.EXPECTED_TYPE), SearchGrammar.contradictions(types, lexicon))
        val scopes = listOf(
            SearchScope.Global,
            SearchScope.All,
            SearchScope.Favorites,
            SearchScope.Trash,
            SearchScope.Folder("/Pictures"),
        )
        for (scope in scopes) {
            assertFalse(SearchGrammar.canRun(emptyList(), emptyList(), scope))
        }
        val rating = SearchGrammar.parse("rating:g -rating:g", lexicon, SearchGrammar.UTC)
        assertEquals(listOf(SearchReasons.FILTER_BOTH), SearchGrammar.contradictions(rating, lexicon))
    }

    @Test
    fun viewerListUsesTheAlbumOnlyWhenNotSearching() {
        assertTrue(viewerListSource(false, "", SearchSort.Newest, SearchScope.All))
        val scopes = listOf(
            SearchScope.Global,
            SearchScope.All,
            SearchScope.Favorites,
            SearchScope.Trash,
            SearchScope.Folder("/Pictures"),
        )
        for (scope in scopes) {
            for (sort in SearchSort.entries) {
                assertFalse(viewerListSource(true, "", sort, scope))
            }
        }
        assertFalse(viewerListSource(true, "solo", SearchSort.Newest, SearchScope.All))
    }

    @Test
    fun duplicateRatingsMerge() {
        val first = SearchGrammar.parse("rating:g", lexicon, SearchGrammar.UTC).single()
        val second = SearchGrammar.parse("rating:general", lexicon, SearchGrammar.UTC).single()
        assertEquals(listOf(first), SearchGrammar.add(listOf(first), second))
    }
}
