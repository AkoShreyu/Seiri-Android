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
import org.junit.Assert.assertTrue
import org.junit.Test

class FilterSheetTest {
    private val zone = SearchGrammar.UTC
    private val lexicon = SearchLexicon.of(
        "character:hatsune miku",
        "general:smile",
        "solo",
        folders = listOf("Twitter"),
    )

    @Test
    fun everySectionRoundTripsThroughTheCanonicalToken() {
        val controls = FilterSheet.Controls(
            tags = listOf(
                SearchChip.Tag("hatsune miku", "character", ChipPolarity.Include),
                SearchChip.Tag("smile", "general", ChipPolarity.Exclude),
                SearchChip.Tag("solo", null, ChipPolarity.AnyOf),
            ),
            includeRatings = listOf("general", "sensitive"),
            includeTypes = listOf("image", "video"),
            includeFormats = listOf("jpg", "png"),
            size = bounds("size:1mb..3mb"),
            modified = bounds("modified:2024-01-01..2024-06-30"),
            taken = bounds("taken:2024-02-01..2024-02-28"),
            includeFolders = listOf("Twitter"),
            tagStatus = SearchChip.TagStatus(tagged = true),
            tagCount = bounds("tag_count:2..5"),
            fileName = "foo bar",
        )
        val chips = FilterSheet.toChips(controls)
        val canonical = SearchGrammar.canonical(chips, zone)
        assertTrue(canonical.contains("size:1mb..3mb"))
        assertTrue(canonical.contains("modified:2024-01-01..2024-06-30"))
        assertTrue(canonical.contains("file:\"foo bar\""))
        assertTrue(canonical.contains("tag_count:2..5"))
        assertEquals(chips, SearchGrammar.chipsFrom(canonical, lexicon, zone))
        assertEquals(chips, FilterSheet.toChips(FilterSheet.read(chips)))
    }

    @Test
    fun readFoldsEveryRangeOfAKindIntoOneBounds() {
        val chips = listOf(
            SearchChip.Size(bounds("size:>1mb")),
            SearchChip.Rating("explicit", ChipPolarity.Exclude),
            SearchChip.Size(bounds("size:<5mb")),
            SearchChip.Modified(bounds("modified:>=2024-01-01")),
            SearchChip.Modified(bounds("modified:<=2024-06-30")),
            SearchChip.Taken(bounds("taken:>=2024-02-01")),
            SearchChip.Taken(bounds("taken:<2024-03-01")),
            SearchChip.TagCount(bounds("tag_count:>=2")),
            SearchChip.TagCount(bounds("tag_count:<=5")),
        )
        val controls = FilterSheet.read(chips)
        val size = intersect(bounds("size:>1mb"), bounds("size:<5mb"))
        val modified = intersect(bounds("modified:>=2024-01-01"), bounds("modified:<=2024-06-30"))
        val taken = intersect(bounds("taken:>=2024-02-01"), bounds("taken:<2024-03-01"))
        val count = intersect(bounds("tag_count:>=2"), bounds("tag_count:<=5"))
        assertEquals(size, controls.size)
        assertEquals(modified, controls.modified)
        assertEquals(taken, controls.taken)
        assertEquals(count, controls.tagCount)
        val applied = FilterSheet.apply(chips, controls)
        assertEquals(listOf(SearchChip.Size(size!!)), applied.filterIsInstance<SearchChip.Size>())
        assertEquals(listOf(SearchChip.Modified(modified!!)), applied.filterIsInstance<SearchChip.Modified>())
        assertEquals(listOf(SearchChip.Taken(taken!!)), applied.filterIsInstance<SearchChip.Taken>())
        assertEquals(listOf(SearchChip.TagCount(count!!)), applied.filterIsInstance<SearchChip.TagCount>())
        assertTrue(applied.any { it is SearchChip.Rating && it.rating == "explicit" })
        assertEquals(null, FilterSheet.read(listOf(SearchChip.Size(bounds("size:1mb..3mb")), SearchChip.Size(bounds("size:>5mb")))).size)
    }

    @Test
    fun removingAControlRemovesThatChipAndDoesNotKeepASecondCopy() {
        val lower = bounds("size:>1mb")
        val upper = bounds("size:<5mb")
        val exclude = SearchChip.Rating("explicit", ChipPolarity.Exclude)
        val chips = listOf(
            exclude,
            SearchChip.Size(lower),
            SearchChip.Size(upper),
        )
        val folded = intersect(lower, upper)
        val collapsed = FilterSheet.apply(chips, FilterSheet.read(chips))
        assertEquals(listOf(exclude, SearchChip.Size(folded!!)), collapsed)
        val cleared = FilterSheet.setSize(collapsed, null)
        assertFalse(cleared.any { it is SearchChip.Size })
        assertEquals(listOf(exclude), cleared)
    }

    @Test
    fun ratingTogglesAreIncludeOnly() {
        val chips = listOf(
            SearchChip.Rating("explicit", ChipPolarity.Exclude),
            SearchChip.Rating("general", ChipPolarity.Include),
        )
        assertEquals(listOf("general"), FilterSheet.read(chips).includeRatings)
        val off = FilterSheet.toggleRating(chips, "g")
        assertTrue(off.any { it is SearchChip.Rating && it.rating == "explicit" && it.polarity == ChipPolarity.Exclude })
        assertEquals(emptyList<String>(), FilterSheet.read(off).includeRatings)
        val on = FilterSheet.toggleRating(off, "s")
        assertEquals(listOf("sensitive"), FilterSheet.read(on).includeRatings)
        assertTrue(on.any { it is SearchChip.Rating && it.rating == "explicit" && it.polarity == ChipPolarity.Exclude })
    }

    @Test
    fun contradictorySheetOutputMatchesTheBar() {
        val fromSheet = FilterSheet.toChips(
            FilterSheet.Controls(
                tagStatus = SearchChip.TagStatus(tagged = false),
                tagCount = bounds("tag_count:>=1"),
            ),
        )
        val fromBar = SearchGrammar.chipsFrom("tag_status:untagged tag_count:>=1", SearchLexicon.EMPTY, zone)
        assertEquals(
            SearchGrammar.contradictions(fromBar, SearchLexicon.EMPTY),
            SearchGrammar.contradictions(fromSheet, SearchLexicon.EMPTY),
        )
        assertEquals(listOf(SearchReasons.UNTAGGED_COUNT), SearchGrammar.contradictions(fromSheet, SearchLexicon.EMPTY))
    }

    @Test
    fun extensionsComeFromNamesAndChipsNotAFixedList() {
        assertEquals(listOf("jpeg", "jpg", "png"), FilterSheet.extensionsIn(listOf("a.JPG", "b.png", "c", ".hidden", "d.tar.jpeg")))
        assertEquals(
            listOf("gif", "png"),
            FilterSheet.formatChoices(listOf("png"), listOf(SearchChip.Format("gif", ChipPolarity.Exclude))),
        )
    }

    private fun bounds(token: String): ValueBounds {
        val chip = SearchGrammar.parse(token, SearchLexicon.EMPTY, zone).single()
        return when (chip) {
            is SearchChip.Size -> chip.bounds
            is SearchChip.Modified -> chip.bounds
            is SearchChip.Taken -> chip.bounds
            is SearchChip.TagCount -> chip.bounds
            else -> error(token)
        }
    }
}
