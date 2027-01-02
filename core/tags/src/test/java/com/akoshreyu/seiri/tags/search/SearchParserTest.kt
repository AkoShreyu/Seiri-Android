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
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset

class SearchParserTest {
    private val zone = ZoneOffset.UTC
    private val lexicon = SearchLexicon.of(
        "long hair",
        "blue eyes",
        "swimsuit",
        "solo",
        "smile",
        "blush",
        "character:hatsune miku",
        "character:megurine luka",
        "general:hatsune miku",
        "rating:sensitive",
        folders = listOf("Twitter", "My Album"),
    )

    @Test
    fun parsesTagsPolarityQuotesAndUnderscores() {
        assertEquals(tag("long hair"), parse("long_hair").single())
        assertEquals(tag("long hair"), parse("Long Hair").single())
        assertEquals(tag("long hair", polarity = ChipPolarity.Exclude), parse("-long_hair").single())
        assertEquals(tag("smile", polarity = ChipPolarity.AnyOf), parse("~smile").single())
        assertEquals(tag("long hair"), parse("\"long hair\"").single())
        assertEquals(
            tag("hatsune miku", TagCategory.CHARACTER),
            parse("character:hatsune_miku").single(),
        )
        assertEquals(
            tag("hatsune miku", TagCategory.CHARACTER),
            parse("character:\"hatsune miku\"").single(),
        )
        assertEquals(
            listOf(tag("hatsune miku", TagCategory.CHARACTER), tag("swimsuit")),
            parse("character:hatsune miku swimsuit"),
        )
        assertEquals(listOf(tag("hatsune miku"), tag("swimsuit")), parse("hatsune miku swimsuit"))
    }

    @Test
    fun parsesRatingsFileTypeFormatAndFolder() {
        assertEquals(SearchChip.Rating("sensitive", ChipPolarity.Include), parse("rating:S").single())
        assertEquals(SearchChip.Rating("questionable", ChipPolarity.Include), parse("rating:questionable").single())
        assertEquals(
            listOf(
                SearchChip.Rating("general", ChipPolarity.Include),
                SearchChip.Rating("explicit", ChipPolarity.Include),
            ),
            parse("rating:g rating:e"),
        )
        assertEquals(SearchChip.Rating("explicit", ChipPolarity.Exclude), parse("-rating:explicit").single())
        assertEquals(SearchChip.FileName("miku", ChipPolarity.Include), parse("file:MiKu").single())
        assertEquals(SearchChip.FileName("foo bar", ChipPolarity.Include), parse("file:\"foo bar\"").single())
        assertEquals(SearchChip.FileName("foo*", ChipPolarity.Include), parse("file:foo*").single())
        assertEquals(SearchChip.Type("image", ChipPolarity.Include), parse("type:IMAGE").single())
        assertEquals(SearchChip.Type("video", ChipPolarity.Exclude), parse("-type:video").single())
        assertEquals(SearchChip.Format("jpg", ChipPolarity.Include), parse("format:JPG").single())
        assertEquals(SearchChip.Folder("twitter", ChipPolarity.Include), parse("folder:twitter").single())
        assertEquals(SearchChip.Folder("My Album", ChipPolarity.Include), parse("folder:\"My Album\"").single())
    }

    @Test
    fun parsesSizeDatesAndCounts() {
        assertEquals(size(lower = mb(1), lowerExclusive = true), parse("size:>1mb").single())
        assertEquals(size(lower = 500L * 1024), parse("size:>=500kb").single())
        assertEquals(size(upper = gb(1), upperExclusive = true), parse("size:<1gb").single())
        assertEquals(size(upper = mb(1), upperExclusive = false), parse("size:<=1mb").single())
        assertEquals(size(lower = 100, upper = 100), parse("size:=100b").single())
        assertEquals(size(lower = mb(1), upper = mb(2)), parse("size:1mb..2mb").single())
        assertEquals(size(lower = mb(1), upper = mb(5)), parse("size:1mb .. 5mb").single())
        val start = day("2024-01-01")
        val next = day("2024-01-02")
        assertEquals(modified(lower = start), parse("modified:>=2024-01-01").single())
        assertEquals(modified(lower = next), parse("modified:>2024-01-01").single())
        assertEquals(taken(lower = start, upper = next, upperExclusive = true), parse("taken:2024-01-01").single())
        assertEquals(
            taken(lower = start, upper = day("2024-06-02"), upperExclusive = true),
            parse("taken:2024-01-01..2024-06-01").single(),
        )
        assertEquals(count(lower = 5, lowerExclusive = true), parse("tag_count:>5").single())
        assertEquals(count(lower = 0, upper = 0), parse("tag_count:0").single())
        assertEquals(count(lower = 1, upper = 3), parse("tag_count:1..3").single())
        assertEquals(count(lower = 2), parse("tag_count:>=2").single())
    }

