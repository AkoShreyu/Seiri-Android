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
import java.io.File

class SidecarParserTest {
    @Test
    fun parsesUnifiedSeiriJsonAllCategories() {
        val parsed = SidecarParser.parse(
            """
            {
              "version": 99,
              "unknown_field": true,
              "rating": { "general": 0.99034 },
              "character": { "ganyu": 0.81, "keqing": 0.76 },
              "artist": { "artist1": 0.24 },
              "meta": { "highres": 0.54 },
              "franchise": { "genshin_impact": 0.58 },
              "general": { "2girl": 0.79, "blush": 0.65, "black_hair": null },
              "last_tagged_at": "2026-12-31T15:10:00Z",
              "models_used": ["pixai-tagger-v1.0"],
              "manual_tags": {
                "rating": "sensitive",
                "character": ["miku"],
                "general": ["custom tag"]
              },
              "captions": {
                "florence-2": { "text": "Caption text", "updated_at": "2026-12-31T15:10:00Z" }
              },
              "transcripts": {
                "whisper": { "text": "Hello", "lang": "en", "updated_at": "2026-12-31T15:10:00Z" }
              }
            }
            """.trimIndent(),
        )
        assertTrue(parsed.valid)
        // Manual rating overrides top-level model rating.
        assertEquals("sensitive", parsed.rating)
        assertTrue(parsed.ratingIsManual)
        assertNull(parsed.ratingConfidence)
        assertEquals(listOf("miku", "ganyu", "keqing"), parsed.characters.map { it.name })
        assertTrue(parsed.characters.first().isManual)
        assertEquals(listOf("artist1"), parsed.artists.map { it.name })
        assertEquals(listOf("highres"), parsed.meta.map { it.name })
        assertEquals(listOf("genshin impact"), parsed.franchises.map { it.name })
        assertEquals(listOf("custom tag", "2girl", "blush", "black hair"), parsed.general.map { it.name })
        assertNull(parsed.general.last().confidence)
        assertEquals(0.9903, parsed.document.rating["general"]!!, 0.00001)
        // tagCount skips rating, captions, and transcripts.
        assertEquals(10, parsed.tagCount)
        assertEquals(listOf("pixai-tagger-v1.0"), parsed.document.modelsUsed)
        assertEquals("2026-12-31T15:10:00Z", parsed.document.lastTaggedAt)
        assertEquals("Caption text", parsed.document.captions["florence-2"]?.text)
        assertEquals("en", parsed.document.transcripts["whisper"]?.lang)
    }

    @Test
    fun rejectsFlatTxtSidecarWithoutFallback() {
        val flat = "rating: sensitive\ncharacter: hatsune miku\n1girl, solo\n"
        assertNull(SidecarParser.parseOrNull(flat))
        val parsed = SidecarParser.parse(flat)
        assertFalse(parsed.valid)
        assertTrue(parsed.isEmpty)
        assertEquals(0, parsed.tagCount)
    }

    @Test
    fun deduplicatesManualOverModelWithinCategory() {
        val parsed = SidecarParser.parse(
            """
            {
              "general": { "blush": 0.65, "solo": 0.9 },
              "manual_tags": { "general": ["blush"] }
            }
            """.trimIndent(),
        )
        assertEquals(2, parsed.tagCount)
        val blush = parsed.general.first { it.name == "blush" }
        assertTrue(blush.isManual)
        assertEquals(0.65, blush.confidence!!, 0.00001)
    }

    @Test
    fun siblingSidecarUsesSeiriJsonExtension() {
        assertEquals("/a/b/foo.seiri.json", SidecarFiles.fileFor("/a/b/foo.jpg").invariantSeparatorsPath)
        assertEquals("/a/b/foo.bar.seiri.json", SidecarFiles.fileFor("/a/b/foo.bar.jpg").invariantSeparatorsPath)
    }

    @Test
    fun trashedNameMapsBackToTheOriginalSidecar() {
        assertEquals(
            "/a/b/photo.jpg",
            File(SidecarFiles.originalMediaPath("/a/b/.trashed-1710000000-photo.jpg")).invariantSeparatorsPath,
        )
        assertEquals(
            "/a/b/foo.bar.seiri.json",
            SidecarFiles.fileFor("/a/b/.trashed-9-foo.bar.jpg").invariantSeparatorsPath,
        )
        val kept = "/storage/emulated/0/Pictures/Album/a.seiri.json"
        val stored = "/storage/emulated/0/.trash-storage/.trashed-9-a.jpg"
        assertEquals(kept, SidecarFiles.originalMediaPath(stored, kept))
        assertEquals("/a/b/.trashed-9-.", SidecarFiles.originalMediaPath("/a/b/.trashed-9-."))
        assertEquals("/a/b/.trashed-9-..", SidecarFiles.originalMediaPath("/a/b/.trashed-9-.."))
    }
}
