/*
 * Copyright (C) 2026 AkoShreyu
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.akoshreyu.seiri.ui.search.tags

import com.akoshreyu.seiri.tags.search.ChipPolarity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TagDirectoryTest {
    private val solo = ref("solo", "solo", "general", 4)
    private val miku = ref("miku", "Hatsune Miku", "character", 9)
    private val hair = ref("blue_hair", "blue hair", "general", 9)
    private val sky = ref("sky", "Sky", "general", 1)

    @Test
    fun emptyQueryKeepsEveryTag() {
        val view = TagDirectory.present(listOf(solo, miku), "", TagSort.Count)
        assertEquals(listOf(miku, solo), view.tiles)
        assertEquals(listOf(miku, solo), view.chips)
    }

    @Test
    fun filterMatchesDisplayNameNameAndUnderscores() {
        assertEquals(listOf(miku), TagDirectory.filter(sample(), "MIKU"))
        assertEquals(listOf(hair), TagDirectory.filter(sample(), "blue hair"))
        assertEquals(listOf(hair), TagDirectory.filter(sample(), "blue_hair"))
        assertTrue(TagDirectory.filter(sample(), "   ").size == 4)
    }

    @Test
    fun countSortPutsTheMostUsedFirstAndBreaksTiesByName() {
        val sorted = TagDirectory.sorted(sample(), TagSort.Count)
        assertEquals(listOf("blue hair", "Hatsune Miku", "solo", "Sky"), sorted.map { it.displayName })
    }

    @Test
    fun nameSortIsAlphabetical() {
        val sorted = TagDirectory.sorted(sample(), TagSort.Name)
        assertEquals(listOf("blue hair", "Hatsune Miku", "Sky", "solo"), sorted.map { it.displayName })
    }

    @Test
    fun chipsStayMostUsedWhileTheGridFollowsTheNameSort() {
        val view = TagDirectory.present(sample(), query = "", sort = TagSort.Name, chipLimit = 2)
        assertEquals(listOf(hair, miku), view.chips)
        assertEquals(listOf("blue hair", "Hatsune Miku", "Sky", "solo"), view.tiles.map { it.displayName })
    }

    @Test
    fun filterNarrowsTheChipsToo() {
        val view = TagDirectory.present(sample(), query = "s", sort = TagSort.Count, chipLimit = 12)
        assertEquals(listOf(miku, solo, sky), view.chips)
        assertEquals(view.chips, view.tiles)
    }

    @Test
    fun chipLimitDropsTheTail() {
        assertEquals(listOf(hair, miku), TagDirectory.mostUsed(sample(), 2))
        assertTrue(TagDirectory.mostUsed(sample(), 0).isEmpty())
    }

    @Test
    fun andQueryJoinsTokensInCategoryThenNameOrder() {
        assertEquals("", TagDirectory.andQuery(emptyList()))
        assertEquals("solo", TagDirectory.andQuery(listOf(solo)))
        assertEquals(
            "character:miku blue_hair",
            TagDirectory.andQuery(listOf(hair, miku)),
        )
        assertEquals(
            "character:miku blue_hair solo",
            TagDirectory.andQuery(listOf(solo, hair, miku)),
        )
    }

    @Test
    fun buildQueryAppliesPolarities() {
        assertEquals("", TagDirectory.buildQuery(emptyMap()))
        val map = mapOf(
            miku to ChipPolarity.Include,
            solo to ChipPolarity.Exclude,
            hair to ChipPolarity.AnyOf,
        )
        assertEquals("character:miku ~blue_hair -solo", TagDirectory.buildQuery(map))
    }

    @Test
    fun zeroCountsStayOffTheTab() {
        val unused = ref("old", "old", "general", 0)
        val view = TagDirectory.present(listOf(unused, solo), "", TagSort.Count)
        assertEquals(listOf(solo), view.tiles)
        assertEquals(listOf(solo), view.chips)
    }

    @Test
    fun sameInputPresentsTheSameDirectory() {
        val first = TagDirectory.present(sample(), "blue", TagSort.Name)
        val second = TagDirectory.present(sample(), "blue", TagSort.Name)
        assertEquals(first, second)
    }

    @Test
    fun tenThousandTagsPresentAndSortQuickly() {
        val many = List(10_000) { i ->
            TagRef(
                name = "bulk_tag_${10_000 - i}",
                displayName = "Bulk Tag ${10_000 - i}",
                category = "general",
                count = (i % 500) + 1,
            )
        }
        val started = System.nanoTime()
        val view = TagDirectory.present(many, "", TagSort.Name, chipLimit = 12)
        val elapsedMs = (System.nanoTime() - started) / 1_000_000
        assertEquals(10_000, view.tiles.size)
        assertEquals(12, view.chips.size)
        assertTrue("Expected mostUsed chip count 500", view.chips.first().count == 500)
        assertTrue("10k TagDirectory.present took ${elapsedMs}ms", elapsedMs < 1_000)
    }

    private fun sample() = listOf(solo, miku, hair, sky)

    private fun ref(name: String, display: String, category: String, count: Int) =
        TagRef(name = name, displayName = display, category = category, count = count)
}