    @Test
    fun pickerDaysMatchTypedRangesInTheLocalZone() {
        val kolkata = ZoneId.of("Asia/Kolkata")
        val start = LocalDate.parse("2024-06-15").atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
        val end = LocalDate.parse("2024-06-16").atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
        val bounds = SearchGrammar.pickerDateBounds(start, end, kolkata)
        val typed = SearchGrammar.parse("taken:2024-06-15..2024-06-16", SearchLexicon.EMPTY, kolkata).single() as SearchChip.Taken
        assertEquals(typed.bounds, bounds)
        assertEquals(SearchGrammar.pickerDateBounds(start, start, kolkata), (SearchGrammar.parse("taken:2024-06-15", SearchLexicon.EMPTY, kolkata).single() as SearchChip.Taken).bounds)
        val utcDay = LocalDate.parse("2024-06-15").atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
        assertTrue(bounds.lower!! < utcDay)
    }

    @Test
    fun rejectsUnknownTokensWildcardsAndBadValues() {
        assertReason("foo:bar", SearchReasons.UNKNOWN_FILTER)
        assertReason("blu", SearchReasons.UNKNOWN_TAG)
        assertReason("blue*", SearchReasons.WILDCARDS)
        assertReason("rating:safe", SearchReasons.UNKNOWN_RATING)
        assertReason("character:nobody", SearchReasons.UNKNOWN_CHARACTER)
        assertReason("~rating:e", SearchReasons.ANY_OF_TAGS_ONLY)
        assertReason("-size:>1mb", SearchReasons.USE_OPPOSITE)
        assertReason("size:1.5mb", SearchReasons.BAD_SIZE)
        assertReason("taken:2024-02-31", SearchReasons.BAD_DATE)
        assertReason("type:nope", SearchReasons.EXPECTED_TYPE)
        assertReason("tag_status:maybe", SearchReasons.EXPECTED_STATUS)
        assertReason("format:jp@g", SearchReasons.BAD_FORMAT)
        val missing = parse("folder:Nope").single() as SearchChip.Invalid
        assertEquals(SearchReasons.noFolder("Nope"), missing.reason)
        assertTrue(parse("not_a_tag extra").all { it is SearchChip.Invalid })
    }

    @Test
    fun greedyPasteKeepsTheLongestTagAndLeavesAPrefixInTheDraft() {
        val pasted = SearchGrammar.parsePaste("hatsune miku swimsuit bl", lexicon, zone)
        assertEquals(listOf(tag("hatsune miku"), tag("swimsuit")), pasted.chips)
        assertEquals("bl", pasted.draft)
        val invalidTail = parse("long hair nope")
        assertEquals(tag("long hair"), invalidTail[0])
        assertEquals(SearchReasons.UNKNOWN_TAG, (invalidTail[1] as SearchChip.Invalid).reason)
    }

    @Test
    fun spaceCommitsAFinishedTagAndStaysInsideALongerPrefix() {
        val commit = SearchGrammar.onSpace("long_hair", lexicon, zone)
        assertEquals(tag("long hair"), (commit as SearchGrammar.SpaceResult.Commit).chip)
        assertEquals(SearchGrammar.SpaceResult.Keep, SearchGrammar.onSpace("long", lexicon, zone))
        assertEquals(SearchGrammar.SpaceResult.Keep, SearchGrammar.onSpace("long hair", lexiconOfRibbons(), zone))
        val meta = SearchGrammar.onSpace("type:image", lexicon, zone) as SearchGrammar.SpaceResult.Commit
        assertEquals(SearchChip.Type("image", ChipPolarity.Include), meta.chip)
        val size = SearchGrammar.onSpace("size:>1mb", lexicon, zone) as SearchGrammar.SpaceResult.Commit
        assertEquals(size(lower = mb(1), lowerExclusive = true), size.chip)
        assertEquals(SearchGrammar.SpaceResult.Keep, SearchGrammar.onSpace("rating:sens", lexicon, zone))
        assertEquals(SearchGrammar.SpaceResult.Keep, SearchGrammar.onSpace("type:im", lexicon, zone))
    }

