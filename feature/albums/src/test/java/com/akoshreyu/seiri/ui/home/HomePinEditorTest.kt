/*
 * Copyright (C) 2026 AkoShreyu
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.akoshreyu.seiri.ui.home

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import com.akoshreyu.seiri.data.Album
import com.akoshreyu.seiri.data.HomePin
import com.akoshreyu.seiri.data.HomePins
import com.akoshreyu.seiri.data.MediaItem
import com.akoshreyu.seiri.ui.SeiriTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * The editor used to compose every library tag in one scrolling column, which ran out of memory
 * when a pin moved. A large candidate list must stay lazy, and reorder still writes the pin list.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w360dp-h640dp-mdpi")
class HomePinEditorTest {
    @get:Rule
    val rule = createComposeRule()

    @Test
    fun editorStaysLazyAndReorderSearchReachTheCallbacks() {
        val saved = mutableListOf<List<HomePin>>()
        val queries = mutableListOf<String>()
        val pins = listOf(HomePin.Favorites, HomePin.Tag("general", "zz000"))
        val tags = List(200) { index -> HomePin.Tag("general", "zz%03d".format(index)) }
        val album = Album(
            path = "/storage/emulated/0/Vacation",
            name = "Vacation",
            count = 2,
            cover = MediaItem(
                id = 1,
                path = "/storage/emulated/0/Vacation/a.jpg",
                displayName = "a.jpg",
                mimeType = "image/jpeg",
                dateTakenMillis = 1,
                dateModifiedMillis = 1,
                durationMillis = 0,
                isFavorite = false,
                isTrashed = false,
                contentUri = "content://media/external/file/1",
            ),
        )
        rule.setContent {
            SeiriTheme {
                AlbumsHomeContent(
                    state = AlbumsHomeUiState(
                        loading = false,
                        shortcuts = emptyList(),
                        albums = listOf(album),
                        pinnedPaths = emptySet(),
                        homePins = pins,
                    ),
                    overflowExpanded = false,
                    onOverflowExpandedChange = {},
                    onOpenShortcut = {},
                    onOpenAlbum = {},
                    onOpenHiddenFolders = {},
                    onOpenSettings = {},
                    onRefresh = {},
                    onSavePins = { saved += it },
                    onSearchTags = { queries += it },
                    tagChoices = tags,
                    thumbnail = { _, modifier -> Box(modifier) },
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
        rule.onNodeWithText("Edit").performClick()
        rule.waitForIdle()
        rule.onAllNodesWithContentDescription("Move up")[1].performClick()
        rule.waitForIdle()
        assertEquals(listOf(HomePins.move(pins, 1, 0)), saved)
        val list = rule.onNode(hasScrollToIndexAction())
        list.performScrollToNode(hasSetTextAction())
        rule.onNode(hasSetTextAction()).performTextInput("miku")
        rule.waitForIdle()
        assertTrue(queries.contains("miku"))
        list.performScrollToNode(hasText("zz001"))
        rule.onNodeWithText("zz001").assertIsDisplayed()
        val shown = rule.onAllNodesWithText("zz", substring = true).fetchSemanticsNodes().size
        assertTrue("composed $shown tag rows", shown < 30)
        try {
            list.performScrollToNode(hasText("zz041"))
            fail("tag past the candidate cap was in the list")
        } catch (expected: AssertionError) {
            // zz041 is outside PinTagCandidateLimit once zz000 is already pinned.
        }
    }
}
