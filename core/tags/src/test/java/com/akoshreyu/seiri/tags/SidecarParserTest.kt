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
    fun parsesRatingCharacterAndGeneralTags() {
        val parsed = SidecarParser.parse(
            """
            rating: sensitive
            character: hatsune miku, megurine luka
            2girls, long hair, yuri, blue eyes, 1girl
            """.trimIndent(),
        )
        assertEquals("sensitive", parsed.rating)
        assertEquals(listOf("hatsune miku", "megurine luka"), parsed.characters.map { it.name })
        assertEquals(listOf("2girls", "long hair", "yuri", "blue eyes", "1girl"), parsed.general.map { it.name })
        assertEquals("long hair", parsed.general[1].label)
        assertTrue(parsed.hasCharacterLine)
        assertEquals(8, parsed.tagCount)
    }

    @Test
    fun parsesSidecarWithoutCharacterLine() {
        val parsed = SidecarParser.parse("rating: sensitive\n1girl, solo, blue hair\n")
        assertEquals("sensitive", parsed.rating)
        assertFalse(parsed.hasCharacterLine)
        assertTrue(parsed.characters.isEmpty())
        assertEquals(listOf("1girl", "solo", "blue hair"), parsed.general.map { it.name })
        assertEquals(4, parsed.tagCount)
    }

    @Test
    fun characterLineEndsAtTheNewline() {
        val parsed = SidecarParser.parse("rating: general\ncharacter: hatsune miku, solo\n1girl, long hair\n")
        assertEquals(listOf("hatsune miku", "solo"), parsed.characters.map { it.name })
        assertEquals(listOf("1girl", "long hair"), parsed.general.map { it.name })
    }

    @Test
    fun underscoresBecomeSpacesAndOriginalLabelsStay() {
        val parsed = SidecarParser.parse("rating: explicit\ncharacter: hatsune_miku\nlong_hair, >_<, @_@\n")
        assertEquals(listOf("hatsune miku"), parsed.characters.map { it.name })
        assertEquals("hatsune_miku", parsed.characters.single().label)
        assertEquals(listOf("long hair", "> <", "@ @"), parsed.general.map { it.name })
        assertEquals(listOf("long_hair", ">_<", "@_@"), parsed.general.map { it.label })
    }

    @Test
    fun keepsParenthesesInsideOneTag() {
        val parsed = SidecarParser.parse("rating: general\ntacet mark (wuthering waves), solo\n")
        assertEquals(listOf("tacet mark (wuthering waves)", "solo"), parsed.general.map { it.name })
    }

    @Test
    fun acceptsShortRatingsAndCollapsesSpace() {
        val parsed = SidecarParser.parse("rating:  Q \r\n1girl,  blue   hair \r\n")
        assertEquals("questionable", parsed.rating)
        assertEquals("Q", parsed.ratingLabel)
        assertEquals(listOf("1girl", "blue hair"), parsed.general.map { it.name })
    }

    @Test
    fun dropsUnknownRatingAndDuplicateTags() {
        val parsed = SidecarParser.parse("rating: safe\n1girl, 1girl, Long_Hair, long hair\n")
        assertNull(parsed.rating)
        assertEquals(listOf("1girl", "long hair"), parsed.general.map { it.name })
        assertEquals("Long_Hair", parsed.general[1].label)
        assertEquals(2, parsed.tagCount)
    }

    @Test
    fun siblingSidecarDropsOnlyTheLastExtension() {
        assertEquals("/a/b/foo.txt", SidecarFiles.fileFor("/a/b/foo.jpg").invariantSeparatorsPath)
        assertEquals("/a/b/foo.bar.txt", SidecarFiles.fileFor("/a/b/foo.bar.jpg").invariantSeparatorsPath)
    }

    @Test
    fun trashedNameMapsBackToTheOriginalSidecar() {
        assertEquals(
            "/a/b/photo.jpg",
            File(SidecarFiles.originalMediaPath("/a/b/.trashed-1710000000-photo.jpg")).invariantSeparatorsPath,
        )
        assertEquals(
            "/a/b/foo.bar.txt",
            SidecarFiles.fileFor("/a/b/.trashed-9-foo.bar.jpg").invariantSeparatorsPath,
        )
        assertEquals("/a/b/photo.jpg", SidecarFiles.originalMediaPath("/a/b/photo.jpg"))
        assertEquals(
            "/a/b/trashed-9-photo.jpg",
            File(SidecarFiles.originalMediaPath("/a/b/trashed-9-photo.jpg")).invariantSeparatorsPath,
        )
        val kept = "/storage/emulated/0/Pictures/Album/a.txt"
        val stored = "/storage/emulated/0/.trash-storage/.trashed-9-a.jpg"
        assertEquals(kept, SidecarFiles.originalMediaPath(stored, kept))
        assertEquals(
            "/storage/emulated/0/DCIM/photo.jpg",
            File(SidecarFiles.originalMediaPath("/storage/emulated/0/DCIM/.trashed-9-photo.jpg", kept)).invariantSeparatorsPath,
        )
        assertEquals("/a/b/.trashed-9-.", SidecarFiles.originalMediaPath("/a/b/.trashed-9-."))
        assertEquals("/a/b/.trashed-9-..", SidecarFiles.originalMediaPath("/a/b/.trashed-9-.."))
    }
}

class SidecarCorpusTest {
    @Test
    fun parsesEverySampleFile() {
        val directory = File("/workspace/testdata/tags")
        org.junit.Assume.assumeTrue("tag corpus is not on this machine", directory.isDirectory)
        val files = directory.listFiles { file -> file.isFile && file.name.endsWith(".txt") }
            ?.sortedBy { it.name }
            ?: emptyList()
        assertEquals(9_372, files.size)

        val ratings = HashMap<String, Int>()
        val general = HashSet<String>()
        val characters = HashSet<String>()
        var characterLines = 0
        val failures = ArrayList<String>()
        for (file in files) {
            try {
                val parsed = SidecarParser.parse(file.readText(Charsets.UTF_8))
                val rating = parsed.rating
                if (rating == null) {
                    failures += "${file.name}: missing rating"
                    continue
                }
                ratings[rating] = (ratings[rating] ?: 0) + 1
                if (parsed.hasCharacterLine) characterLines++
                general += parsed.general.map { it.name }
                characters += parsed.characters.map { it.name }
            } catch (error: Exception) {
                failures += "${file.name}: ${error.message}"
            }
        }
        assertEquals(emptyList<String>(), failures)
        assertEquals(7087, ratings["sensitive"])
        assertEquals(1315, ratings["general"])
        assertEquals(839, ratings["questionable"])
        assertEquals(131, ratings["explicit"])
        assertEquals(4581, characterLines)
        // 6,619 is the distinct general-tag count. Character names are tags too.
        assertEquals(6619, general.size)
        assertEquals(728, characters.size)
        assertEquals(7347, (general + characters).size)
    }
}
