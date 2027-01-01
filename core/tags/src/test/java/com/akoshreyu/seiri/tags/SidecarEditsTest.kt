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
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SidecarEditsTest {
    @Test
    fun serializesWithoutVersionOmitsEmptiesAndPreservesMapNulls() {
        val doc = SidecarDocument(
            rating = mapOf("general" to 0.990349),
            general = mapOf("blush" to null, "2girl" to 0.79),
        )
        val written = SidecarSerializer.serialize(doc)
        assertFalse(written.contains("\"version\""))
        assertFalse(written.contains("\"character\""))
        assertFalse(written.contains("\"manual_tags\""))
        assertTrue(written.contains("\"blush\": null"))
        assertTrue(written.contains("0.9903"))
        assertTrue(written.endsWith("\n"))
        val round = SidecarParser.parse(written).document
        assertEquals(doc.copy(rating = mapOf("general" to 0.9903)), round)
    }

    @Test
    fun emptyDocumentSerializesToEmptyString() {
        assertEquals("", SidecarSerializer.serialize(SidecarDocument.EMPTY))
        assertNull(SidecarSerializer.serializeOrNull(SidecarDocument.EMPTY))
    }

    @Test
    fun manualAddMovesAcrossManualCategoriesAndDeleteRemovesBoth() {
        var doc = SidecarDocument(
            general = mapOf("miku" to 0.7, "solo" to 0.9),
            manualTags = SeiriManualTags(general = listOf("custom")),
        )
        doc = doc.add(TagCategory.CHARACTER, listOf("custom", "hatsune_miku"))
        assertTrue(doc.manualTags.general.isEmpty())
        assertEquals(listOf("custom", "hatsune miku"), doc.manualTags.character)
        // Deleting removes from both top-level model map and manual_tags.
        doc = doc.remove(TagCategory.GENERAL, "miku")
        assertFalse("miku" in doc.general)
        doc = doc.remove(TagCategory.CHARACTER, "custom")
        assertEquals(listOf("hatsune miku"), doc.manualTags.character)
    }

    @Test
    fun manualRatingOverrideClearsModelRatingAndSurvivesRetag() {
        val initial = SidecarDocument(
            rating = mapOf("general" to 0.95),
            general = mapOf("1girl" to 0.9),
            captions = mapOf("florence" to SeiriCaptionEntry("hello", "2026-12-31T00:00:00Z")),
        )
        val overridden = initial.setRating("s")
        assertTrue(overridden.rating.isEmpty())
        assertEquals("sensitive", overridden.manualTags.rating)
        assertEquals("sensitive", overridden.effectiveRating)

        val incoming = SidecarDocument(
            rating = mapOf("explicit" to 0.99),
            franchise = mapOf("vocaloid" to 0.8),
            general = mapOf("2girls" to 0.7),
            modelsUsed = listOf("pixai-tagger-v1.0"),
            lastTaggedAt = "2026-12-31T15:10:00Z",
        )
        val retagged = overridden.applyModelTags(incoming)
        assertTrue(retagged.rating.isEmpty())
        assertEquals("sensitive", retagged.effectiveRating)
        assertEquals(mapOf("vocaloid" to 0.8), retagged.franchise)
        assertEquals(mapOf("2girls" to 0.7), retagged.general)
        assertEquals("hello", retagged.captions["florence"]?.text)
    }

    @Test
    fun clearTagsPreservesCaptionsAndTranscripts() {
        val doc = SidecarDocument(
            rating = mapOf("general" to 0.9),
            general = mapOf("1girl" to 0.9),
            modelsUsed = listOf("m1"),
            lastTaggedAt = "2026-12-31T15:10:00Z",
            manualTags = SeiriManualTags(rating = "sensitive", general = listOf("manual")),
            captions = mapOf("c1" to SeiriCaptionEntry("cap", "2026-12-31T15:10:00Z")),
            transcripts = mapOf("t1" to SeiriTranscriptEntry("trans", "en", "2026-12-31T15:10:00Z")),
        )
        val cleared = doc.clearTags()
        assertFalse(cleared.hasAnyTags)
        assertNull(cleared.lastTaggedAt)
        assertTrue(cleared.modelsUsed.isEmpty())
        assertEquals("cap", cleared.captions["c1"]?.text)
        assertEquals("trans", cleared.transcripts["t1"]?.text)
        assertFalse(cleared.isEmpty)
        assertEquals("", SidecarSerializer.serialize(cleared.copy(captions = emptyMap(), transcripts = emptyMap())))
    }

    @Test
    fun tagInputSupportsFranchiseSeriesArtistMeta() {
        assertEquals(
            applied(
                TagEntry(TagCategory.ARTIST, "some artist"),
                TagEntry(TagCategory.FRANCHISE, "genshin impact"),
                TagEntry(TagCategory.FRANCHISE, "honkai"),
                TagEntry(TagCategory.META, "highres"),
                TagEntry(TagCategory.CHARACTER, "ganyu"),
                TagEntry(TagCategory.RATING, "sensitive"),
            ),
            TagInput.parse("artist:some_artist, franchise:genshin_impact, series:honkai, meta:highres, character:ganyu, rating:s"),
        )
        assertEquals(
            TagPrefix(TagCategory.FRANCHISE, "gen"),
            TagInput.suggestionQuery("series:gen"),
        )
        assertEquals(ParsedTagInput.UnknownRating, TagInput.parse("rating:safe"))
    }
}

private fun applied(vararg entries: TagEntry) = ParsedTagInput.Apply(entries.toList())
