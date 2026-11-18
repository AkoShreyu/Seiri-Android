/*
 * Copyright (C) 2026 AkoShreyu
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.akoshreyu.seiri.ui.search

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.akoshreyu.seiri.tags.search.SearchScope
import com.akoshreyu.seiri.tags.search.SearchSort
import com.akoshreyu.seiri.tags.search.SearchState
import com.akoshreyu.seiri.ui.SeiriTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w360dp-h800dp-mdpi")
class FilterSheetUiTest {
    @get:Rule
    val rule = createComposeRule()

    @Test
    fun ratingToggleShowsTheSameTokenOnTheBar() {
        var chips by mutableStateOf(SearchState().chips)
        rule.setContent {
            SeiriTheme {
                SearchContent(
                    editor = SearchState(chips = chips),
                    scope = SearchScope.Global,
                    sort = SearchSort.Newest,
                    albumKey = "",
                    suggestions = emptyList(),
                    count = null,
                    blocking = null,
                    runnable = chips.isNotEmpty(),
                    indexing = false,
                    showIndexLine = false,
                    indexed = 0,
                    indexTotal = 0,
                    pages = null,
                    revealItemId = null,
                    onBack = {},
                    onDraft = {},
                    onBackspace = {},
                    onPick = { _, _ -> },
                    onPolarity = { _, _ -> },
                    onRemove = {},
                    onScope = {},
                    onSort = {},
                    onOpenItem = { _, _ -> },
                    onReplaceChips = { chips = it },
                )
            }
        }
        rule.onAllNodesWithText("rating:g").assertCountEquals(0)
        rule.onNodeWithContentDescription("Filters").performClick()
        rule.onNodeWithTag("filter-rating-g").performScrollTo().performClick()
        rule.onAllNodesWithText("rating:g").assertCountEquals(1)
    }
}
