/*
 * Copyright (C) 2026 AkoShreyu
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.akoshreyu.seiri.tags

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SidecarEditsTest {
    @Test
    fun roundTripKeepsNamesAndCanonicalForm() {
        val original = """
            rating: sensitive
            character: hatsune miku, megurine luka
            2girls, long hair, blue eyes
        """.trimIndent() + "\n"
        val document = SidecarDocument.fromParsed(SidecarParser.parse(original))
        val written = SidecarSerializer.serialize(document)
        assertEquals(original, written)
        val again = SidecarDocument.fromParsed(SidecarParser.parse(written))
        assertEquals(document, again)
        assertEquals(written, SidecarSerializer.serialize(again))
    }

    @Test
    fun writeReplacesUnderscoresWithSpacesAndCanonicalRating() {
        val parsed = SidecarParser.parse("rating:  Q \ncharacter: hatsune_miku\nlong_hair, >_<\n")
        val written = SidecarSerializer.serialize(SidecarDocument.fromParsed(parsed))
        assertEquals(
            "rating: questionable\ncharacter: hatsune miku\nlong hair, > <\n",
            written,
        )
        val round = SidecarParser.parse(written)
        assertEquals("questionable", round.rating)
        assertEquals(listOf("hatsune miku"), round.characters.map { it.name })
        assertEquals(listOf("long hair", "> <"), round.general.map { it.name })
        assertEquals(4, round.tagCount)
    }

    @Test
    fun omitsEmptyCharacterAndGeneralLines() {
        val ratingOnly = SidecarSerializer.serialize(SidecarDocument("general", emptyList(), emptyList()))
        assertEquals("rating: general\n", ratingOnly)
        val noGeneral = SidecarSerializer.serialize(
            SidecarDocument("sensitive", listOf("hatsune miku"), emptyList()),
        )
        assertEquals("rating: sensitive\ncharacter: hatsune miku\n", noGeneral)
        val noCharacter = SidecarSerializer.serialize(
            SidecarDocument("explicit", emptyList(), listOf("1girl", "solo")),
        )
        assertEquals("rating: explicit\n1girl, solo\n", noCharacter)
    }

    @Test
    fun addAndDeleteGeneralAndCharacterTags() {
        var document = SidecarDocument("general", emptyList(), listOf("solo"))
        document = document.add(TagCategory.GENERAL, listOf("long hair", "solo", "blue eyes"))
        assertEquals(listOf("solo", "long hair", "blue eyes"), document.general)
        document = document.add(TagCategory.CHARACTER, listOf("hatsune_miku", "hatsune miku"))
        assertEquals(listOf("hatsune miku"), document.characters)
        document = document.remove(TagCategory.GENERAL, "long_hair")
        assertEquals(listOf("solo", "blue eyes"), document.general)
        document = document.remove(TagCategory.CHARACTER, "hatsune miku")
        assertTrue(document.characters.isEmpty())
        val removedAgain = document.remove(TagCategory.GENERAL, "missing")
        assertEquals(document, removedAgain)
    }

    @Test
    fun ratingReplaceAndCreate() {
        val created = SidecarDocument.create("e")
        assertEquals(SidecarDocument("explicit", emptyList(), emptyList()), created)
        assertEquals("rating: explicit\n", SidecarSerializer.serialize(created!!))
        assertNull(SidecarDocument.create("safe"))
        val replaced = SidecarDocument("sensitive", listOf("solo"), listOf("1girl"))
            .add(TagCategory.RATING, listOf("q"))
        assertEquals("questionable", replaced.rating)
        assertEquals(listOf("solo"), replaced.characters)
        assertEquals(listOf("1girl"), replaced.general)
        val parsed = SidecarParser.parse(SidecarSerializer.serialize(replaced))
        assertEquals(3, parsed.tagCount)
    }

    @Test
    fun parseAdditionRespectsPrefixes() {
        assertEquals(ParsedTagInput.Empty, TagInput.parse("   "))
        assertEquals(ParsedTagInput.Empty, TagInput.parse("character:"))
        assertEquals(
            applied(
                TagEntry(TagCategory.GENERAL, "long hair"),
                TagEntry(TagCategory.GENERAL, "blue eyes"),
            ),
            TagInput.parse("long_hair, blue   eyes"),
        )
        assertEquals(
            applied(
                TagEntry(TagCategory.CHARACTER, "hatsune miku"),
                TagEntry(TagCategory.GENERAL, "megurine luka"),
            ),
            TagInput.parse("character: hatsune_miku, megurine luka"),
        )
        assertEquals(
            applied(
                TagEntry(TagCategory.CHARACTER, "hatsune miku"),
                TagEntry(TagCategory.CHARACTER, "megurine luka"),
            ),
            TagInput.parse("character:hatsune miku, character:megurine luka"),
        )
        assertEquals(applied(TagEntry(TagCategory.RATING, "sensitive")), TagInput.parse("rating: S"))
        assertEquals(applied(TagEntry(TagCategory.RATING, "questionable")), TagInput.parse("rating:questionable"))
        assertEquals(applied(TagEntry(TagCategory.GENERAL, "blue eyes")), TagInput.parse("general:blue_eyes"))
        assertEquals(ParsedTagInput.UnknownRating, TagInput.parse("rating:safe"))
        assertEquals(ParsedTagInput.Empty, TagInput.parse("rating:"))
    }

    @Test
    fun parseSplitsEachCommaEntryOnItsOwnPrefix() {
        val mixed = applied(
            TagEntry(TagCategory.CHARACTER, "test char"),
            TagEntry(TagCategory.RATING, "explicit"),
        )
        assertEquals(mixed, TagInput.parse("character:test char, rating:e"))
        assertEquals(mixed, TagInput.parse("  character:test char , rating: e "))
        assertEquals(mixed, TagInput.parse("character:test_char,rating:E"))
        val several = applied(
            TagEntry(TagCategory.GENERAL, "a"),
            TagEntry(TagCategory.CHARACTER, "b"),
            TagEntry(TagCategory.GENERAL, "c"),
        )
        assertEquals(several, TagInput.parse("a, character:b, c"))
        assertEquals(several, TagInput.parse(" a , character: b , c "))
        assertEquals(several, TagInput.parse("a, , character:b,,c"))
        assertEquals(ParsedTagInput.UnknownRating, TagInput.parse("rating:x, a"))
        assertEquals(ParsedTagInput.UnknownRating, TagInput.parse(" rating: x , a "))
        assertEquals(ParsedTagInput.UnknownRating, TagInput.parse("a, rating:nope, character:b"))
        assertEquals(applied(TagEntry(TagCategory.RATING, "sensitive")), TagInput.parse("rating:e, rating:s"))
        assertEquals(
            applied(
                TagEntry(TagCategory.GENERAL, "a"),
                TagEntry(TagCategory.RATING, "sensitive"),
            ),
            TagInput.parse("rating:e, a, rating: s"),
        )
        assertEquals(
            applied(
                TagEntry(TagCategory.CHARACTER, "a b"),
                TagEntry(TagCategory.GENERAL, "a b"),
            ),
            TagInput.parse("character:a_b, character:a   b, a b"),
        )
    }

    @Test
    fun suggestionPrefixFollowsCategoryAndLastToken() {
        assertNull(TagInput.suggestionQuery("  "))
        assertEquals(TagPrefix(TagCategory.GENERAL, "long hair"), TagInput.suggestionQuery("long_hair"))
        assertEquals(TagPrefix(TagCategory.GENERAL, "meg"), TagInput.suggestionQuery("hatsune miku, meg"))
        assertEquals(TagPrefix(TagCategory.CHARACTER, "hat"), TagInput.suggestionQuery("character:hat"))
        assertEquals(
            TagPrefix(TagCategory.CHARACTER, "hatsune miku"),
            TagInput.suggestionQuery("Character: hatsune_miku"),
        )
        assertEquals(TagPrefix(TagCategory.CHARACTER, ""), TagInput.suggestionQuery("character:"))
        assertEquals(TagPrefix(TagCategory.RATING, "s"), TagInput.suggestionQuery("rating:s"))
        assertEquals(TagPrefix(TagCategory.RATING, "sens"), TagInput.suggestionQuery("rating: Sens"))
        assertEquals(TagPrefix(TagCategory.GENERAL, "blue"), TagInput.suggestionQuery("general:blue"))
        assertEquals(
            TagPrefix(TagCategory.RATING, "e"),
            TagInput.suggestionQuery("character:test char, rating:e"),
        )
        assertEquals(
            TagPrefix(TagCategory.RATING, "e"),
            TagInput.suggestionQuery(" character:test char , rating: e "),
        )
        assertEquals(TagPrefix(TagCategory.GENERAL, "c"), TagInput.suggestionQuery("a, character:b, c"))
        assertEquals(TagPrefix(TagCategory.CHARACTER, "b"), TagInput.suggestionQuery("a, character:b"))
        assertEquals(TagPrefix(TagCategory.GENERAL, "a"), TagInput.suggestionQuery("rating:x, a"))
        assertEquals(TagPrefix(TagCategory.GENERAL, "a"), TagInput.suggestionQuery(" rating: x , a "))
        assertEquals(TagPrefix(TagCategory.RATING, ""), TagInput.suggestionQuery("a, rating:"))
        assertNull(TagInput.suggestionQuery("rating:e, "))
        assertNull(TagInput.suggestionQuery("character:hat,   "))
    }
}

private fun applied(vararg entries: TagEntry) = ParsedTagInput.Apply(entries.toList())

