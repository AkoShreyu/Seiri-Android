/*
 * Copyright (C) 2026 AkoShreyu
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.akoshreyu.seiri.ui.viewer

import com.akoshreyu.seiri.data.UserPreferences
import com.akoshreyu.seiri.tags.TagLabel
import org.junit.Assert.assertEquals
import org.junit.Test

class TagDrawerHelpersTest {
    @Test
    fun sortTagsAlphabeticallyCaseInsensitive() {
        val tags = listOf(
            TagLabel("zeta", "zeta", confidence = 0.9),
            TagLabel("Beta", "Beta", confidence = 0.2),
            TagLabel("alpha", "alpha", confidence = null, isManual = true),
        )
        val sorted = sortTagsForDisplay(tags, UserPreferences.TAG_SORT_ALPHA)
        assertEquals(listOf("alpha", "Beta", "zeta"), sorted.map { it.name })
    }

    @Test
    fun sortTagsByConfidenceDescendingWithNullsLastAndAlphaTieBreak() {
        val tags = listOf(
            TagLabel("manual_b", "manual_b", confidence = null, isManual = true),
            TagLabel("tie_b", "tie_b", confidence = 0.75),
            TagLabel("low", "low", confidence = 0.25),
            TagLabel("tie_a", "tie_a", confidence = 0.75),
            TagLabel("Manual_a", "Manual_a", confidence = null, isManual = true),
            TagLabel("high", "high", confidence = 0.99),
        )
        val sorted = sortTagsForDisplay(tags, UserPreferences.TAG_SORT_CONFIDENCE)
        assertEquals(
            listOf("high", "tie_a", "tie_b", "low", "Manual_a", "manual_b"),
            sorted.map { it.name },
        )
    }

    @Test
    fun adaptiveRowPackerHandlesEmptyList() {
        assertEquals(emptyList<List<Int>>(), computeAdaptiveSectionRows(emptyList(), maxWidth = 400, horizontalGap = 12))
    }

    @Test
    fun adaptiveRowPackerPacksAdjacentShortPairsAndGivesWideSectionsOwnRow() {
        val widths = listOf(120, 140, 260, 130, 120, 380, 110)
        val rows = computeAdaptiveSectionRows(widths, maxWidth = 400, horizontalGap = 12)
        // 120 + 12 + 140 = 272 <= 400 -> [0, 1]
        // 272 + 12 + 260 = 544 > 400 -> [2]
        // 260 + 12 + 130 = 402 > 400 -> [3, 4] (130 + 12 + 120 = 262)
        // 380 -> [5]
        // 110 -> [6]
        assertEquals(
            listOf(listOf(0, 1), listOf(2), listOf(3, 4), listOf(5), listOf(6)),
            rows,
        )
    }

    @Test
    fun adaptiveRowPackerCapsOversizedSectionToMaxWidthOnOwnRow() {
        val widths = listOf(100, 900, 100)
        val rows = computeAdaptiveSectionRows(widths, maxWidth = 300, horizontalGap = 16)
        assertEquals(
            listOf(listOf(0), listOf(1), listOf(2)),
            rows,
        )
    }
}
