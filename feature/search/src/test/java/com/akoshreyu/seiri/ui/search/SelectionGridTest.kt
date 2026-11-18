/*
 * Copyright (C) 2026 AkoShreyu
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.akoshreyu.seiri.ui.search

import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import com.akoshreyu.seiri.data.ItemSelection
import com.akoshreyu.seiri.data.MediaItem
import com.akoshreyu.seiri.tags.search.SearchScope
import com.akoshreyu.seiri.tags.search.SearchSort
import com.akoshreyu.seiri.tags.search.SearchState
import com.akoshreyu.seiri.ui.ClearSelectionOnBack
import com.akoshreyu.seiri.ui.MediaGridCell
import com.akoshreyu.seiri.ui.SeiriTheme
import com.akoshreyu.seiri.ui.SelectionBar
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w360dp-h640dp-mdpi")
class SelectionGridTest {
    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun longPressThenTapThenBack() {
        var selection by mutableStateOf(ItemSelection())
        rule.setContent {
            SeiriTheme {
                // Fixed slots. The cell's aspect ratio fills them without waiting on Coil.
                TwoCells(
                    selection = selection,
                    onLongPressItem = { selection = selection.longPress(it) },
                    onToggleItem = { selection = selection.tap(it) },
                    onClearSelection = { selection = selection.clear() },
                )
            }
        }
        rule.onNodeWithTag("cell-1").performTouchInput { longClick() }
        rule.onNodeWithText("1 selected").assertIsDisplayed()
        assertEquals(setOf(1L), selection.ids)
        rule.onNodeWithTag("cell-2").performClick()
        rule.onNodeWithText("2 selected").assertIsDisplayed()
        assertEquals(setOf(1L, 2L), selection.ids)
        rule.runOnIdle {
            rule.activity.onBackPressedDispatcher.onBackPressed()
        }
        rule.onAllNodesWithText("2 selected").assertCountEquals(0)
        assertFalse(selection.active)
        assertEquals(emptySet<Long>(), selection.ids)
    }

    @Test
    fun deselectingTheLastPhotoLeavesSelection() {
        var selection by mutableStateOf(ItemSelection())
        rule.setContent {
            SeiriTheme {
                TwoCells(
                    selection = selection,
                    onLongPressItem = { selection = selection.longPress(it) },
                    onToggleItem = { selection = selection.tap(it) },
                    onClearSelection = { selection = selection.clear() },
                )
            }
        }
        rule.onNodeWithTag("cell-1").performTouchInput { longClick() }
        rule.onNodeWithText("1 selected").assertIsDisplayed()
        rule.onNodeWithTag("cell-1").performClick()
        rule.onAllNodesWithText("0 selected").assertCountEquals(0)
        rule.onAllNodesWithText("1 selected").assertCountEquals(0)
        assertFalse(selection.active)
        assertEquals(emptySet<Long>(), selection.ids)
    }

    @Test
    fun selectUntaggedTakesIdsFromTheRepository() {
        val repository = FakeUntagged(setOf(3L, 4L))
        var selection by mutableStateOf(ItemSelection(active = true))
        rule.setContent {
            SeiriTheme {
                SearchContent(
                    editor = SearchState(),
                    scope = SearchScope.Global,
                    sort = SearchSort.Newest,
                    albumKey = "",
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
                    selection = selection,
                    onSelectUntagged = { selection = selection.select(repository.ids()) },
                )
            }
        }
        rule.onNodeWithContentDescription("More").performClick()
        rule.onNodeWithText("Select untagged").performClick()
        assertEquals(setOf(3L, 4L), selection.ids)
        rule.onNodeWithText("2 selected").assertIsDisplayed()
    }

    @Composable
    private fun TwoCells(
        selection: ItemSelection,
        onLongPressItem: (Long) -> Unit,
        onToggleItem: (Long) -> Unit,
        onClearSelection: () -> Unit,
    ) {
        ClearSelectionOnBack(selection.active, onClearSelection)
        Column {
            if (selection.active) {
                SelectionBar(
                    count = selection.ids.size,
                    onClear = onClearSelection,
                    onSelectUntagged = {},
                )
            }
            Row {
                listOf(photo(1, "a"), photo(2, "b")).forEach { item ->
                    Box(Modifier.size(108.dp).testTag("cell-${item.id}")) {
                        MediaGridCell(
                            item = item,
                            onClick = { if (selection.active) onToggleItem(item.id) },
                            onLongClick = { onLongPressItem(item.id) },
                            selected = item.id in selection.ids,
                            showTags = false,
                            thumbnail = { _, modifier -> Box(modifier.background(Color.Red)) },
                        )
                    }
                }
            }
        }
    }

    private fun photo(id: Long, name: String) = MediaItem(
        id = id,
        path = "/storage/emulated/0/Pictures/$name.jpg",
        displayName = name,
        mimeType = "image/jpeg",
        dateTakenMillis = 0,
        dateModifiedMillis = 0,
        durationMillis = 0,
        isFavorite = false,
        isTrashed = false,
        contentUri = "content://media/external/file/$id",
    )

    /** Stand-in for [com.akoshreyu.seiri.data.MediaRepository.untaggedIds]. */
    private class FakeUntagged(private val untagged: Set<Long>) {
        fun ids(): Set<Long> = untagged
    }
}
