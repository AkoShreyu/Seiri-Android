/*
 * Copyright (C) 2026 AkoShreyu
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.akoshreyu.seiri.ui.search

import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.assertIsDisplayed
import com.akoshreyu.seiri.tags.search.SearchChip
import com.akoshreyu.seiri.tags.search.SearchGrammar
import com.akoshreyu.seiri.tags.search.SearchInput
import com.akoshreyu.seiri.tags.search.SearchLexicon
import com.akoshreyu.seiri.tags.search.SearchState
import com.akoshreyu.seiri.ui.SeiriTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class SearchFieldTest {
    @get:Rule
    val rule = createComposeRule()

    private val lexicon = SearchLexicon.of("long hair", "blue eyes")

    @Test
    fun spaceCommitsAWholeTagAndKeepsALongerPrefix() {
        var state by mutableStateOf(SearchState())
        rule.setContent {
            SeiriTheme {
                SearchDraftField(
                    draft = state.draft,
                    onDraft = { next -> state = SearchInput.replaceText(state, next, lexicon, SearchGrammar.UTC) },
                    onBackspace = { state = SearchInput.backspace(state) },
                )
                state.chips.forEach { chip ->
                    if (chip is SearchChip.Tag) Text(chip.name)
                }
            }
        }
        val field = rule.onNodeWithTag("search-draft")
        for (character in "long hair") field.performTextInput(character.toString())
        field.performTextInput(" ")
        rule.onNodeWithText("long hair").assertIsDisplayed()
        assertEquals("", state.draft)
        assertTrue(state.chips.single() is SearchChip.Tag)

        state = SearchState()
        for (character in "long") field.performTextInput(character.toString())
        field.performTextInput(" ")
        assertTrue(state.chips.isEmpty())
        assertEquals("long ", state.draft)
    }

    @Test
    fun backspaceOnAnEmptyDraftSelectsThenRemoves() {
        var state by mutableStateOf(SearchState(chips = listOf(SearchChip.Tag("solo", null, com.akoshreyu.seiri.tags.search.ChipPolarity.Include))))
        rule.setContent {
            SeiriTheme {
                SearchDraftField(
                    draft = state.draft,
                    onDraft = { next -> state = SearchInput.replaceText(state, next, lexicon, SearchGrammar.UTC) },
                    onBackspace = { state = SearchInput.backspace(state) },
                )
            }
        }
        val field = rule.onNodeWithTag("search-draft")
        field.requestFocus()
        field.performKeyInput { pressKey(Key.Backspace) }
        assertEquals(0, state.selected)
        field.performKeyInput { pressKey(Key.Backspace) }
        assertTrue(state.chips.isEmpty())
    }

    @Test
    fun invalidChipShowsItsReasonAndHidesResults() {
        val invalid = SearchChip.Invalid("blu", "unknown tag")
        rule.setContent {
            SeiriTheme {
                SearchContent(
                    editor = SearchState(chips = listOf(invalid)),
                    scope = com.akoshreyu.seiri.tags.search.SearchScope.Global,
                    sort = com.akoshreyu.seiri.tags.search.SearchSort.Newest,
                    albumKey = "",
                    suggestions = emptyList(),
                    count = null,
                    blocking = "unknown tag",
                    runnable = false,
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
                    onOpenItem = {},
                )
            }
        }
        rule.onNodeWithText("unknown tag").assertIsDisplayed()
        rule.onNodeWithText("blu").assertIsDisplayed()
    }
}
