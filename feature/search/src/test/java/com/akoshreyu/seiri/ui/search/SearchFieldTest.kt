/*
 * Copyright (C) 2026 AkoShreyu
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.akoshreyu.seiri.ui.search

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.unit.dp
import com.akoshreyu.seiri.tags.search.ChipPolarity
import com.akoshreyu.seiri.tags.search.SearchChip
import com.akoshreyu.seiri.tags.search.SearchGrammar
import com.akoshreyu.seiri.tags.search.SearchInput
import com.akoshreyu.seiri.tags.search.SearchLexicon
import com.akoshreyu.seiri.tags.search.SearchScope
import com.akoshreyu.seiri.tags.search.SearchSort
import com.akoshreyu.seiri.tags.search.SearchState
import com.akoshreyu.seiri.ui.SeiriTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w360dp-h640dp-mdpi")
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
                    onOpenItem = { _, _ -> },
                )
            }
        }
        rule.onNodeWithText("unknown tag").assertIsDisplayed()
        rule.onNodeWithText("blu").assertIsDisplayed()
    }

    @Test
    fun fieldFillsTheRowAndIsFocusedWhenSearchOpensEmpty() {
        rule.setContent {
            SeiriTheme {
                Box(Modifier.requiredSize(360.dp, 640.dp).testTag("search-root")) {
                    SearchHarness(focusOnStart = true)
                }
            }
        }
        val field = rule.onNodeWithTag("search-draft")
        field.assertIsFocused()
        val fieldWidth = field.fetchSemanticsNode().boundsInRoot.width
        val rowWidth = rule.onNodeWithTag("search-root").fetchSemanticsNode().boundsInRoot.width
        assertTrue("field $fieldWidth row $rowWidth", fieldWidth > rowWidth * 0.7f)
    }

    @Test
    fun suggestionChipShowsTheDisplayName() {
        val picked = SearchInput.pick(SearchState(draft = "long"), "long hair", "general", lexicon)
        rule.setContent {
            SeiriTheme {
                SearchHarness(editor = picked, lexicon = lexicon)
            }
        }
        rule.onNodeWithText("long hair").assertIsDisplayed()
        rule.onAllNodesWithText("general:long_hair").assertCountEquals(0)
    }

    @Test
    fun emptyAlbumScopeShowsThePromptAndNoGrid() {
        rule.setContent {
            SeiriTheme {
                SearchContent(
                    editor = SearchState(),
                    scope = SearchScope.Folder("/storage/emulated/0/Pictures/Album2"),
                    sort = SearchSort.Newest,
                    albumKey = "folder:/storage/emulated/0/Pictures/Album2",
                    suggestions = emptyList(),
                    count = null,
                    blocking = null,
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
                    onOpenItem = { _, _ -> },
                )
            }
        }
        rule.onNodeWithText("Add a tag or a filter.").assertIsDisplayed()
        rule.onAllNodesWithText("This album is empty.").assertCountEquals(0)
        rule.onAllNodesWithText("No results.").assertCountEquals(0)
        rule.onAllNodesWithTag("search-grid").assertCountEquals(0)
    }

    @Test
    fun albumFolderChipIsShownWhenAnAlbumIsAvailable() {
        val album = "folder:/storage/emulated/0/Pictures"
        val folderChip = SearchChip.Folder("Pictures", ChipPolarity.Include)
        rule.setContent {
            SeiriTheme {
                SearchHarness(
                    editor = SearchState(chips = listOf(folderChip)),
                    albumKey = album,
                    scope = SearchScope.Folder("/storage/emulated/0/Pictures"),
                )
            }
        }
        rule.onNodeWithText("folder: \"Pictures\"").assertIsDisplayed()
    }

    @Test
    fun enterCommitsAnExactTagAndRejectsAPartialOne() {
        var state by mutableStateOf(SearchState())
        rule.setContent {
            SeiriTheme {
                DraftHarness(
                    draft = state.draft,
                    onDraft = { next -> state = SearchInput.replaceText(state, next, lexicon, SearchGrammar.UTC) },
                    onBackspace = { state = SearchInput.backspace(state) },
                    onEnter = { state = SearchInput.enter(state, lexicon, SearchGrammar.UTC) },
                )
            }
        }
        val field = rule.onNodeWithTag("search-draft")
        field.requestFocus()
        for (character in "long hair") field.performTextInput(character.toString())
        field.performKeyInput { pressKey(Key.Enter) }
        assertEquals("", state.draft)
        assertTrue(state.chips.single() is SearchChip.Tag)
        assertEquals("long hair", (state.chips.single() as SearchChip.Tag).name)
        assertFalse(state.draft.contains(DRAFT_MARK))

        state = SearchState()
        for (character in "ganyu") field.performTextInput(character.toString())
        field.performImeAction()
        val invalid = state.chips.single() as SearchChip.Invalid
        assertEquals("ganyu", invalid.text)
        assertEquals("unknown tag", invalid.reason)
        assertEquals("", state.draft)
        assertFalse(SearchGrammar.canRun(state.chips, emptyList(), SearchScope.Global))
        assertFalse(invalid.text.contains("\n"))
    }

    @Test
    fun imeDeletionSelectsThenRemovesTheLastChip() {
        var state by mutableStateOf(SearchState(chips = listOf(SearchChip.Tag("solo", null, ChipPolarity.Include))))
        rule.setContent {
            SeiriTheme {
                DraftHarness(
                    draft = state.draft,
                    onDraft = { next -> state = SearchInput.replaceText(state, next, lexicon, SearchGrammar.UTC) },
                    onBackspace = { state = SearchInput.backspace(state) },
                    onEnter = {},
                )
            }
        }
        val field = rule.onNodeWithTag("search-draft")
        field.performTextReplacement("")
        assertEquals(0, state.selected)
        assertFalse(state.draft.contains(DRAFT_MARK))
        field.performTextReplacement("")
        assertTrue(state.chips.isEmpty())
        assertEquals("", state.draft)
    }
}

private const val DRAFT_MARK = "\u200B"

@Composable
private fun DraftHarness(
    draft: String,
    onDraft: (String) -> Unit,
    onBackspace: () -> Unit,
    onEnter: () -> Unit,
) {
    SearchDraftField(
        draft = draft,
        onDraft = onDraft,
        onBackspace = onBackspace,
        onEnter = onEnter,
    )
}

@Composable
private fun SearchHarness(
    editor: SearchState = SearchState(),
    albumKey: String = "",
    scope: SearchScope = SearchScope.Global,
    lexicon: SearchLexicon = SearchLexicon.EMPTY,
    focusOnStart: Boolean = false,
    blocking: String? = null,
    runnable: Boolean = false,
) {
    SearchContent(
        editor = editor,
        scope = scope,
        sort = SearchSort.Newest,
        albumKey = albumKey,
        suggestions = emptyList(),
        count = null,
        blocking = blocking,
        runnable = runnable,
        indexing = false,
        showIndexLine = false,
        indexed = 0,
        indexTotal = 0,
        pages = null,
        revealItemId = null,
        lexicon = lexicon,
        focusOnStart = focusOnStart,
        onBack = {},
        onDraft = {},
        onBackspace = {},
        onPick = { _, _ -> },
        onPolarity = { _, _ -> },
        onRemove = {},
        onScope = {},
        onSort = {},
        onOpenItem = { _, _ -> },
    )
}