    @Test
    fun typingReducerCommitsOnSpaceAndKeepsAPrefix() {
        var state = SearchState()
        for (character in "long hair") {
            state = SearchInput.replaceText(state, state.draft + character, lexicon, zone)
        }
        assertEquals("long hair", state.draft)
        assertTrue(state.chips.isEmpty())
        state = SearchInput.replaceText(state, state.draft + " ", lexicon, zone)
        assertEquals(listOf(tag("long hair")), state.chips)
        assertEquals("", state.draft)

        var prefix = SearchState()
        for (character in "long") {
            prefix = SearchInput.replaceText(prefix, prefix.draft + character, lexicon, zone)
        }
        prefix = SearchInput.replaceText(prefix, prefix.draft + " ", lexicon, zone)
        assertTrue(prefix.chips.isEmpty())
        assertEquals("long ", prefix.draft)
    }

    @Test
    fun chipsFromFoldsAddsAndSkipsABlankQuery() {
        assertTrue(SearchGrammar.chipsFrom("  ", lexicon, zone).isEmpty())
        assertEquals(
            listOf(tag("solo", polarity = ChipPolarity.AnyOf)),
            SearchGrammar.chipsFrom("solo ~solo", lexicon, zone),
        )
    }

    @Test
    fun chipLabelUsesTheDisplayNameUnlessTheNameIsAmbiguous() {
        val general = tag("long hair", category = TagCategory.GENERAL)
        assertEquals("long hair", SearchGrammar.label(general, lexicon, zone))
        assertEquals("long hair", SearchGrammar.label(tag("long_hair"), lexicon, zone))
        val character = tag("hatsune miku", category = TagCategory.CHARACTER)
        val alsoGeneral = tag("hatsune miku", category = TagCategory.GENERAL)
        assertEquals("character:hatsune miku", SearchGrammar.label(character, lexicon, zone))
        assertEquals("general:hatsune miku", SearchGrammar.label(alsoGeneral, lexicon, zone))
        assertEquals("hatsune miku", SearchGrammar.label(tag("hatsune miku"), lexicon, zone))
    }

    @Test
    fun enterCommitsAnExactTagAndInvalidatesAnythingElse() {
        val exact = SearchInput.enter(SearchState(draft = "long hair"), lexicon, zone)
        assertEquals(listOf(tag("long hair")), exact.chips)
        assertEquals("", exact.draft)

        val longer = SearchLexicon.of("long hair", "long hair ribbons")
        val committed = SearchInput.enter(SearchState(draft = "long hair"), longer, zone)
        assertEquals(listOf(tag("long hair")), committed.chips)

        val missing = SearchInput.enter(SearchState(draft = "ganyu"), lexicon, zone)
        val chip = missing.chips.single() as SearchChip.Invalid
        assertEquals("ganyu", chip.text)
        assertEquals(SearchReasons.UNKNOWN_TAG, chip.reason)
        assertEquals("", missing.draft)
        assertFalse(SearchGrammar.canRun(missing.chips, emptyList(), SearchScope.Global))
    }

    @Test
    fun enterCommitsAndCanonicalRoundTrips() {
        val entered = SearchGrammar.parse("rating:e -solo file:\"foo bar\" size:>1mb taken:>=2024-01-01", lexicon, zone)
        val again = SearchGrammar.parse(SearchGrammar.canonical(entered, zone), lexicon, zone)
        assertEquals(entered, again)
    }

    @Test
    fun suggestionPrefixStripsPolarityAndSkipsMeta() {
        assertNull(SearchGrammar.suggestion("  "))
        assertNull(SearchGrammar.suggestion("size:>1"))
        assertNull(SearchGrammar.suggestion("file:mi"))
        assertEquals(
            DraftSuggestion(ChipPolarity.Exclude, TagCategory.CHARACTER, "hat"),
            SearchGrammar.suggestion("-character:hat"),
        )
        assertEquals(DraftSuggestion(ChipPolarity.AnyOf, null, "long hair"), SearchGrammar.suggestion("~long hair"))
        assertEquals(DraftSuggestion(ChipPolarity.Include, TagCategory.RATING, ""), SearchGrammar.suggestion("rating:"))
    }

    @Test
    fun includeAndAnyOfMergeAndTheLastModeWins() {
        val included = SearchGrammar.add(listOf(tag("solo")), tag("solo", polarity = ChipPolarity.AnyOf))
        assertEquals(listOf(tag("solo", polarity = ChipPolarity.AnyOf)), included)
        val back = SearchGrammar.add(included, tag("solo"))
        assertEquals(listOf(tag("solo")), back)
        val duplicate = SearchGrammar.add(listOf(tag("solo")), tag("solo"))
        assertEquals(listOf(tag("solo")), duplicate)
    }

    @Test
    fun backspaceSelectsThenRemoves() {
        var state = SearchState(chips = listOf(tag("solo"), tag("smile")))
        state = SearchInput.backspace(state)
        assertEquals(1, state.selected)
        state = SearchInput.backspace(state)
        assertEquals(listOf(tag("solo")), state.chips)
        assertNull(state.selected)
        state = SearchInput.backspace(SearchInput.backspace(state.copy(draft = "a")))
        assertEquals("", state.draft)
    }

    @Test
    fun tagCountPlusAndAliasAndFavorites() {
        assertEquals(listOf(count(lower = 50L, lowerExclusive = false)), parse("tag_count:50+"))
        assertEquals(listOf(count(lower = 100L, lowerExclusive = false)), parse("tagcount:100+"))
        assertEquals(listOf(count(lower = 0L, lowerExclusive = false)), parse("tag_count:0+"))
        assertEquals(listOf(SearchChip.Favorite(true, ChipPolarity.Include)), parse("is:fav"))
        assertEquals(listOf(SearchChip.Favorite(true, ChipPolarity.Exclude)), parse("-is:fav"))
        assertEquals(listOf(SearchChip.Favorite(false, ChipPolarity.Include)), parse("is:unfav"))
    }

    private fun lexiconOfRibbons() = SearchLexicon.of("long hair", "long hair ribbons")

    private fun parse(raw: String) = SearchGrammar.parse(raw, lexicon, zone)

    private fun assertReason(raw: String, reason: String) {
        val chip = parse(raw).first() as SearchChip.Invalid
        assertEquals(reason, chip.reason)
    }

    private fun tag(name: String, category: String? = null, polarity: ChipPolarity = ChipPolarity.Include) =
        SearchChip.Tag(name, category, polarity)

    private fun size(
        lower: Long? = null,
        lowerExclusive: Boolean = false,
        upper: Long? = null,
        upperExclusive: Boolean = false,
    ) = SearchChip.Size(ValueBounds(lower, lowerExclusive, upper, upperExclusive))

    private fun modified(
        lower: Long? = null,
        lowerExclusive: Boolean = false,
        upper: Long? = null,
        upperExclusive: Boolean = false,
    ) = SearchChip.Modified(ValueBounds(lower, lowerExclusive, upper, upperExclusive))

    private fun taken(
        lower: Long? = null,
        lowerExclusive: Boolean = false,
        upper: Long? = null,
        upperExclusive: Boolean = false,
    ) = SearchChip.Taken(ValueBounds(lower, lowerExclusive, upper, upperExclusive))

    private fun count(
        lower: Long? = null,
        lowerExclusive: Boolean = false,
        upper: Long? = null,
        upperExclusive: Boolean = false,
    ) = SearchChip.TagCount(ValueBounds(lower, lowerExclusive, upper, upperExclusive))

    private fun mb(value: Long) = value * 1024L * 1024L

    private fun gb(value: Long) = value * 1024L * 1024L * 1024L

    private fun day(text: String) = LocalDate.parse(text).atStartOfDay(zone).toInstant().toEpochMilli()
}
